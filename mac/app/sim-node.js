// Fait tourner sim.js + bgsim.wasm hors navigateur : une ligne JSON par message sur l'entree et la sortie.
const fs = require('fs'), path = require('path'), vm = require('vm'), dir = process.argv[2];
const say = o => process.stdout.write(JSON.stringify(o) + '\n'); console.log = console.info = console.debug = (...a) => console.error(...a);
const src = fs.readFileSync(path.join(dir, 'sim.js'), 'utf8'); const Sim = vm.runInThisContext('(function(){' + src + '\nreturn Sim;})')();
const ready = Sim.init(JSON.parse(fs.readFileSync(path.join(dir, 'cards.json'), 'utf8')), new Uint8Array(fs.readFileSync(path.join(dir, 'bgsim.wasm')))).then(() => say({ ready: 1 }), e => { say({ failed: String((e && e.stack) || e) }); process.exit(1); });
require('readline').createInterface({ input: process.stdin, crlfDelay: Infinity }).on('line', l => { ready.then(() => { const o = JSON.parse(l); if (o.feed) Sim.feed(o.feed); else if (o.tick) say({ state: Sim.tick() }); else if (o.report) say({ report: String(Sim.report()), id: o.report }); }).catch(e => { console.error(e); say({ state: Sim.tick() }); }); }).on('close', () => process.exit(0));
