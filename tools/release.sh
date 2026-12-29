#!/bin/bash
# tools/release.sh VER OLDVER "title" NOTESFILE : full tests + release build, then publish. Stops at the first failure.
# OLDVER: the version whose local APK and mapping go (only this one and the one before stay). TRAILERS: extra lines for the commit message.
set -euo pipefail
V=$1 O=$2 T=$3 N=$4; cd "$(dirname "$0")/.."
GW=./gradlew; command -v gradlew-win > /dev/null && GW=gradlew-win
$GW testDebugUnitTest assembleRelease > app/build/release.log 2>&1 || { grep -E "FAILED|^e:|Exception" app/build/release.log | head -40; exit 1; }
python3 - <<'P'
import glob,xml.etree.ElementTree as E
r=[E.parse(f).getroot() for f in glob.glob('app/build/test-results/testDebugUnitTest/*.xml')]
print('tests',sum(int(x.get('tests')) for x in r),'failed',sum(int(x.get('failures'))+int(x.get('errors')) for x in r),'skipped',sum(int(x.get('skipped')) for x in r))
P
cp app/build/outputs/apk/release/app-release.apk CavyLife-$V.apk; cp CavyLife-$V.apk ../CavyLife.apk
cp app/build/outputs/mapping/release/mapping.txt mappings/$V.txt
git add -A
git -c user.name=TACS1997 -c user.email=TACS1997@users.noreply.github.com commit -qm "$V: $T${TRAILERS:+

$TRAILERS}"
git tag v$V; git push -q; git push -q --tags
G=app/build/mapping-$V.txt.gz; gzip -kc mappings/$V.txt > $G
gh release create v$V $G -R TACS1997/cavylife-app -t "v$V (private: R8 mapping)" --notes "R8 mapping"
gh release create v$V CavyLife-$V.apk ../CavyLife.apk -R TACS1997/cavylife-app -t "CavyLife $V" --notes-file "$N"
gh release view v$V -R TACS1997/cavylife-app --json assets --jq '.assets[]|"\(.name) \(.size)"'
rm -f CavyLife-$O.apk mappings/$O.txt; git status --short; git log --oneline -1
