# Downloads every Open Food Facts product sold in Portugal (ODbL), for tools/build_foods.py.
# usage: python3 -I tools/fetch_off.py OUT_DIR   (about 5 minutes; run it again to fetch only the missing pages)
# The search service stops at 10,000 results per question, so it asks year by year (when the product was created).
import datetime, json, os, subprocess, sys, time
out = sys.argv[1]; os.makedirs(out, exist_ok=True)
FIELDS = 'code,product_name,product_name_pt,brands,nutriments,serving_quantity,categories_tags,categories,lang,unique_scans_n,stores,quantity'
def ask(q, page):
    for wait in (2, 10, 30, 60):
        r = subprocess.run(['curl', '-s', '-m', '60', '-A', 'CavyLife-data-build/1.0 (personal app)', '-G', 'https://search.openfoodfacts.org/search',
            '--data-urlencode', 'q=' + q, '--data-urlencode', 'page_size=100', '--data-urlencode', f'page={page}',
            '--data-urlencode', 'sort_by=-unique_scans_n', '--data-urlencode', 'fields=' + FIELDS], capture_output=True).stdout
        try:
            d = json.loads(r)
            if 'hits' in d: time.sleep(0.6); return d
        except ValueError: pass
        time.sleep(wait)
    sys.exit(f'no answer for page {page} of {q}')
for y in range(2012, datetime.date.today().year + 1):
    a, b = (int(datetime.datetime(x, 1, 1).timestamp()) for x in (y, y + 1))
    page = 1
    while True:
        f = os.path.join(out, f'pg{y}{page:03}.json')
        if not os.path.exists(f):
            d = ask(f'countries:"en:portugal" AND created_t:[{a} TO {b - 1}]', page)
            json.dump(d, open(f + '.tmp', 'w')); os.replace(f + '.tmp', f)
        else: d = json.load(open(f))
        if page * 100 >= d['count'] or not d['hits']: break
        page += 1
    print(y, d['count'], flush=True)
