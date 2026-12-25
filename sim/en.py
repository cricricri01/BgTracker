"""Assemble assets/en.tsv depuis lang/*.txt (« francais => anglais »)."""
import glob, os
h = os.path.dirname(os.path.abspath(__file__)) + '/..'; seen = {}; n = 0
for f in sorted(glob.glob(h + '/lang/*.txt')):
    for i, l in enumerate(open(f, encoding='utf-8')):
        l = l.rstrip('\n')
        if not l or l.startswith('#'): continue
        a, s, b = l.partition(' => '); assert s and b, (f, i + 1, l)
        assert a not in seen or seen[a] == b, ('double', a); seen[a] = b
        import re
        k = a.count('{}') + a.count('{w}'); used = re.findall(r'\{(\d*)\}', b); assert len(used) <= k + 9 and all(int(u) <= k for u in used if u) and sum(u == '' for u in used) <= k, (f, i + 1, l)
open(h + '/assets/en.tsv', 'w', encoding='utf-8').write(''.join(a + '\t' + b + '\n' for a, b in seen.items())); print(len(seen), 'phrases')
