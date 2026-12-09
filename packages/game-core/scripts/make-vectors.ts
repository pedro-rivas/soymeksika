/**
 * Writes fixtures/vectors.json: known inputs and the results this TypeScript code
 * produces for them. The Android app's ParityTest (apps/android/core/game) replays
 * the same inputs through the Kotlin port and must get identical numbers.
 *
 * Run after any rule change:  pnpm --filter @soymeksika/game-core vectors
 */
import { writeFileSync, mkdirSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { FIELD_H, FIELD_W, ROUND_MS, RoundSim, autoJumpTimes, createRng, hashSeed, replayRound, type Tap } from '../src/index.ts';

const here = dirname(fileURLToPath(import.meta.url));
const out = join(here, '..', 'fixtures', 'vectors.json');

const seeds = ['a', 'seed-abc', 'c0ffee-42', 'ñandú 🌮', '7f3e9a1b2c4d5e6f'];

/** Deterministic "player" so the vectors never change unless the rules do. */
function player(seed: string, opts: { gapMin: number; gapSpread: number; missEvery: number; noise: number }): Tap[] {
  const sim = new RoundSim(seed);
  const jitter = createRng(`player:${seed}`);
  const taps: Tap[] = [];
  let t = 120;
  let i = 0;
  while (t <= ROUND_MS) {
    sim.advance(t);
    let { x, y } = sim.position;
    if (opts.missEvery > 0 && i % opts.missEvery === opts.missEvery - 1) {
      x = jitter() * FIELD_W;
      y = jitter() * FIELD_H;
    } else {
      x += (jitter() - 0.5) * opts.noise;
      y += (jitter() - 0.5) * opts.noise;
    }
    taps.push({ t, x, y });
    sim.tap(t, x, y);
    t += opts.gapMin + Math.floor(jitter() * opts.gapSpread);
    i++;
  }
  return taps;
}

const replays: { name: string; seed: string; taps: Tap[] }[] = [
  { name: 'steady human', seed: 'seed-abc', taps: player('seed-abc', { gapMin: 140, gapSpread: 90, missEvery: 0, noise: 60 }) },
  { name: 'sloppy human', seed: 'c0ffee-42', taps: player('c0ffee-42', { gapMin: 110, gapSpread: 160, missEvery: 4, noise: 300 }) },
  { name: 'edge grazer', seed: 'ñandú 🌮', taps: player('ñandú 🌮', { gapMin: 150, gapSpread: 70, missEvery: 0, noise: 380 }) },
  { name: 'wrong seed', seed: 'a', taps: player('seed-abc', { gapMin: 140, gapSpread: 90, missEvery: 0, noise: 60 }) },
  {
    name: 'too fast',
    seed: 'a',
    taps: Array.from({ length: 20 }, (_, i) => ({ t: 1000 + i * 45, x: FIELD_W / 2, y: FIELD_H / 2 })),
  },
  {
    name: 'robotic',
    seed: 'a',
    taps: Array.from({ length: 50 }, (_, i) => ({ t: 1000 + i * 100, x: FIELD_W / 2, y: FIELD_H / 2 })),
  },
  { name: 'out of order', seed: 'a', taps: [{ t: 2000, x: 500, y: 700 }, { t: 1000, x: 500, y: 700 }] },
  { name: 'late', seed: 'a', taps: [{ t: 500, x: 500, y: 700 }, { t: ROUND_MS + 5000, x: 500, y: 700 }] },
  { name: 'off field', seed: 'a', taps: [{ t: 100, x: -1, y: 700 }] },
  { name: 'empty', seed: 'a', taps: [] },
];

const vectors = {
  generatedBy: 'packages/game-core/scripts/make-vectors.ts',
  autoJumpTimes: autoJumpTimes(),
  rng: seeds.map((seed) => {
    const next = createRng(seed);
    return { seed, hash: hashSeed(seed), values: Array.from({ length: 32 }, () => next()) };
  }),
  positions: seeds.map((seed) => {
    const sim = new RoundSim(seed);
    const samples: { t: number; x: number; y: number }[] = [];
    for (let t = 0; t <= ROUND_MS; t += 500) {
      sim.advance(t);
      samples.push({ t, ...sim.position });
    }
    return { seed, samples };
  }),
  replays: replays.map((r) => ({ ...r, expected: replayRound(r.seed, r.taps) })),
};

mkdirSync(dirname(out), { recursive: true });
writeFileSync(out, JSON.stringify(vectors) + '\n');
console.log(`wrote ${out}: ${vectors.replays.map((r) => `${r.name}=${r.expected.score}`).join(', ')}`);
