/**
 * SoyMeksika game rules, shared by the mobile client and the Next.js API.
 *
 * Everything here is deterministic: given the same seed and the same taps,
 * the client and the server reach the same score. The server never trusts the
 * score the phone reports; it replays the taps with `replayRound`.
 *
 * Coordinates use a fixed logical field (FIELD_W x FIELD_H). The phone scales
 * its play area to that field and converts each touch before sending it.
 */

export const ROUND_MS = 60_000;
export const FIELD_W = 1000;
export const FIELD_H = 1400;

/** Button diameter in logical units (≈150 dp on a 390 dp wide phone). */
export const SIZE_START = 385;
/** Final button diameter in logical units (≈64 dp). */
export const SIZE_END = 164;

/** Phase boundaries in ms since the round started. */
export const PHASE = {
  stillUntil: 10_000,
  jumpOnTapUntil: 30_000,
  slowAutoUntil: 45_000,
} as const;

/**
 * Taps this far outside the drawn circle still count as hits (logical units; about 8 dp on a
 * 390 dp-wide phone). Matters most when the button shrinks in the last 15 s.
 */
export const HIT_TOLERANCE = 22;

export const AUTO_JUMP_SLOW_MS = 900;
export const AUTO_JUMP_FAST_MS = 550;

/** Anti-cheat thresholds used by `replayRound`. */
export const LIMITS = {
  maxTapsPerSecond: 15,
  /** Taps this long after ROUND_MS are still accepted (network/clock slack). */
  graceMs: 250,
  /** Fewer taps than this are not checked for robotic timing. */
  minTapsForVarianceCheck: 30,
  /** Std-dev of the interval between taps below this looks scripted. */
  minIntervalStdDevMs: 6,
} as const;

export type Phase = 'still' | 'jumpOnTap' | 'slowAuto' | 'fastAuto';

export function phaseAt(t: number): Phase {
  if (t < PHASE.stillUntil) return 'still';
  if (t < PHASE.jumpOnTapUntil) return 'jumpOnTap';
  if (t < PHASE.slowAutoUntil) return 'slowAuto';
  return 'fastAuto';
}

/** Button diameter at time t: constant, then shrinks linearly over the last phase. */
export function sizeAt(t: number): number {
  if (t <= PHASE.slowAutoUntil) return SIZE_START;
  const k = Math.min(1, (t - PHASE.slowAutoUntil) / (ROUND_MS - PHASE.slowAutoUntil));
  return SIZE_START + (SIZE_END - SIZE_START) * k;
}

/** Times (ms) at which the button jumps on its own, whether or not it was tapped. */
export function autoJumpTimes(): number[] {
  const out: number[] = [];
  for (let t = PHASE.jumpOnTapUntil + AUTO_JUMP_SLOW_MS; t < PHASE.slowAutoUntil; t += AUTO_JUMP_SLOW_MS) out.push(t);
  for (let t = PHASE.slowAutoUntil + AUTO_JUMP_FAST_MS; t < ROUND_MS; t += AUTO_JUMP_FAST_MS) out.push(t);
  return out;
}

// ---------------------------------------------------------------------------
// Seeded randomness

/** FNV-1a: turns the server's seed string into a 32-bit integer. */
export function hashSeed(seed: string): number {
  let h = 0x811c9dc5;
  for (let i = 0; i < seed.length; i++) {
    h ^= seed.charCodeAt(i);
    h = Math.imul(h, 0x01000193);
  }
  return h >>> 0;
}

/** mulberry32: small, fast, deterministic PRNG returning floats in [0, 1). */
export function createRng(seed: string): () => number {
  let a = hashSeed(seed);
  return () => {
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

// ---------------------------------------------------------------------------
// Round simulation

export type Point = { x: number; y: number };
export type Tap = { t: number; x: number; y: number };

const MIN_JUMP_DISTANCE = 260;

/**
 * One round's button state. The client drives it with `advance(now)` on every
 * frame and `tap(...)` on every touch; the server feeds it the recorded taps.
 * Both therefore see the same positions in the same order.
 */
export class RoundSim {
  private rng: () => number;
  private autoJumps: number[];
  private nextAuto = 0;
  private lastT = 0;
  position: Point = { x: FIELD_W / 2, y: FIELD_H / 2 };
  /** Round score: +1 per hit, −1 per miss, never below 0. */
  score = 0;
  hits = 0;
  misses = 0;

  constructor(seed: string) {
    this.rng = createRng(seed);
    this.autoJumps = autoJumpTimes();
  }

  /** Apply every scheduled auto-jump up to time t. */
  advance(t: number): void {
    const now = Math.min(t, ROUND_MS);
    while (this.nextAuto < this.autoJumps.length && this.autoJumps[this.nextAuto] <= now) {
      this.jump();
      this.nextAuto++;
    }
    this.lastT = Math.max(this.lastT, now);
  }

  /** Register a touch. Returns true when it hit the button (+1); a miss costs 1 point (floor 0). */
  tap(t: number, x: number, y: number): boolean {
    if (t < this.lastT || t > ROUND_MS) return false;
    this.advance(t);
    const r = sizeAt(t) / 2 + HIT_TOLERANCE;
    const dx = x - this.position.x;
    const dy = y - this.position.y;
    if (dx * dx + dy * dy > r * r) {
      this.misses++;
      this.score = Math.max(0, this.score - 1);
      return false;
    }
    this.hits++;
    this.score++;
    if (phaseAt(t) !== 'still') this.jump();
    return true;
  }

  sizeAt(t: number): number {
    return sizeAt(t);
  }

  private jump(): void {
    // Keep the button fully on screen at its current size, and make it land
    // noticeably away from where it was. A few tries keeps this deterministic.
    const r = SIZE_START / 2;
    let next = this.position;
    for (let i = 0; i < 8; i++) {
      const candidate = {
        x: r + this.rng() * (FIELD_W - 2 * r),
        y: r + this.rng() * (FIELD_H - 2 * r),
      };
      next = candidate;
      const dx = candidate.x - this.position.x;
      const dy = candidate.y - this.position.y;
      if (dx * dx + dy * dy >= MIN_JUMP_DISTANCE * MIN_JUMP_DISTANCE) break;
    }
    this.position = next;
  }
}

// ---------------------------------------------------------------------------
// Server-side replay

export type ReplayFlag =
  | 'taps_out_of_order'
  | 'tap_out_of_time'
  | 'tap_out_of_field'
  | 'too_fast'
  | 'robotic_timing';

export type ReplayResult = {
  score: number;
  hits: number;
  misses: number;
  flags: ReplayFlag[];
  /** Highest number of taps seen inside any 1-second window. */
  peakTapsPerSecond: number;
};

/**
 * Recompute a round's score from its seed and raw taps, and flag anything that
 * looks automated. The API stores `score` and decides strikes from `flags`.
 */
export function replayRound(seed: string, taps: readonly Tap[]): ReplayResult {
  const flags = new Set<ReplayFlag>();
  const sim = new RoundSim(seed);

  let prevT = -Infinity;
  for (const tap of taps) {
    if (tap.t < prevT) flags.add('taps_out_of_order');
    if (tap.t < 0 || tap.t > ROUND_MS + LIMITS.graceMs) flags.add('tap_out_of_time');
    if (tap.x < 0 || tap.x > FIELD_W || tap.y < 0 || tap.y > FIELD_H) flags.add('tap_out_of_field');
    prevT = Math.max(prevT, tap.t);
  }

  if (!flags.has('taps_out_of_order')) {
    for (const tap of taps) sim.tap(Math.min(tap.t, ROUND_MS), tap.x, tap.y);
  }

  const peak = peakPerSecond(taps.map((tp) => tp.t));
  if (peak > LIMITS.maxTapsPerSecond) flags.add('too_fast');
  if (looksRobotic(taps.map((tp) => tp.t))) flags.add('robotic_timing');

  const valid = flags.size === 0;
  return {
    score: valid ? sim.score : 0,
    hits: sim.hits,
    misses: sim.misses,
    flags: [...flags],
    peakTapsPerSecond: peak,
  };
}

function peakPerSecond(times: number[]): number {
  const sorted = [...times].sort((a, b) => a - b);
  let best = 0;
  let start = 0;
  for (let end = 0; end < sorted.length; end++) {
    while (sorted[end] - sorted[start] >= 1000) start++;
    best = Math.max(best, end - start + 1);
  }
  return best;
}

function looksRobotic(times: number[]): boolean {
  if (times.length < LIMITS.minTapsForVarianceCheck) return false;
  const gaps: number[] = [];
  for (let i = 1; i < times.length; i++) gaps.push(times[i] - times[i - 1]);
  const mean = gaps.reduce((s, g) => s + g, 0) / gaps.length;
  const variance = gaps.reduce((s, g) => s + (g - mean) ** 2, 0) / gaps.length;
  return Math.sqrt(variance) < LIMITS.minIntervalStdDevMs;
}
