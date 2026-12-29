#!/bin/bash
# How many people used the app each month: downloads of the one-line files every phone fetches once a month (Updater.count).
# The private and the public version each have their own. usage: tools/users.sh        (tools/users.sh make: creates missing files up to 2030-12)
set -e
for repo in cavylife-releases cavylife-app; do
  if [ "$1" = make ]; then
    d=$(mktemp -d); for y in 2027 2028 2029 2030; do for m in 01 02 03 04 05 06 07 08 09 10 11 12; do echo ok > "$d/$y-$m.txt"; done; done; echo ok > "$d/2026-12.txt"
    gh release view count -R TACS1997/$repo >/dev/null 2>&1 || gh release create count -R TACS1997/$repo --prerelease --latest=false -t "Monthly count" -n "Not a version of the app. Each phone downloads one of these small files once a month, so the number of people using the app can be counted without knowing who they are. It can be switched off in Me > About."
    have=$(gh release view count -R TACS1997/$repo --json assets --jq '.assets[].name'); for f in "$d"/*.txt; do grep -qx "$(basename "$f")" <<< "$have" || echo "$f"; done | xargs -r gh release upload count -R TACS1997/$repo
    rm -rf "$d"
  fi
  echo "== $repo"
  gh release view count -R TACS1997/$repo --json assets --jq '.assets | sort_by(.name)[] | select(.downloadCount > 0) | "\(.name | rtrimstr(".txt"))  \(.downloadCount)"'
done
