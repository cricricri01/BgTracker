'use strict';
// BG Tracker : relie le lecteur de journal et le moteur de BG Sim (GPL-3.0, github.com/JenyaYDN/bg-sim) a l'appli Android.
const { GameState } = require('./gamestate'); const { blockers, toProtocol } = require('./native/engine'); const wasm = require('./wasm');
const { lobbyTribes, mainTribe } = require('./tribes'); const { Cards } = require('./ref');
let cards, gs, seed, foes, fights, preds, jobs = [], busy = false, lastKey = '', steady = 0, errors = [], buys = null, buyKey = '', buySteady = 0, spot = null, spotKey = '', spotSteady = 0;
let shopEnd = null, gains = null; // mon plateau a la fin de l'achat, et ce que les effets de fin de tour y ont ajoute
let offers, slots, finds, lastMap = null, seen = 0, choosing = false; // cartes proposees pendant la partie
const COPIES = [0, 15, 15, 13, 11, 9, 7, 5];
const fail = (w, e) => { errors.push(w + ' : ' + ((e && e.message) || e)); if (errors.length > 5) errors.shift(); };
function clear() { shopEnd = null; gains = null; foes = new Map(); fights = new Map(); preds = new Map(); jobs = []; lastKey = ''; steady = 0; buys = null; buyKey = ''; spot = null; spotKey = ''; offers = new Map(); slots = []; finds = []; }
async function init(list, bytes) {
  cards = new Cards(list); await wasm.load(bytes); clear(); seed = null; gs = new GameState();
  gs.on('combat', (info, meta) => {
    try {
      if (gs.isDuos || !meta.oppPlayerId) return;
      learn(info.playerBoard.board, meta.turn);
      foes.set(meta.oppPlayerId, { board: info.opponentBoard, turn: meta.turn, tribe: mainTribe(info.opponentBoard.board.map((m) => m.cardId), cards) });
      if (!fights.has(meta.turn)) { const f = { turn: meta.turn, opp: meta.oppPlayerId }; fights.set(meta.turn, f); jobs.unshift({ info, sims: 20000, ms: 700, done: (r) => { Object.assign(f, r); if (r.won < 97 && info.playerBoard.board.length > 1) jobs.push({ reorder: true, info, fight: f }); } }); }
    } catch (e) { fail('combat', e); }
  });
}
// Force d'un adversaire, mesuree sur 37 parties (173 adversaires revus) : total attaque + vie et nombre de serviteurs habituels a chaque tour.
const TYPICAL = [5, 5, 5, 14, 25, 36, 57, 98, 160, 268, 520, 840, 1390, 2100, 2700, 3700, 5000, 6400], BODIES = [1, 1, 1, 2, 3, 4, 5, 6, 6, 7];
const usual = (t) => TYPICAL[Math.min(Math.max(t, 1), TYPICAL.length - 1)], FILL = 'BG30_103'; // FILL : serviteur sans effet en combat
/** Plateau adverse vu il y a quelques tours, vieilli jusqu'a aujourd'hui ; mult : plus fort ou plus faible que prevu. */
function aged(f, turn, mult = 1) {
  const old = f.board.board, gap = turn - f.turn; if (gap <= 0) return f.board;
  const sum = old.reduce((a, m) => a + m.attack + m.health, 0) || 5, goal = usual(turn) * Math.pow(sum / usual(f.turn), Math.pow(0.8, gap)) * mult;
  const board = old.slice(), size = Math.max(old.length, BODIES[Math.min(turn, BODIES.length - 1)]), mid = old.map((m) => m.attack + m.health).sort((x, y) => x - y)[old.length >> 1] || 2;
  for (let i = old.length; i < size; i++) board.push({ entityId: -100 - i, cardId: FILL, attack: mid / 2, health: mid / 2, maxHealth: mid / 2, enchantments: [], tags: {} });
  const now = board.reduce((a, m) => a + m.attack + m.health, 0) || 1, g = goal / now, up = (v) => Math.max(1, Math.round(v * g));
  return { ...f.board, board: board.map((m) => ({ ...m, attack: m.attack ? up(m.attack) : 0, health: up(m.health), maxHealth: up(m.maxHealth ?? m.health) })) };
}
const SPREAD = [-1.53, -0.89, -0.49, -0.16, 0.16, 0.49, 0.89, 1.53]; // huit forces aussi probables les unes que les autres
/** Chances contre un adversaire dont on ne connait qu'un ancien plateau : moyenne sur huit forces plausibles. them(m) donne son plateau pour une force. */
async function guess(info, f, them, sims, ms) {
  const gap = info.gameState.currentTurn - f.turn; if (gap <= 0) return simulate({ ...info, opponentBoard: them(1) }, sims, ms);
  const sd = gap <= 2 ? 0.55 : 0.72, r = { won: 0, tied: 0, lost: 0, kill: 0, die: 0, dealt: 0, taken: 0, sims: 0, missing: [] }; let w = 0, l = 0;
  const k = 1 / SPREAD.length;
  for (const z of SPREAD) {
    const x = await simulate({ ...info, opponentBoard: them(Math.exp(z * sd)) }, Math.ceil(sims * k), ms / 4); for (const i of ['won', 'tied', 'lost', 'kill', 'die']) r[i] += k * x[i];
    r.dealt += k * x.won * x.dealt; w += k * x.won; r.taken += k * x.lost * x.taken; l += k * x.lost; r.sims += x.sims; if (z === 0.16) { r.dealtRange = x.dealtRange; r.missing = x.missing; }
    if (x.lost >= 1 && (!r.takenRange || z === 0.16)) r.takenRange = x.takenRange;
  }
  r.dealt = w ? r.dealt / w : 0; r.taken = l ? r.taken / l : 0; r.takenRange = r.takenRange || [0, 0]; return r;
}
const plainId = (id) => id.replace(/_G$/, ''), lateText = (id) => /end of (your |each )?turn/i.test((cards.getCard(id)?.text || '').replace(/<[^>]+>|\[x\]/g, '').replace(/\s+/g, ' '));
/** Compare mon plateau avant et apres les effets de fin de tour. */
function learn(board, turn) {
  const was = shopEnd; shopEnd = null; gains = null; if (!was) return;
  const by = new Map(was.map((m) => [m.entityId, m])), l = {};
  for (const m of board) { const o = by.get(m.entityId); if (!o) continue; const a = m.attack - o.attack, h = m.health - o.health, k = plainId(m.cardId); (l[k] = l[k] || []).push({ a: Math.max(0, a), h: Math.max(0, h), s: o.attack + o.health }); }
  for (const k in l) l[k].sort((x, y) => y.s - x.s);
  if (Object.values(l).some((v) => v.some((x) => x.a + x.h > 0))) gains = { turn, l, src: was.filter((m) => lateText(m.cardId)).length };
}
/** Mon plateau tel qu'il sera apres mes effets de fin de tour, s'ils font comme au tour d'avant. */
function ready(mine, turn) {
  if (!gains || turn - gains.turn !== 1) return mine;
  const k = gains.src ? Math.min(1, mine.board.filter((m) => lateText(m.cardId)).length / gains.src) : 1; if (!k) return mine;
  const rank = {}, out = new Map();
  for (const m of [...mine.board].sort((x, y) => y.attack + y.health - x.attack - x.health)) { const c = plainId(m.cardId), g = (gains.l[c] || [])[rank[c] = (rank[c] ?? -1) + 1]; if (g) out.set(m, { ...m, attack: m.attack + Math.round(g.a * k), health: m.health + Math.round(g.h * k), maxHealth: (m.maxHealth ?? m.health) + Math.round(g.h * k) }); }
  return { ...mine, board: mine.board.map((m) => out.get(m) || m) };
}
function feed(text) {
  for (const l of text.split('\n')) {
    try { note(l); } catch (e) { fail('cartes', e); }
    if (l.indexOf('Entity=GameEntity tag=STEP value=MAIN_END') > 0 && !gs.inCombat) try { const h = gs.heroOf(true); shopEnd = h ? gs.buildBoard(h, h.get('CONTROLLER'), true).board : null; } catch (e) { fail('fin de tour', e); }
    try { gs.line(l); } catch (e) { fail('journal', e); }
    if (l.indexOf('tag=GAME_SEED value=') > 0) { const s = /GAME_SEED value=(\S+)/.exec(l)[1]; if (s !== seed) { seed = s; clear(); } }
  }
}
/** Releve chaque serviteur propose en taverne (une fois par carte) et chaque decouverte. */
function note(l) {
  if (l.indexOf('DebugPrintPowerList() - Count') > 0) {
    if (gs.entities !== lastMap) { lastMap = gs.entities; seen = 0; }
    if (gs.entities.size === seen) return;
    let i = 0; const tier = Math.max(1, gs.heroOf(true)?.get('PLAYER_TECH_LEVEL') || 1);
    for (const e of gs.entities.values()) {
      if (i++ < seen) continue;
      if (!e.recruit || !e.cardId || e.get('CARDTYPE') !== 'MINION' || e.get('ZONE') !== 'PLAY' || e.get('CONTROLLER') === gs.myPlayerId || gs.inCombat || !cards.getCard(e.cardId)?.isBaconPool) continue;
      offers.set(e.cardId, (offers.get(e.cardId) || 0) + 1); slots[tier] = (slots[tier] || 0) + 1;
    }
    seen = gs.entities.size; return;
  }
  if (l.indexOf('DebugPrintEntityChoices() - ') < 0) return;
  if (l.indexOf('ChoiceType=') > 0) { choosing = l.indexOf('ChoiceType=GENERAL') > 0; if (choosing) finds.push([]); return; }
  const m = choosing && / Entities\[\d+\]=.* cardId=(\S+) player=/.exec(l); if (m) finds[finds.length - 1].push(m[1]);
}
/** Bilan : combien de fois chaque carte a ete proposee, contre l'esperance pour les memes actualisations. */
function report() {
  let tribes = lobbyTribes(gs.lobbyMinions(), cards); const all = tribes.length === 5, expected = {};
  const pool = cards.getCards().filter((c) => c.type === 'Minion' && c.isBaconPool && c.techLevel && !c.premium && !c.id.endsWith('_G')
    && (!all || !c.races || c.races.includes('ALL') || c.races.some((x) => tribes.includes(x))));
  slots.forEach((n, t) => { if (!n) return; const p = pool.filter((c) => c.techLevel <= t); let sum = 0; for (const c of p) sum += COPIES[c.techLevel] || 5; for (const c of p) expected[c.id] = (expected[c.id] || 0) + n * (COPIES[c.techLevel] || 5) / sum; });
  return JSON.stringify({ tribes, offers: Object.fromEntries(offers), expected, finds, slots: slots.reduce((a, b) => a + (b || 0), 0) });
}
async function simulate(info, sims, ms) {
  const missing = blockers(info, cards), r = await wasm.run(toProtocol(info, cards, { sims, threads: 1, timeMs: ms }));
  const n = r.won + r.tied + r.lost; if (!n) throw new Error('aucune simulation');
  const pc = (x) => (100 * x) / n, avg = (h) => { let s = 0, c = 0; for (const k in h) { s += k * h[k]; c += h[k]; } return c ? s / c : 0; };
  // fourchette : 8 combats sur 10 tombent dedans
  const range = (h) => { const e = Object.entries(h).map(([k, v]) => [+k, v]).sort((a, b) => a[0] - b[0]), t = e.reduce((a, x) => a + x[1], 0); const q = (p) => { let c = 0; for (const [k, v] of e) { c += v; if (c >= p * t) return k; } return 0; }; return [q(0.1), q(0.9)]; };
  return { won: pc(r.won), tied: pc(r.tied), lost: pc(r.lost), kill: pc(r.wonLethal), die: pc(r.lostLethal), dealt: avg(r.dmgWon), taken: avg(r.dmgLost), dealtRange: range(r.dmgWon), takenRange: range(r.dmgLost), missing, sims: n };
}
/** Phase d'achat : mon plateau actuel contre le dernier plateau vu de chaque adversaire. */
function planPredictions() {
  if (gs.inCombat || gs.gameOver || !gs.isBattlegrounds || gs.isDuos || !foes.size) return;
  const hero = gs.heroOf(true); if (!hero) return;
  const turn = Math.ceil((gs.entities.get(gs.gameEntityId)?.get('TURN') || 0) / 2), mine = ready(gs.buildBoard(hero, hero.get('CONTROLLER'), true), turn); if (!mine.board.length) return;
  const key = turn + mine.board.map((m) => `${m.cardId},${m.attack},${m.health},${m.divineShield},${m.reborn},${m.taunt},${m.venomous}`).join('|') + [...foes].map(([p, f]) => p + ':' + f.turn);
  if (key !== lastKey) { lastKey = key; steady = 0; return; } // attend que le plateau soit stable
  if (++steady !== 2) return;
  const place = new Map(gs.leaderboard().map((p) => [p.playerId, p])), next = gs.playerEntity(true)?.get('NEXT_OPPONENT_PLAYER_ID');
  jobs = jobs.filter((j) => !j.pred);
  for (const [pid, f] of [...foes].sort((a, b) => (b[0] === next) - (a[0] === next))) {
    const p = place.get(pid); if (p && p.hp <= 0) { preds.delete(pid); continue; }
    const them = (m) => { const now = aged(f, turn, m); return p ? { ...now, player: { ...now.player, hpLeft: p.hp } } : now; };
    const info = { playerBoard: mine, options: { applyDamageCap: true }, gameState: { currentTurn: turn, numberOfPlayersAlive: gs.playersAlive(), anomalies: gs.anomalies(), validTribes: gs.validTribes() } };
    jobs.push({ pred: true, run: async () => { preds.set(pid, { ...await guess(info, f, them, pid === next ? 8000 : 3000, 300), turn: f.turn }); } });
  }
}
/** Chaque serviteur en vente est ajoute a mon plateau puis joue contre le prochain adversaire (ou le dernier vu). */
function planBuys() {
  if (gs.inCombat || gs.gameOver || !gs.isBattlegrounds || gs.isDuos || !foes.size) return;
  const hero = gs.heroOf(true); if (!hero) return; const me = hero.get('CONTROLLER'), next = gs.playerEntity(true)?.get('NEXT_OPPONENT_PLAYER_ID'), turn = Math.ceil((gs.entities.get(gs.gameEntityId)?.get('TURN') || 0) / 2);
  const shop = [...gs.entities.values()].filter((e) => e.get('ZONE') === 'PLAY' && e.get('CARDTYPE') === 'MINION' && e.get('CONTROLLER') !== me && e.get('ZONE_POSITION') > 0 && e.cardId); if (!shop.length) return;
  const mine = ready(gs.buildBoard(hero, me, true), turn), board = mine.board, pid = foes.has(next) && turn - foes.get(next).turn <= 2 ? next : [...foes].sort((a, b) => b[1].turn - a[1].turn)[0][0];
  const key = turn + '/' + pid + '/' + shop.map((e) => e.id) + '/' + board.map((m) => `${m.cardId},${m.attack},${m.health}`); if (key !== buyKey) { buyKey = key; buySteady = 0; return; } if (++buySteady !== 2) return;
  const p = gs.leaderboard().find((x) => x.playerId === pid), f = foes.get(pid), them = (m) => { const now = aged(f, turn, m); return p && p.hp > 0 ? { ...now, player: { ...now.player, hpLeft: p.hp } } : now; }; let weak = 0; board.forEach((m, i) => { if (m.attack + m.health < board[weak].attack + board[weak].health) weak = i; });
  jobs = jobs.filter((j) => !j.buy);
  jobs.push({ buy: true, run: async () => {
    const play = (b, sims) => guess({ playerBoard: { ...mine, board: b }, options: { applyDamageCap: true }, gameState: { currentTurn: turn, numberOfPlayersAlive: gs.playersAlive(), anomalies: gs.anomalies(), validTribes: gs.validTribes() } }, f, them, sims, 120);
    const r = { turn, foe: pid, seen: f.turn, base: await play(board, 3000), cards: {} }; for (const e of shop) { const m = gs.toBoardEntity(e), b = board.length >= 7 ? board.map((x, i) => (i === weak ? m : x)) : [...board, m]; r.cards[e.cardId.replace(/_G$/, '')] = await play(b, 2000); }
    if (key === buyKey) buys = r;
  } });
}
/** Avant le combat : meilleur ordre de mon plateau contre le dernier plateau vu du prochain adversaire. Attend que je ne touche plus a rien. */
function planSpot() {
  if (gs.inCombat || gs.gameOver || !gs.isBattlegrounds || gs.isDuos || !foes.size) return;
  const hero = gs.heroOf(true); if (!hero) return; const next = gs.playerEntity(true)?.get('NEXT_OPPONENT_PLAYER_ID'), turn = Math.ceil((gs.entities.get(gs.gameEntityId)?.get('TURN') || 0) / 2), f = foes.get(next); if (!f || turn - f.turn > 5) { spot = null; return; }
  const mine = ready(gs.buildBoard(hero, hero.get('CONTROLLER'), true), turn), b = mine.board; if (b.length < 3) { spot = null; return; }
  const key = turn + '/' + next + '/' + b.map((m) => `${m.cardId},${m.attack},${m.health},${m.divineShield},${m.reborn}`); if (key !== spotKey) { spotKey = key; spotSteady = 0; spot = null; return; } if (++spotSteady !== 5) return;
  const p = gs.leaderboard().find((x) => x.playerId === next), them = (m) => { const now = aged(f, turn, m); return p && p.hp > 0 ? { ...now, player: { ...now.player, hpLeft: p.hp } } : now; };
  const info = { playerBoard: mine, opponentBoard: them(1), options: { applyDamageCap: true }, gameState: { currentTurn: turn, numberOfPlayersAlive: gs.playersAlive(), anomalies: gs.anomalies(), validTribes: gs.validTribes() } };
  jobs = jobs.filter((j) => !j.spot); jobs.push({ spot: true, run: async () => {
    const r = await guess(info, f, them, 6000, 300), o = { turn, foe: next, seen: f.turn, won: r.won, tied: r.tied, lost: r.lost, die: r.die }; if (key !== spotKey) return; spot = o; if (r.won > 97 || r.won + r.tied < 0.5 && r.lost > 99.5 && f.turn < turn - 2) return;
    const stop = () => key !== spotKey || gs.inCombat || jobs.some((j) => j.buy); const c = await simulate(info, 6000, 300), z = { won: c.won, tied: c.tied, lost: c.lost }; await reorder(info, z, stop);
    if (z.better) { const e = z.better, y = e.gain > 0 ? await guess({ ...info, playerBoard: { ...mine, board: e.from.map((i) => b[i]) } }, f, them, 6000, 300) : r; o.better = { ...e, gain: y.won + y.tied / 2 - r.won - r.tied / 2, won: y.won, tied: y.tied, lost: y.lost }; }
    if (key === spotKey) { if (o.better) spot = { ...o }; else if (!gs.inCombat) spotSteady = 0; } // interrompu par un calcul plus urgent : on reessaie
  } });
}
/** Avec le recul : un autre placement de mes serviteurs aurait-il mieux marche contre ce plateau ? */
async function reorder(info, f, stop) {
  const b = info.playerBoard.board, n = b.length, orders = new Map(), value = (r) => r.won + r.tied / 2, put = (o) => orders.set(o.join(), o);
  let rnd = 12345; const next = () => (rnd = (rnd * 16807) % 2147483647) / 2147483647;
  const total = [1, 1, 2, 6, 24][n] || 1e9;
  for (let i = 0; i < 400 && orders.size < Math.min(36, total); i++) { const o = [...b.keys()]; for (let k = n - 1; k > 0; k--) { const j = Math.floor(next() * (k + 1)); [o[k], o[j]] = [o[j], o[k]]; } put(o); }
  const play = (o, sims, ms) => simulate({ ...info, playerBoard: { ...info.playerBoard, board: o.map((i) => b[i]) } }, sims, ms); let l = [];
  for (const o of orders.values()) { if (stop && stop()) return; l.push([value(await play(o, 500, 80)), o]); }
  // ameliore les meilleurs ordres par petits echanges
  for (let pass = 0; pass < 2 && n > 3; pass++) { l.sort((x, y) => y[0] - x[0]); for (const [, o] of l.slice(0, 2)) for (let k = 0; k < 6; k++) { if (stop && stop()) return; const q = [...o], i = Math.floor(next() * n), j = Math.floor(next() * n), m = q.splice(i, 1)[0]; q.splice(j, 0, m); if (orders.has(q.join())) continue; put(q); l.push([value(await play(q, 500, 80)), q]); } }
  l = l.sort((x, y) => y[0] - x[0]).slice(0, 3); let best = null;
  for (const [, o] of l) { const r = await play(o, 6000, 300); if (!best || value(r) > value(best.r)) best = { r, o }; } // nouveaux tirages : evite de garder un coup de chance
  f.better = { gain: value(best.r) - value(f), won: best.r.won, tied: best.r.tied, lost: best.r.lost, order: best.o.map((i) => b[i].cardId), from: best.o };
}
/** Appele deux fois par seconde par l'appli. Renvoie l'etat en JSON. */
function tick() {
  try { planPredictions(); } catch (e) { fail('prediction', e); } try { planBuys(); } catch (e) { fail('achats', e); } try { planSpot(); } catch (e) { fail('ordre', e); }
  if (!busy && jobs.length) { busy = true; const j = jobs.shift(); if (j.run) j.run().catch((e) => fail('achats', e)).then(() => { busy = false; }); else if (j.reorder) reorder(j.info, j.fight).catch((e) => fail('placement', e)).then(() => { busy = false; }); else simulate(j.info, j.sims, j.ms).then(j.done).catch((e) => fail('simulation', e)).then(() => { busy = false; }); }
  let tribes = []; try { tribes = lobbyTribes(gs.lobbyMinions(), cards); } catch (e) { fail('familles', e); }
  const foe = {}; for (const [p, f] of foes) foe[p] = f.tribe || '';
  return JSON.stringify({ seed: seed || '', tribes, foe, preds: Object.fromEntries(preds), fights: [...fights.values()].filter((f) => f.won !== undefined), buys, spot, waiting: jobs.length + (busy ? 1 : 0), errors });
}
module.exports = { init, feed, tick, report, _: { gs: () => gs, ready, aged, guess, simulate, foes: () => foes } };
