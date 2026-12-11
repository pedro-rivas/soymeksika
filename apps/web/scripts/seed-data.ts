/**
 * Test data that looks like production: the players, the events and every round they played.
 * Pure data, no I/O. scripts/events.ts turns it into Firestore writes (`events seed`), marking
 * every document seed: true so `events unseed` can remove exactly this.
 *
 * Shapes match what the server and the app write (see /firestore.rules):
 *   users/{uid}, nicknames/{lower}, events/{id}, events/{id}/leaderboard/{uid}, …/rounds/{rid}.
 */

/** Small deterministic random, so the same seed always gives the same boards. */
export function rng(seed: number) {
  let x = seed || 1;
  return () => ((x = (x * 1103515245 + 12345) & 0x7fffffff) / 0x7fffffff);
}

const STATES = [
  'Aguascalientes', 'Baja California', 'Baja California Sur', 'Campeche', 'Chiapas', 'Chihuahua', 'Ciudad de México',
  'Coahuila', 'Colima', 'Durango', 'Estado de México', 'Guanajuato', 'Guerrero', 'Hidalgo', 'Jalisco', 'Michoacán',
  'Morelos', 'Nayarit', 'Nuevo León', 'Oaxaca', 'Puebla', 'Querétaro', 'Quintana Roo', 'San Luis Potosí', 'Sinaloa',
  'Sonora', 'Tabasco', 'Tamaulipas', 'Tlaxcala', 'Veracruz', 'Yucatán', 'Zacatecas',
];
/** Bigger states show up more, like real players would. */
const POPULAR = ['Ciudad de México', 'Estado de México', 'Jalisco', 'Nuevo León', 'Puebla', 'Guanajuato', 'Veracruz'];

const NAMED = [
  'dedos_de_oro', 'la_guera_mx', 'chilango_tap', 'norteño_rapido', 'tapatia_99', 'reina_del_tap', 'pulgar_veloz',
  'el_compa_tap', 'yucateco_flash', 'dedito_loco', 'tacos_al_tap', 'rayo_regio', 'mole_power', 'la_jefa_tap',
  'toquecito', 'chido_one', 'pinche_rapido', 'oaxaca_tap', 'jarocho_99', 'el_guero_mx', 'tlaquepaque', 'nopal_veloz',
  'cuate_tap', 'la_morena', 'sonora_flash', 'charro_rapido', 'puebla_power', 'mazatleco', 'chiapas_tap', 'baja_dedos',
];
const WORDS = ['taco', 'mole', 'nopal', 'chile', 'elote', 'tamal', 'pozole', 'churro', 'sope', 'mezcal', 'charro', 'mariachi', 'luchador', 'catrina', 'ajolote', 'jaguar', 'quetzal', 'colibri', 'tlayuda', 'cajeta'];
const ENDINGS = ['_veloz', '_flash', '_tap', '_rapido', '_mx', '_pro', '_crack', '_dedos', '99', '_2026', '_rey', '_reina'];

export interface SeedPlayer {
  uid: string;
  nickname: string;
  state: string | null;
  notifications: boolean;
  /** 0 (casual) to 1 (top player): sets their scores. */
  skill: number;
  /** 0 to 1: how many rounds they play. */
  activity: number;
  createdAt: Date;
  strikes: number;
  banned: boolean;
}

export const PLAYER_COUNT = 150;

export function seedPlayers(): SeedPlayer[] {
  const random = rng(7);
  const names = [...NAMED];
  for (const w of WORDS) for (const e of ENDINGS) names.push(`${w}${e}`);
  // Keep the 30 named ones, then a fixed shuffle of the generated ones.
  const generated = names.slice(NAMED.length);
  for (let i = generated.length - 1; i > 0; i--) {
    const j = Math.floor(random() * (i + 1));
    [generated[i], generated[j]] = [generated[j], generated[i]];
  }
  const chosen = [...NAMED, ...generated].slice(0, PLAYER_COUNT);
  return chosen.map((nickname, i) => {
    const r = random();
    return {
      uid: `seed-${i + 1}`,
      nickname,
      state: r < 0.12 ? null : r < 0.6 ? POPULAR[Math.floor(random() * POPULAR.length)] : STATES[Math.floor(random() * STATES.length)],
      notifications: random() < 0.7,
      // The first named players are the strong ones; the rest spread out.
      skill: i < 12 ? 0.85 + random() * 0.15 : Math.pow(random(), 1.4),
      activity: random(),
      createdAt: new Date(Date.UTC(2026, 7, 1) + random() * 110 * 86_400_000),
      strikes: i === 120 ? 3 : i === 121 ? 2 : [60, 75, 90, 105].includes(i) ? 1 : 0,
      banned: i === 120,
    };
  });
}

export interface SeedEvent {
  id: string;
  name: string;
  /** Stored status; a "live" event is upcoming before startsAt and in review after endsAt. */
  status: 'live' | 'final' | 'upcoming' | 'review';
  startsAt: Date;
  endsAt: Date;
  rewardsSummary: string;
  /** How many seeded players took part. */
  players: number;
  /** Where the --player account finishes, if it plays this one. */
  mePlace?: number;
  /** Upcoming events: how many seeded players already joined ("N inscritos"). */
  joined?: number;
  random: number;
}

const cdmx = (s: string) => new Date(`${s}-06:00`);

export const SEED_EVENTS: SeedEvent[] = [
  {
    id: 'copa-patria', name: 'Copa Patria', status: 'final', startsAt: cdmx('2026-09-10T10:00:00'), endsAt: cdmx('2026-09-16T22:00:00'),
    rewardsSummary: 'Corona para el #1 · trofeos top 3 · insignia top 10', players: 70, random: 101,
  },
  {
    id: 'copa-de-muertos', name: 'Copa de Muertos', status: 'final', startsAt: cdmx('2026-10-30T10:00:00'), endsAt: cdmx('2026-11-05T22:00:00'),
    rewardsSummary: 'Corona para el #1 · trofeos top 3 · insignia top 10', players: 90, mePlace: 3, random: 202,
  },
  {
    id: 'maraton-de-diciembre', name: 'Maratón de Diciembre', status: 'live', startsAt: cdmx('2026-12-01T10:00:00'), endsAt: cdmx('2026-12-08T22:00:00'),
    rewardsSummary: 'Trofeos para el top 3 · insignia top 10', players: 60, mePlace: 8, random: 303,
  },
  {
    id: 'reto-navideno', name: 'Reto Navideño', status: 'live', startsAt: cdmx('2026-12-05T10:00:00'), endsAt: cdmx('2026-12-23T22:00:00'),
    rewardsSummary: 'Corona para el #1 · trofeos top 3 · insignia top 10', players: 140, mePlace: 64, random: 404,
  },
  {
    id: 'copa-de-reyes', name: 'Copa de Reyes', status: 'live', startsAt: cdmx('2027-01-06T10:00:00'), endsAt: cdmx('2027-01-13T22:00:00'),
    rewardsSummary: 'Trofeos para el top 3 · insignia top 10', players: 0, joined: 37, random: 505,
  },
  {
    id: 'copa-del-amor', name: 'Copa del Amor', status: 'live', startsAt: cdmx('2027-02-10T10:00:00'), endsAt: cdmx('2027-02-17T22:00:00'),
    rewardsSummary: 'Corona para el #1 · trofeos top 3 · insignia top 10', players: 0, joined: 12, random: 606,
  },
];

/** The seeded players who already joined an upcoming event, and when. */
export function seedJoined(event: SeedEvent, players: SeedPlayer[], now: Date): { uid: string; joinedAt: Date }[] {
  if (!event.joined) return [];
  const random = rng(event.random + 1);
  return players
    .filter((p) => !p.banned)
    .map((p) => ({ p, key: random() * (0.3 + p.activity) }))
    .sort((a, b) => b.key - a.key)
    .slice(0, event.joined)
    .map(({ p }) => ({ uid: p.uid, joinedAt: new Date(now.getTime() - random() * 10 * 86_400_000) }));
}

export interface SeedRound {
  id: string;
  score: number;
  finishedAt: Date;
}

export interface SeedEntry {
  uid: string;
  nickname: string;
  total: number;
  best: number;
  rounds: SeedRound[];
  reachedAt: Date;
}

/**
 * Everyone's rounds in one event, as the server would have recorded them. Rounds land between
 * the start and the end (or now, for a running event). Banned players stop playing after the
 * first finished event.
 */
export function seedBoard(event: SeedEvent, players: SeedPlayer[], now: Date, me?: { uid: string; nickname: string }): SeedEntry[] {
  const random = rng(event.random);
  const from = event.startsAt.getTime();
  const to = Math.min(event.endsAt.getTime(), now.getTime() - 3_600_000);
  if (event.players === 0 || to <= from) return [];

  // A different mix of players in each event, weighted towards the active ones.
  const pool = players
    .filter((p) => !(p.banned && event.startsAt > cdmx('2026-10-01T00:00:00')))
    .map((p) => ({ p, key: random() * (0.4 + p.activity) }))
    .sort((a, b) => b.key - a.key)
    .slice(0, event.players)
    .map((x) => x.p);

  const entries: SeedEntry[] = pool.map((p) => {
    const count = 3 + Math.floor(p.activity * 5 + random() * 2);
    const base = 55 + p.skill * 120;
    const times = Array.from({ length: count }, () => new Date(from + random() * (to - from))).sort((a, b) => +a - +b);
    const rounds = times.map((t, k) => ({
      id: `r${k + 1}`,
      score: Math.max(5, Math.min(240, Math.round(base * (0.62 + random() * 0.42)))),
      finishedAt: t,
    }));
    return entry(p.uid, p.nickname, rounds);
  });

  // Two ties, so the "earliest to reach the total wins" rule shows up on the board.
  entries.sort((a, b) => b.total - a.total);
  for (const i of [5, Math.floor(entries.length / 2)]) {
    const [hi, lo] = [entries[i], entries[i + 1]];
    if (!hi || !lo || hi.total === lo.total) continue;
    const last = lo.rounds[lo.rounds.length - 1];
    last.score += hi.total - lo.total;
    entries[i + 1] = entry(lo.uid, lo.nickname, lo.rounds);
  }

  if (me && event.mePlace) {
    entries.sort((a, b) => b.total - a.total || +a.reachedAt - +b.reachedAt);
    const above = entries[event.mePlace - 2]?.total ?? entries[0].total + 150;
    const below = entries[event.mePlace - 1]?.total ?? 0;
    const target = Math.max(below + 1, Math.floor((above + below) / 2));
    const n = 4;
    const scores = Array.from({ length: n - 1 }, (_, k) => Math.round(target * [0.3, 0.26, 0.22][k]));
    scores.push(target - scores.reduce((a, b) => a + b, 0));
    const rounds = scores.map((score, k) => ({ id: `me${k + 1}`, score, finishedAt: new Date(from + (to - from) * (0.15 + 0.2 * k)) }));
    entries.push(entry(me.uid, me.nickname, rounds));
  }
  return entries;
}

function entry(uid: string, nickname: string, rounds: SeedRound[]): SeedEntry {
  return {
    uid,
    nickname,
    total: rounds.reduce((s, r) => s + r.score, 0),
    best: Math.max(...rounds.map((r) => r.score)),
    rounds,
    reachedAt: rounds[rounds.length - 1].finishedAt,
  };
}
