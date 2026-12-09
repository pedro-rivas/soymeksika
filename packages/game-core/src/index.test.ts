import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
  FIELD_H,
  FIELD_W,
  HIT_TOLERANCE,
  ROUND_MS,
  RoundSim,
  SIZE_END,
  SIZE_START,
  autoJumpTimes,
  phaseAt,
  replayRound,
  sizeAt,
  type Tap,
} from './index.ts';

/** A "perfect human": taps the button's centre with slightly uneven timing. */
function playPerfectly(seed: string, count: number, startAt = 0): Tap[] {
  const sim = new RoundSim(seed);
  const taps: Tap[] = [];
  let t = startAt;
  for (let i = 0; i < count && t <= ROUND_MS; i++) {
    sim.advance(t);
    const { x, y } = sim.position;
    taps.push({ t, x, y });
    sim.tap(t, x, y);
    t += 140 + ((i * 37) % 60); // 140–199 ms between taps, ~6 taps/s
  }
  return taps;
}

test('phases follow the plan', () => {
  assert.equal(phaseAt(0), 'still');
  assert.equal(phaseAt(9_999), 'still');
  assert.equal(phaseAt(10_000), 'jumpOnTap');
  assert.equal(phaseAt(30_000), 'slowAuto');
  assert.equal(phaseAt(45_000), 'fastAuto');
});

test('button stays full size, then shrinks to the end size', () => {
  assert.equal(sizeAt(0), SIZE_START);
  assert.equal(sizeAt(45_000), SIZE_START);
  assert.ok(sizeAt(52_500) < SIZE_START && sizeAt(52_500) > SIZE_END);
  assert.equal(sizeAt(ROUND_MS), SIZE_END);
});

test('auto-jumps only happen after 30 s, faster after 45 s', () => {
  const times = autoJumpTimes();
  assert.ok(times.every((t) => t > 30_000 && t < ROUND_MS));
  assert.equal(times[1] - times[0], 900);
  const fast = times.filter((t) => t > 45_000);
  assert.equal(fast[1] - fast[0], 550);
});

test('the same seed always produces the same positions', () => {
  const a = new RoundSim('seed-abc');
  const b = new RoundSim('seed-abc');
  a.advance(ROUND_MS);
  b.advance(ROUND_MS);
  assert.deepEqual(a.position, b.position);
  const c = new RoundSim('seed-xyz');
  c.advance(ROUND_MS);
  assert.notDeepEqual(a.position, c.position);
});

test('the button never leaves the field', () => {
  const sim = new RoundSim('bounds');
  for (let t = 0; t <= ROUND_MS; t += 50) {
    sim.advance(t);
    const r = sim.sizeAt(t) / 2;
    assert.ok(sim.position.x >= r && sim.position.x <= FIELD_W - r);
    assert.ok(sim.position.y >= r && sim.position.y <= FIELD_H - r);
  }
});

test('replay gives the same score the client saw', () => {
  const taps = playPerfectly('replay-1', 400);
  const result = replayRound('replay-1', taps);
  assert.deepEqual(result.flags, []);
  assert.equal(result.score, taps.length);
  assert.equal(result.misses, 0);
});

test('a miss costs a point, and the score never drops below 0', () => {
  const C = { x: FIELD_W / 2, y: FIELD_H / 2 };
  const taps: Tap[] = [
    { t: 400, x: 5, y: 5 }, // miss at 0: stays 0
    { t: 700, ...C }, // hit: 1
    { t: 1000, ...C }, // hit: 2
    { t: 1300, x: 5, y: 5 }, // miss: 1
  ];
  const result = replayRound('miss', taps);
  assert.equal(result.score, 1);
  assert.equal(result.hits, 2);
  assert.equal(result.misses, 2);
});

test('a tap just outside the drawn circle still counts (hit tolerance)', () => {
  const r = SIZE_START / 2;
  const near = replayRound('tol', [{ t: 500, x: FIELD_W / 2 + r + HIT_TOLERANCE - 1, y: FIELD_H / 2 }]);
  const far = replayRound('tol', [{ t: 500, x: FIELD_W / 2 + r + HIT_TOLERANCE + 1, y: FIELD_H / 2 }]);
  assert.equal(near.hits, 1);
  assert.equal(far.misses, 1);
});

test('the wrong seed scores far lower (cannot reuse taps from another round)', () => {
  const taps = playPerfectly('real-seed', 400);
  const result = replayRound('other-seed', taps);
  assert.ok(result.score < taps.length / 2);
});

test('more than 15 taps in one second is flagged and scores 0', () => {
  const taps: Tap[] = Array.from({ length: 20 }, (_, i) => ({ t: 1000 + i * 45, x: FIELD_W / 2, y: FIELD_H / 2 }));
  const result = replayRound('fast', taps);
  assert.ok(result.flags.includes('too_fast'));
  assert.equal(result.score, 0);
});

test('perfectly even timing is flagged as robotic', () => {
  const taps: Tap[] = Array.from({ length: 50 }, (_, i) => ({ t: 1000 + i * 100, x: FIELD_W / 2, y: FIELD_H / 2 }));
  const result = replayRound('bot', taps);
  assert.ok(result.flags.includes('robotic_timing'));
});

test('out-of-order or late taps are flagged', () => {
  assert.ok(replayRound('s', [{ t: 2000, x: 500, y: 700 }, { t: 1000, x: 500, y: 700 }]).flags.includes('taps_out_of_order'));
  assert.ok(replayRound('s', [{ t: ROUND_MS + 5000, x: 500, y: 700 }]).flags.includes('tap_out_of_time'));
  assert.ok(replayRound('s', [{ t: 100, x: -1, y: 700 }]).flags.includes('tap_out_of_field'));
});
