# Replace text in a file and keep its line endings (some .kt files are CRLF). usage: python3 tools/edit_keep_crlf.py FILE < spec
# spec blocks: "@@@OLD\n...\n@@@NEW\n...\n@@@END\n"; each OLD must occur exactly once, else nothing is written.
import sys
f=sys.argv[1]; b=open(f,'rb').read().decode('utf-8'); crlf='\r\n' in b
t=b.replace('\r\n','\n'); spec=sys.stdin.read()
for blk in spec.split('@@@OLD\n')[1:]:
    old,rest=blk.split('@@@NEW\n',1); new=rest.split('@@@END',1)[0]
    old=old[:-1] if old.endswith('\n') else old; new=new[:-1] if new.endswith('\n') else new
    n=t.count(old)
    if n!=1: sys.exit(f"{f}: found {n}x: {old[:80]!r}")
    t=t.replace(old,new)
if crlf: t=t.replace('\n','\r\n')
open(f,'wb').write(t.encode('utf-8')); print("ok",f)
