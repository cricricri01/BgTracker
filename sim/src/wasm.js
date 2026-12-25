'use strict';
// Moteur C++ en WebAssembly, avec le strict necessaire de WASI (horloge, sortie d'erreur).
let mod = null; const dec = new TextDecoder(), enc = new TextEncoder();
async function load(bytes) { mod = await WebAssembly.compile(bytes); }
async function run(protocol) {
  let mem; const dv = () => new DataView(mem.buffer);
  const zero = () => 0;
  const wasi = {
    fd_close: zero, fd_seek: zero, environ_get: zero, proc_exit: (c) => { throw new Error('moteur arrete ' + c); },
    environ_sizes_get: (a, b) => { dv().setUint32(a, 0, true); dv().setUint32(b, 0, true); return 0; },
    clock_time_get: (id, p, out) => { dv().setBigUint64(out, BigInt(Math.round((id === 0 ? Date.now() : performance.now()) * 1e6)), true); return 0; },
    fd_write: (fd, iov, n, out) => { let s = 0; for (let i = 0; i < n; i++) s += dv().getUint32(iov + 8 * i + 4, true); dv().setUint32(out, s, true); return 0; },
  };
  const inst = await WebAssembly.instantiate(mod, { wasi_snapshot_preview1: wasi }); const e = inst.exports; mem = e.memory; e._initialize();
  const b = enc.encode(protocol), p = e.bgsim_input(b.length); new Uint8Array(mem.buffer, p, b.length).set(b);
  const r = e.bgsim_run(b.length), o = JSON.parse(dec.decode(new Uint8Array(mem.buffer, r, e.bgsim_result_len())));
  if (o.error) throw new Error(o.error); return o;
}
module.exports = { load, run, available: () => !!mod };
