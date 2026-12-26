# Builds app/src/main/assets/foods_pt.json (Portuguese dishes and supermarket products) and shop.json (things to buy without nutrition).
# usage (from the repo root): python3 -I tools/build_foods.py CIQUAL_CSV OFF_PAGES_DIR NONFOOD_DIR
#   CIQUAL_CSV: Table Ciqual 2020 (CC BY 4.0, https://zenodo.org/records/4770202) converted to CSV with LibreOffice:
#     soffice --headless --convert-to csv:"Text - txt - csv (StarCalc)":44,34,76 "Table Ciqual 2020_ENG_2020 07 07.xls"
#   OFF_PAGES_DIR: pg1.json..pgN.json from search.openfoodfacts.org (ODbL), see tools/fetch_off.py
#   NONFOOD_DIR: hygiene, home and pet products, see tools/fetch_nonfood.py
# Extra fields: "s" store letters (STORES), "z" pack size in g or ml. "en" is left out when it is the same as "pt".
# Ids: "x<barcode or name>" only for shopping (no nutrition known), "c<code>" a CIQUAL food, "r<slug>" a dish worked out here from its recipe (CIQUAL + USDA ingredients), "o<barcode>" a product.
import csv, glob, html, json, os, re, sys, unicodedata
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # recipes_pt.py next to this file (also under python -I)
from recipes_pt import DIRECT, RECIPES
from shop_items import AISLES, items as everyday

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ciq_csv, off_dir, non_dir = sys.argv[1:4]

def num(x):
    x = (x or '').strip().replace(',', '.')
    if x in ('', '-'): return None
    if x.startswith('traces'): return 0.0
    if x.startswith('<'): return float(x[1:].strip()) / 2
    return float(x)

# ---- CIQUAL: per 100 g ----
ciq = {}
rows = list(csv.reader(open(ciq_csv, encoding='utf-8')))
h = rows[0]
col = {name: h.index(name) for name in h}
K, P, C, F, FI = (col['Energy, Regulation EU No 1169/2011 (kcal/100g)'], col['Protein (g/100g)'], col['Carbohydrate (g/100g)'],
                  col['Fat (g/100g)'], col['Fibres (g/100g)'])
ALC = col.get('Alcohol (g/100g)')
for r in rows[1:]:
    p, c, f, fi = (num(r[i]) or 0.0 for i in (P, C, F, FI))
    alc = (num(r[ALC]) or 0.0) if ALC is not None else 0.0
    k = num(r[K])
    if k is None: k = 4 * p + 4 * c + 9 * f + 2 * fi + 7 * alc  # EU factors when the table has no energy value
    ciq[r[6]] = dict(k=k, p=p, c=c, f=f, fi=fi, name=r[7])

usda = {x['id']: x for x in json.load(open(os.path.join(ROOT, 'app/src/main/assets/foods.json'), encoding='utf-8'))}

def ref(r):
    if r.startswith('c:'): return ciq[r[2:]]
    if r.startswith('u:'): return usda[r[2:]]
    if r == 'water': return dict(k=0, p=0, c=0, f=0, fi=0)
    raise KeyError(r)

out = []
def add(fid, pt, en, g, v, unit=None, ug=None, extra={}):
    e = dict(id=fid, **({} if en == pt else {'en': en}), pt=pt, g=g, k=round(v['k'], 1), p=round(v['p'], 1), c=round(v['c'], 1), f=round(v['f'], 1), fi=round(v.get('fi', 0) or 0, 1))
    if unit: e['u'] = unit; e['ug'] = float(ug)
    e.update(extra)
    out.append(e)

for code, pt, en, g, unit, ug in DIRECT:
    add('c' + code, pt, en, g, ciq[code], unit, ug)

for slug, pt, en, g, items, cooked, unit, ug in RECIPES:
    raw = sum(gr for _, gr in items)
    tot = {k: sum(ref(r).get(k, 0) * gr / 100 for r, gr in items) for k in ('k', 'p', 'c', 'f', 'fi')}
    w = raw * cooked  # weight after cooking (water lost frying/baking, or kept in soups: 1.0)
    add('r' + slug, pt, en, g, {k: v * 100 / w for k, v in tot.items()}, unit, ug)

def key(s): return re.sub(r'\s+', ' ', unicodedata.normalize('NFD', s.lower()).encode('ascii', 'ignore').decode()).strip()

# ---- Open Food Facts: products sold in Portugal, with a Portuguese name and believable numbers ----
# The group comes from words in the Portuguese name without its brand (first match wins, so
# "iogurte de morango" is dairy and "bolacha de chocolate" sweet). Used for the shopping list order and meal-plan allergies.
WORDS = [('pet', r'\bcaes\b|(?<!linguas de )(?<!peixe )(?<!peixe-)\bgatos?\b|\bracao\b|friskies|royal canin|pedigree|whiskas'),
         ('spice', r'^(molho|vinagre|mostarda|ketchup|tomato ketchup|maionese|tempero|especiaria|caldos? (de )?(galinha|carne|legumes|peixe|marisco)|pesto|piri|sal\b|flor de sal|pimentao|pimenta|colorau|oregaos|canela|creme (de|a base de) .*balsam)|mostarda|ketchup'),
         ('grain', r'^(massa|macarr|esparguete|ninhos|pasta ninhos|espirais|penne|fusilli|noodles|raviol|tortellini|cappelletti|gnocchi|wraps?\b|tortilha|arroz|pao\b(?! de (lo|deus|leite|especiarias|queijo|alho))|farinha)'),
         ('drink', r'ice.?tea|iced tea|whey|proteina (concentrada|em po|isolada)|protein (concentrate|isolate)'),
         ('sweet', r'past(el|eis) de (feijao|nata|amendoa|tentugal|belem)|gelatina|broinha|linguas de gato|ovos? de chocolate|pudim|flan\b|pipocas doces|^bolo\b|^bolachas?\b|^barr(it)?as?\b|^gelados?\b|^gomas?\b'),
         ('veg', r'batata.?doce'), ('fast', r'batatas? fritas?|batata palha|pipocas|chips|pringles|pizza|lasanha|nuggets|croquete|rissol|empad|refeicao|panado|douradinhos|snack'),
         ('nuts', 'manteiga de amendoim|creme de amendoim|creme de avela'),
         ('grain', r'\bpao|tostas|broa'),
         ('drink', 'sumo|agua|refrigerante|cerveja|vinho|nectar|\\bcha\\b|cafe|bebida|limonada|cola\\b|sangria|licor|kombucha'),
         ('dairy', 'leite|iogurte|queijo|natas|manteiga\\b|kefir|requeijao|mozzarella|mascarpone|skyr|ricotta|creme fresco'),
         ('egg', '\\bovos?\\b'),
         ('fish', 'atum|sardinha|petinga|bacalhau|salmao|pescada|camarao|polvo|lula|cavala|marisco|peixe|delicias do mar|ameijoa|mexilhao|carapau|\\bchocos?\\b|gamba|surimi|anchova|truta|dourada|robalo'),
         ('meat', 'fiambre|chourico|presunto|frango|peru\\b|carne|salsicha|hamburguer|bacon|porco|vaca|novilho|paio|mortadela|salame|alheira|morcela|farinheira|pato|lombo|costeleta|bife'),
         ('sweet', 'bolacha|biscoit|chocolate|bolos?\\b|\\bdoces?\\b|gelado|compota|marmelada|cereais de chocolate|wafer|croissant|bombom|bombons|rebucado|gomas|pudim|mousse|tarte|bola de berlim|pastel de nata|queque|madalena|nutella|caramelo|mel\\b|acucar'),
         ('grain', 'pao|tostas|cereais|massa|esparguete|arroz|aveia|granola|muesli|farinha|tortilha|wrap|penne|fusilli|tagliatelle|lasanha|cuscuz|quinoa|bolacha de agua'),
         ('legume', 'feijao|grao|lentilha|ervilha|favas|soja|hummus|tofu|edamame'),
         ('nuts', 'amendoa|\\bnoz|nozes|amendoim|caju|aveleira|avela|pistacio|sementes|pinhao|castanha'),
         ('fat', 'azeite|oleo|margarina|maionese|manteiga de amendoim|banha|molho'),
         ('fruit', r'\bmacas?\b|banana|laranja|\bperas?\b|morango|mirtilo|framboesa|\buvas?\b|kiwi|ananas|\bmangas?\b|pessego|ameixa|cereja|melao|melancia|limao|figo|tamara|passas|fruta'),
         ('veg', 'alface|tomate|cenoura|brocolo|espinafre|couve|cebola|alho\\b|pimento|cogumelo|curgete|beringela|pepino|abobora|legumes|salada|batata|milho|grelos|agriao|rucula')]
WORDS = [(g, re.compile(w)) for g, w in WORDS]
# When the name says nothing (other languages, brand names): Open Food Facts' own categories, first match wins.
CATS = [('dairy', 'yogurts|fermented-milk'), ('sweet', 'candies|confectioner|chocolates|chocolate-bars|bonbons|biscuits|cakes|pastries|ice-creams|frozen-desserts|chewing-gum|gummi|marshmallow|sweet-spreads|jams|honeys|sugars|viennoiser|desserts|sweet-snacks'),
        ('fast', 'crisps|salty-snacks|appetizers|pizzas|sandwiches|meals'), ('drink', '^en:beverages$|waters$|juices|sodas|beers|wines|coffees|^en:teas'),
        ('dairy', 'dairies|cheeses|yogurts|milks|butters'), ('fish', 'seafood|fishes'), ('meat', 'meats|sausages|hams'), ('egg', '^en:eggs$'),
        ('nuts', 'nuts|seeds$'), ('legume', 'legumes|plant-based-meat'), ('spice', 'condiments|sauces|spices|vinegars|salts|broths'), ('fat', 'fats|oils'),
        ('grain', 'cereals|breads|pastas|flours|rices'), ('fruit', 'fruits$'), ('veg', 'vegetables')]
def group(name, cats=()):
    k = re.sub(r'\s*\([^()]*\)$|pingo doce', '', key(name)).strip()  # "Pingo Doce" is not a sweet
    for g, w in WORDS:
        if w.search(k): return g
    for g, w in CATS:
        if any(re.search(w, c) for c in cats): return g
    return 'mine'  # shown as Other

# ---- Stores: the shop tag of each product, or the store's own brand ----
STORES = [('c', 'continente|modelo', 'continente|contemporal|area viva'),
          ('p', 'pingo.?doce', 'pingo.?doce'),
          ('l', 'lidl', 'lidl|milbona|solevita|snack.?day|crownfield|alesto|freeway|saskia|vitasia|combino|italiamo|mcennedy|sondey|lord nelson|favorina|kania|chef select|vemondo|harvest basket|pilos|belbake|freshona|nixe|baresa|tastino|fin carre|mister choc|gelatelli|bon gelati|ocean sea|perlenbacher|dulano|realvalle|cien|formil|w5|bellarom|maribel|dentalux|floralys|orlando'),
          ('m', 'mercadona', 'mercadona|hacendado|deliplus|bosque verde|compy'),
          ('a', 'auchan|jumbo', 'auchan|jumbo|polegar|cosmia|rik.?(et|&).?rok'),
          ('d', '^aldi', 'aldi|milsani|lacura|gut ?bio|moser roth|choceur|casa morando|trader joe|rio d.?oro|cucina nobile|knusperone|sun snacks|mamia|almare|golden seafood|tandil'),
          ('i', 'intermarche|mousquetaires', 'intermarche|por ?si\\b|chabrior|paturages|monique ranou|top budget|bouton d.?or|labell|fiorini|ivoria'),
          ('n', 'minipreco|^dia$', 'minipreco|dia|al punto|vegecampo')]
STORES = [(a, re.compile(b), re.compile(r'^(' + c + r')\b')) for a, b, c in STORES]
def stores(tags, brand):
    tags = [key(x).replace('-', ' ') for x in (tags if isinstance(tags, list) else (tags or '').split(','))]
    return ''.join(a for a, tag, own in STORES if own.search(key(brand).replace('-', ' ')) or any(tag.search(x) for x in tags))

def pack(q):
    """'6 x 33 cl' -> 1980 (g or ml), None when it is not a weight or volume."""
    m = re.search(r'(?:(\d+)\s*[x*]\s*)?(\d+(?:[.,]\d+)?)\s*(kg|g|gr|mg|l|lt|dl|cl|ml)\b', (q or '').lower())
    if not m: return None
    v = float(m[2].replace(',', '.')) * int(m[1] or 1) * {'kg': 1000, 'l': 1000, 'lt': 1000, 'dl': 100, 'cl': 10, 'mg': 0.001}.get(m[3], 1)
    return round(v) if 1 <= v <= 20000 else None

def label_of(p):
    """The shown name with its brand, or None: no name, another alphabet, just a barcode, or a language the app does not use."""
    code = str(p.get('code', ''))
    pt = (p.get('product_name_pt') or '').strip()
    name = pt or (p.get('product_name') or '').strip()
    portuguese = pt or p.get('lang') == 'pt' or code.startswith('560')
    if not portuguese and p.get('lang') not in ('en', 'es', 'fr'): return None, ''
    name = re.sub(r'\s+', ' ', html.unescape(name)).strip(' +-*"\'.,;:|_/')  # "&quot;Queso&quot;" and "+ Linha" would sort before everything
    if name[:1].islower(): name = name[0].upper() + name[1:]
    if len(name) < 3 or len(name) > 90 or re.search(r'[^\x00-\u024F\u2019\u20AC]', name) or sum(ch.isdigit() for ch in name) > len(name) / 2: return None, ''
    brands = p.get('brands') or []
    brand = (brands[0] if isinstance(brands, list) and brands else (brands if isinstance(brands, str) else '').split(',')[0]).split(':')[-1].strip()
    brand = html.unescape(brand).strip(' "\'')
    if brand and brand.islower(): brand = brand.replace('-', ' ').title()
    if not portuguese and not brand: return None, ''  # a foreign name with nothing to recognise it by
    return (name if not brand or key(brand) in key(name) else f'{name} ({brand})'), brand

# Products already in the app stay, even if another one now has their name: favourites and recent foods point at them.
old = [e for e in json.load(open(os.path.join(ROOT, 'app/src/main/assets/foods_pt.json'), encoding='utf-8')) if e['id'][0] == 'o']

shop = []
def add_shop(fid, pt, en, g, s, z):
    shop.append(dict(id=fid, **({} if en == pt else {'en': en}), pt=pt, g=g, **({'s': s} if s else {}), **({'z': z} if z else {})))

def read(folder, pat):
    for f in sorted(glob.glob(os.path.join(folder, pat))):
        d = json.load(open(f, encoding='utf-8')); yield from d.get('hits', d.get('products', []))

kept = bad = 0
seen = set(key(e['pt']) for e in out)
later = []
# Most scanned first: of two entries with the same name the known one stays.
for p in sorted(read(off_dir, 'pg*.json'), key=lambda p: -(p.get('unique_scans_n') or 0)):
    label, brand = label_of(p)
    if not label: continue
    cats = p.get('categories') or []
    n = p.get('nutriments') or {}
    def v(k):
        x = n.get(k + '_100g')
        return float(x) if isinstance(x, (int, float)) else None
    kc = v('energy-kcal') or ((v('energy') or 0) / 4.184 or None)
    pr, ca, fa, fi = v('proteins'), v('carbohydrates'), v('fat'), v('fiber') or 0.0
    st, z = stores(p.get('stores'), brand), pack(p.get('quantity'))
    if None in (kc, pr, ca, fa) or min(pr, ca, fa, fi) < 0 or max(pr, ca, fa) > 100 or pr + ca + fa > 105 or kc > 900 \
            or abs(kc - (4 * pr + 4 * ca + 9 * fa + 2 * fi)) > max(15, 0.2 * kc):  # missing, impossible, or numbers that don't add up
        bad += 1; later.append((str(p['code']), label, group(label, cats), st, z)); continue
    k2 = key(label)
    if k2 in seen: continue
    seen.add(k2)
    sq = p.get('serving_quantity')
    sq = float(sq) if isinstance(sq, (int, float, str)) and re.fullmatch(r'\d+(\.\d+)?', str(sq)) and 5 <= float(sq) <= 1000 else None
    add('o' + str(p['code']), label, label, group(label, cats), dict(k=kc, p=pr, c=ca, f=fa, fi=fi), 'u' if sq else None, sq, {**({'s': st} if st else {}), **({'z': z} if z else {})})
    kept += 1

have = {e['id'] for e in out}
out += [e for e in old if e['id'] not in have]

# ---- shop.json: everyday items (tools/shop_items.py), food products without usable nutrition, and non-food products ----
basics = set(key(e['pt']) for e in out if e['id'][0] != 'o') | set(key(x['pt']) for x in usda.values())
for a, pt, en in everyday():
    if key(pt) in basics: continue
    add_shop('x' + re.sub(r'[^a-z0-9]+', '-', key(pt)).strip('-'), pt, en, a, '', None); seen.add(key(pt))
generic = len(shop)
for code, label, g, st, z in later:
    # A shop-only product has to be recognisable: a known store, or a brand and an aisle; Brazilian barcodes (789) only with a store.
    if key(label) in seen or not st and (g == 'mine' or not label.endswith(')') or code.startswith('789')): continue
    seen.add(key(label)); add_shop('x' + code, label, label, g, st, z)
NON = [('pet', 'pet-food|dog|cat-|cats|animal'), ('baby', 'baby|babies|diaper'), ('paper', 'toilet-paper|tissues|paper|foil'), ('clean', 'clean|laundry|detergent|dishwash|household|softener|bleach|air-freshener'),
       ('hygiene', 'hygiene|shampoo|hair|soap|shower|tooth|deodor|cream|sun|body|face|cosmetic|make-?up|perfume|shav|beauty|oral|skin'), ('pharm', 'supplement|medic|health')]
NONW = [('clean', 'detergente|lixivia|limpa|amaciador (da |de )?roupa|loica|desengord|ambientador|lava tudo'), ('paper', 'papel|guardanapo|lencos'), ('pet', r'\bcao\b|\bcaes\b|\bgato|racao'),
        ('baby', 'bebe|fralda|toalhitas'), ('hygiene', 'champo|shampoo|gel|creme|sabonete|pasta de dentes|dentifric|elixir|desodorizante|protetor|protector|serum|balsamo|locao|mascara|amaciador'), ('home', 'pilha|lampada|vela')]
codes = {e['id'] for e in shop}  # some products are in two of the databases
for src, default in (('openbeautyfacts_*.json', 'hygiene'), ('openproductsfacts_*.json', None), ('openpetfoodfacts_*.json', 'pet')):
    for p in read(non_dir, src):
        label, brand = label_of(p)
        if not label or key(label) in seen or 'x' + str(p['code']) in codes: continue
        cats = p.get('categories_tags') or []
        g = next((g for g, w in NONW if re.search(w, key(label))), None) or default or next((g for g, w in NON if any(re.search(w, c) for c in cats)), None)
        if default == 'pet': g = 'hygiene' if 'deliplus' in key(brand) else 'pet'
        if not brand or str(p['code']).startswith('789'): continue
        if g is None: continue  # phones, books, webcams: not from a supermarket
        seen.add(key(label)); codes.add('x' + str(p['code'])); add_shop('x' + str(p['code']), label, label, g, stores(p.get('stores_tags'), brand), pack(p.get('quantity')))

for name, l in (('foods_pt', out), ('shop', shop)):
    ids = [e['id'] for e in l]; assert len(set(ids)) == len(ids), [i for i in ids if ids.count(i) > 1][:5]
    json.dump(l, open(os.path.join(ROOT, f'app/src/main/assets/{name}.json'), 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
assert {e['g'] for e in out + shop} <= {*AISLES, 'mine'}, {e['g'] for e in out + shop} - set(AISLES)
print(f'dishes {len(DIRECT) + len(RECIPES)}, products {kept} (another {bad} with missing or impossible numbers), total {len(out)}')
print(f'shop only: {generic} everyday items, {len(shop) - generic} products')
for a, *_ in STORES: print(a, sum(a in e.get('s', '') for e in out + shop), end='  ')
