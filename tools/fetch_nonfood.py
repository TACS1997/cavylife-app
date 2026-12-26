# Hygiene, home and pet products sold in Portugal (Open Beauty / Products / Pet Food Facts, ODbL), for tools/build_foods.py.
# usage: python3 -I tools/fetch_nonfood.py OUT_DIR   (about 5 minutes: these services allow 10 searches a minute)
import json, os, subprocess, sys, time
out = sys.argv[1]; os.makedirs(out, exist_ok=True)
for d in ('openbeautyfacts', 'openproductsfacts', 'openpetfoodfacts'):
    page = 1
    while True:
        r = subprocess.run(['curl', '-s', '-m', '90', '-A', 'CavyLife-data-build/1.0 (personal app)', f'https://world.{d}.org/api/v2/search?countries_tags=en:portugal'
            f'&page_size=100&page={page}&fields=code,product_name,product_name_pt,brands,stores_tags,categories_tags,lang,quantity'], capture_output=True).stdout
        j = json.loads(r)
        json.dump(j, open(os.path.join(out, f'{d}_{page}.json'), 'w'))
        if page * 100 >= j['count']: break
        page += 1; time.sleep(7)
    print(d, j['count'], flush=True)
