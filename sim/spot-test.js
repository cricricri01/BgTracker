// arrete le journal en phase d'achat, plusieurs fois, et regarde "spot"
const fs=require('fs'),vm=require('vm');process.chdir('/home/claude/sim');const c={console,TextDecoder,TextEncoder,WebAssembly,performance,Date,Promise,setTimeout};vm.createContext(c);vm.runInContext(fs.readFileSync('sim.js','utf8')+';this.Sim=Sim',c);
(async()=>{const S=c.Sim;await S.init(JSON.parse(fs.readFileSync('cards.json')),new Uint8Array(fs.readFileSync('bgsim.wasm')));
const L=fs.readFileSync(process.argv[2],'utf8').split('\n').filter(l=>l.includes('GameState.')&&!l.includes('DebugPrintOptions'));
let at=[];L.forEach((l,i)=>{if(/tag=BACON_IN_COMBAT_PHASE value=1/.test(l))at.push(i)});let p=0;
for(const e of at){S.feed(L.slice(p,e-1).join('\n'));p=e-1;let t=Date.now(),o,first=0;const gs=S._.gs(),pe=gs.playerEntity(true);if(pe&&process.argv[3])pe.tags.NEXT_OPPONENT_PLAYER_ID=+process.argv[3];for(let i=0;i<400;i++){o=JSON.parse(S.tick());await new Promise(r=>setTimeout(r,15));if(o.spot&&!first)first=Date.now()-t;if(i>12&&!o.waiting)break}
console.log('avant combat',JSON.stringify(o.spot),'premier',first,'ms total',Date.now()-t,'err',o.errors)}})();
