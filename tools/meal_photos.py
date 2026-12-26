"""Finds an openly licensed photo on Wikimedia Commons for each built-in meal (assets/meals.json) and writes
app/src/main/assets/meal_photos/<id>.webp (480x320, resized and cropped) plus meal_photos.json (credits).
Only CC0, public domain, CC BY and CC BY-SA files are used; every photo is credited in Licences.
Choices are kept in tools/meal_photos_pick.json so reruns don't change them; set an entry to a "File:..." title to choose by hand,
or to "" to search again. Usage: python tools/meal_photos.py [meal ids...]"""
import io, json, pathlib, re, sys, time, urllib.error, urllib.parse, urllib.request
from PIL import Image

ROOT = pathlib.Path(__file__).parent.parent
OUT = ROOT / 'app/src/main/assets/meal_photos'
PICKS = ROOT / 'tools/meal_photos_pick.json'
UA = {'User-Agent': 'CavyLife-build-script/1.0 (open-source app asset tool)'}
NOT_PHOTO = re.compile(r'painting|still.?life|museum|drawing|illustration|engraving|lithograph|poster|logo|label|map|stamp|\\(1[0-9]{3}\\)|\\b1[5-8][0-9]{2}\\b', re.I)
OK = re.compile(r'^(CC0|Public domain|PD|CC BY(-SA)? [0-9.]+)', re.I)

# Search words for meals whose name alone finds poor matches.
QUERY = {
    'oats_banana': 'porridge banana', 'oats_berries_soy': 'porridge blueberries', 'overnight_oats': 'overnight oats', 'greek_berries': 'yogurt strawberries walnuts',
    'yogurt_granola': 'yogurt granola kiwi', 'eggs_toast': 'scrambled eggs toast', 'cheese_toast': 'toast cheese tomato', 'ham_roll': 'ham cheese sandwich roll',
    'pb_toast': 'peanut butter banana toast', 'avocado_toast': 'avocado toast egg', 'tofu_scramble': 'tofu scramble', 'omelette_keto': 'mushroom omelette',
    'eggs_bacon': 'fried eggs bacon', 'cottage_fruit': 'cottage cheese pear', 'smoothie': 'berry smoothie', 'protein_oats': 'porridge peanut butter',
    'bagel_creamcheese': 'bagel cream cheese salmon', 'egg_muffins': 'egg muffins vegetables', 'fruit_salad_yogurt': 'fruit salad yogurt', 'chia_pudding': 'chia pudding mango',
    'caldo_verde': 'caldo verde', 'bacalhau_bras': 'bacalhau à brás', 'arroz_frango': 'arroz de frango', 'bitoque': 'bitoque', 'caldeirada': 'caldeirada',
    'feijoada_light': 'feijoada portuguesa', 'grao_bacalhau': 'grão com bacalhau', 'frango_assado': 'frango assado', 'prego': 'prego no pão', 'bifana': 'bifana',
    'octopus_salad': 'salada de polvo', 'pescada_cozida': 'pescada cozida', 'squid_grilled': 'lulas grelhadas', 'shakshuka': 'shakshuka', 'tortilla_espanola': 'tortilla de patatas',
    'sopa_pedra': 'sopa da pedra', 'sopa_grao': 'chickpea soup', 'arroz_tomate_peixe': 'arroz de tomate', 'arroz_feijao_febras': 'febras', 'empadao_carne': 'empadão',
    'empadao_atum': 'shepherd pie', 'bacalhau_natas': 'bacalhau com natas', 'frango_estufado': 'chicken stew peas carrots', 'arroz_grelos_sardinha': 'grilled sardines',
    'peixe_forno': 'baked fish potatoes', 'jardineira': 'beef stew potatoes carrots', 'pescada_ervilhas': 'hake peas', 'arroz_atum': 'tuna rice',
    'squid_rice': 'arroz de lulas', 'cod_tomato': 'cod tomato sauce', 'turkey_stew': 'turkey stew', 'egg_roll_bowl': 'pork cabbage stir fry',
    'apple_almonds': 'apple almonds', 'greek_honey': 'greek yogurt honey', 'carrots_hummus': 'carrot sticks hummus', 'ricecakes_pb': 'rice cakes peanut butter',
    'banana_snack': 'banana walnuts', 'edamame_snack': 'edamame', 'cheese_cucumber_keto': 'cheese cucumber', 'eggs_snack_keto': 'boiled eggs', 'cottage_snack': 'cottage cheese strawberries',
    'choc_nuts': 'dark chocolate cashews', 'orange_snack': 'orange almonds', 'pear_cheese': 'pear cheese', 'popcorn_snack': 'popcorn', 'yogurt_seeds': 'yogurt blueberries',
    'pistachio_tangerine': 'pistachios', 'crackers_cheese': 'crackers cheese', 'protein_shake': 'milkshake banana', 'celery_pb': 'celery peanut butter', 'dates_walnuts': 'dates walnuts',
    'melon_ham': 'melon prosciutto', 'fruit_nut_snack': 'grapes cashews', 'kiwi_yogurt': 'kiwi yogurt', 'hummus_crackers': 'hummus crackers', 'tuna_cucumber_keto': 'tuna cucumber',
    'cottage_pineapple': 'cottage cheese pineapple', 'cottage_tomato': 'cottage cheese tomato', 'mozz_crackers': 'mozzarella tomato', 'roasted_chickpeas': 'roasted chickpeas',
    'apple_pb': 'apple peanut butter', 'pear_walnuts': 'pear walnuts', 'greek_chia_berries': 'yogurt chia berries', 'peanuts_snack': 'peanuts tangerine', 'ricecake_cottage': 'rice cakes',
    'banana_pb': 'banana peanut butter', 'ham_cheese_rolls_keto': 'ham cheese rolls', 'egg_tomato_snack': 'boiled egg cherry tomatoes', 'green_smoothie': 'green smoothie',
    'mango_yogurt_snack': 'mango yogurt', 'figs_cheese': 'figs cheese', 'toast_butter_milk': 'galão torrada', 'mango_yogurt_bowl': 'yogurt bowl mango',
    'tofu_wrap_breakfast': 'breakfast burrito', 'omelette_spinach_feta': 'spinach omelette', 'vegan_toast_tomato': 'avocado toast tomato', 'hummus_toast': 'hummus toast',
    'pb_oats_vegan': 'porridge apple', 'ham_cheese_omelette_keto': 'ham cheese omelette', 'greek_nuts_keto': 'yogurt raspberries', 'egg_potato_hash': 'potato hash egg',
}

def get(url):
    for wait in (0, 15, 45, 90):  # Commons asks scripts to slow down (HTTP 429): back off and retry
        time.sleep(wait)
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60) as r: return r.read()
        except urllib.error.HTTPError as e:
            if e.code != 429: raise
    raise RuntimeError('rate limited')

def api(params):
    return json.loads(get('https://commons.wikimedia.org/w/api.php?' + urllib.parse.urlencode(dict(params, format='json', formatversion=2))))

def clean(html):
    return re.sub(r'\s+', ' ', re.sub(r'<[^>]+>', '', html or '')).strip()[:120]

def info(pages):
    for p in pages:
        ii = (p.get('imageinfo') or [{}])[0]
        md = ii.get('extmetadata', {})
        lic = clean(md.get('LicenseShortName', {}).get('value'))
        if ii.get('mime') not in ('image/jpeg', 'image/png') or not OK.match(lic) or ii.get('width', 0) < 400: continue
        if NOT_PHOTO.search(p['title']): continue  # paintings, drawings, museum pieces, logos
        yield dict(file=p['title'], license=lic, author=clean(md.get('Artist', {}).get('value')) or 'unknown',
                   url=ii.get('descriptionurl'), thumb=ii.get('thumburl'))

def find(query, title=None):
    base = dict(action='query', prop='imageinfo', iiprop='url|extmetadata|mime|size', iiurlwidth=640)
    if title: return next(info(api(dict(base, titles=title))['query'].get('pages', [])), None)
    r = api(dict(base, generator='search', gsrsearch=f'filetype:bitmap {query} -painting -drawing -museum', gsrnamespace=6, gsrlimit=15))
    pages = sorted(r.get('query', {}).get('pages', []), key=lambda p: p.get('index', 99))
    return next(info(pages), None)

def save(meal_id, thumb):
    data = get(thumb)
    im = Image.open(io.BytesIO(data)).convert('RGB')
    w, h = im.size; tw, th = 480, 320  # 3:2, centre crop
    sc = max(tw / w, th / h); im = im.resize((round(w * sc), round(h * sc)), Image.LANCZOS)
    l, t = (im.width - tw) // 2, (im.height - th) // 2
    im.crop((l, t, l + tw, t + th)).save(OUT / f'{meal_id}.webp', 'WEBP', quality=62, method=6)

def main():
    meals = json.load(open(ROOT / 'app/src/main/assets/meals.json', encoding='utf-8'))
    picks = json.load(open(PICKS, encoding='utf-8')) if PICKS.exists() else {}
    credits_path = OUT / 'meal_photos.json'
    credits = json.load(open(credits_path, encoding='utf-8')) if credits_path.exists() else {}
    OUT.mkdir(parents=True, exist_ok=True)
    only = set(sys.argv[1:])
    for m in meals:
        mid = m['id']
        if only and mid not in only: continue
        if not only and mid in credits and (OUT / f'{mid}.webp').exists(): continue
        chosen = picks.get(mid) or None
        if chosen == '-':  # rejected by hand after review: no photo, the app shows an icon
            credits.pop(mid, None); (OUT / f'{mid}.webp').unlink(missing_ok=True); continue
        try:
            hit = find(QUERY.get(mid, m['en']), chosen if chosen and chosen.startswith('File:') else None)
            if hit is None and not chosen:  # fall back to the main words of the name
                hit = find(' '.join(re.sub(r'\(.*?\)', '', m['en']).replace(' with ', ' ').replace(' and ', ' ').split()[:3]))
        except Exception as e:
            print('!', mid, e, flush=True); time.sleep(5); continue
        if hit is None: print('-', mid, 'no photo'); continue
        save(mid, hit['thumb'])
        picks[mid] = hit['file']
        credits[mid] = {k: hit[k] for k in ('file', 'author', 'license', 'url')}
        print('+', mid, hit['file'][:60].encode('ascii', 'replace').decode(), hit['license'], flush=True)
        json.dump(picks, open(PICKS, 'w', encoding='utf-8'), ensure_ascii=False, indent=0)
        json.dump(credits, open(credits_path, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
        time.sleep(2)
    credits = {k: v for k, v in credits.items() if (OUT / f'{k}.webp').exists()}  # only photos that ship
    json.dump(credits, open(credits_path, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
    # Plain-text credits for the Licences screen.
    lines = ['Meal photos from Wikimedia Commons (resized and cropped). Each is used under its own licence:', '']
    for mid in sorted(credits):
        c = credits[mid]; lines.append(f"{c['file'][5:]} — {c['author']} — {c['license']} — {c['url']}")
    (ROOT / 'app/src/main/assets/licences/meal-photos.txt').write_text('\n'.join(lines) + '\n', encoding='utf-8')
    print(len(credits), 'photos')

if __name__ == '__main__':
    main()
