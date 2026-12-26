# Add strings in EN and PT at once. usage: python3 tools/add_strings.py SPEC  (run from the repo root)
# SPEC: one per line "key|English|Português" (escape apostrophes as \' ). Fails on a duplicate key, writes nothing then.
import sys, re
R = 'app/src/main/res/'
lines = [l for l in open(sys.argv[1], encoding='utf-8').read().splitlines() if l.strip()]
en, pt = [], []
for line in lines:
    k, e, p = line.split('|')
    en.append(f'    <string name="{k}">{e}</string>'); pt.append(f'    <string name="{k}">{p}</string>')
for f, l in ((R + 'values/strings.xml', en), (R + 'values-pt/strings.xml', pt)):
    t = open(f, encoding='utf-8').read()
    for x in l:
        k = re.search(r'name="([^"]+)"', x).group(1)
        if f'name="{k}"' in t: sys.exit('duplicate ' + k)
    open(f, 'w', encoding='utf-8').write(t.replace('</resources>', '\n'.join(l) + '\n</resources>'))
print('added', len(en))
