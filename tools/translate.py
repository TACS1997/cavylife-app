"""Packaged products' names in English and Portuguese, and the exercise steps in Portuguese, by machine on this computer.

usage: python3 tools/translate.py names|steps [--again]      (from the repo root; --again asks once more for answers that fail the checks; run "names" again after tools/build_foods.py)
Needs a llama.cpp server with EuroLLM-9B-Instruct (Apache 2.0) on port 8199:
  llama-server -m EuroLLM-9B-Instruct-2512.Q6_K.gguf -ngl 99 -np 10 -c 12288 -kvu --port 8199
Only what is new is translated: names already done are read from the last commit, the rest waits in .translate-cache.json (gitignored).
Every answer is checked: a food that turns into another one (peanut -> almond matters with an allergy), a "without" that is lost, a number
that changes or a missing barbell is asked again, and after that the original text stays.
steps also reads app/build/steps_missing.json, the exercises written in the Kotlin code (made by TranslationTest when some have no translation).
"""
import json, os, re, subprocess, sys, threading, time, unicodedata, urllib.request
from concurrent.futures import ThreadPoolExecutor

A = 'app/src/main/assets/'
CACHE = '.translate-cache.json'
norm = lambda s: ''.join(c for c in unicodedata.normalize('NFD', s) if unicodedata.category(c) != 'Mn').lower()

# Words that mean it in any language (start of a word; $ = the whole word; _ = a space) | what English may say | what Portuguese may say.
# The first word of each is given to the model as a hint. Phrases first: their words are not looked at again.
FOODS = []
for line in '''
pomme_de_terre pommes_de_terre|potato|batata
grao_de_bico chickpea garbanzo pois_chiche|chickpea/houmous/hummus|grão-de-bico/grão
petits_pois|pea|ervilha
milho_doce sweetcorn|corn|milho
azeite olive_oil aceite_de_oliva huile_d.olive|olive oil|azeite
chocolate_negro chocolate_preto dark_chocolate chocolat_noir|dark choc|preto/negro/amargo
gelado$ gelados ice_cream helado|ice cream|gelado
queijo_flamengo|edam/flem/flamengo|flamengo
alho_frances|leek|alho francês/alho-francês
feijao_frade|black-eyed|feijão frade/feijão-frade
pao_de_forma|bread/loaf/toast|pão de forma/pão
amendoi peanut cacahuet cacahouet erdnuss|peanut|amendoim/amendoins
amendoa almond$ almonds almendra amande mandel|almond|amêndoa
avela hazelnut avellana noisette haselnuss|hazelnut|avelã
noz$ nozes walnut nuez$ nueces noix$ walnuss|walnut/nut|noz
caju cashew anacard cajou|cashew|caju
pistach pistac pistaz|pistachio|pistácio/pistacho/pistachio
pinhao pinhoes|pine nut|pinhão/pinhões
sesam gergelim ajonjoli|sesame|sésamo
soja$ soy$ soya$|soy|soja
alfarroba carob algarroba caroube|carob|alfarroba
trigo$ wheat froment|wheat|trigo
centeio rye$ centeno seigle|rye|centeio
cevada barley cebada|barley|cevada
aveia oat$ oats avena avoine|oat|aveia
milho$ corn$ maiz|corn/maize|milho/corn
arroz rice$ riz$|rice|arroz
espelta spelt|spelt|espelta
leite$ milk leche lait$ milch|milk/latte/dairy|leite/lácte
queijo cheese queso fromage|cheese|queijo/cheesecake/cheddar
iogurte yogur yoghurt yaourt joghurt|yogurt/yoghurt|iogurte
manteiga butter$ mantequilla beurre|butter|manteiga
margarina margarine|margarine|margarina
ovo$ ovos egg$ eggs huevo oeuf|egg|ovo
frango chicken pollo poulet galinha|chicken/hen|frango/galinha/pollo
peru$ turkey pavo$ dinde|turkey|peru
porco pork cerdo|pork/pig|porco
vaca$ bovin vacuno novilho vitela$ vitelao veal beef ternera boeuf|cow/beef/bovin/veal|vaca/bovin/vitela/novilho
fiambre presunto ham$ jamon jambon schinken|ham|fiambre/presunto
salsicha sausage salchicha saucisse chourico linguica chorizo painho|sausage/chorizo/frankfurter/hot dog|salsicha/salpicão/painho/enchido/linguiça/chouriço
atum tuna$|tuna|atum
salmao salmon saumon|salmon|salmão
sardinha sardine sardina petinga|sardine|sardinha
cavala$ mackerel$ caballa maquereau|mackerel|cavala
bacalhau codfish cod$ bacalao|cod|bacalhau
pescada hake merluza|hake|pescada
camarao camaroes shrimp prawn gamba crevette|shrimp/prawn|camarão/camarões/gamba
lula$ lulas squid calamar|squid/calamari|lula/calamar
polvo_ octopus pulpo|octopus|polvo
mexilh mussel mejillon|mussel|mexilh
ameijoa clam$ clams almeja|clam|amêijoa
ervilha pea$ peas guisante|pea|ervilha
feijao feijoes bean$ beans alubia haricot judia|bean/feijoada|feijão/feijões/feijoada/fava/soja/grão/vagem/vagens
lentilha lentil lenteja|lentil|lentilha
tremoco lupin altramuz|lupin|tremoço
batat potato patata|potato/chips/crisps/fries|batata
tomate tomato|tomato|tomate
cebola onion cebolla oignon|onion|cebola
alho$ garlic ajo$ aglio$|garlic|alho
cenoura carrot zanahoria|carrot|cenoura
espinafre spinach espinaca epinard|spinach|espinafre
cogumelo mushroom champinon setas champignon|mushroom|cogumelo/champignon
azeitona olives aceituna|olive|azeitona
vinagre vinegar vinaigre|vinegar|vinagre
maca$ macas apple manzana pomme$ pommes$|apple|maçã
pera$ peras pear$ pears poire|pear|pera/pêra
laranja orange naranja|orange|laranja
limao limoes lemon limon citron$|lemon|limão/limões/limonada
morango strawberr fresa$ fraise erdbeer|strawberr|morango
framboesa raspberr frambuesa framboise|raspberr|framboesa
mirtilo blueberr myrtille|blueberr/bilberr|mirtilo
cereja cherry cherries cereza cerise|cherr|cereja
pessego peach melocoton|peach|pêssego
alperce damasco apricot albaricoque abricot|apricot|alperce/damasco
ameixa plum$ plums prune ciruela pruneau|plum/prune|ameixa
ananas abacaxi pineapple|pineapple|ananás/abacaxi
manga$ mango mangue$|mango|manga
maracuja passion_fruit|passion|maracujá
panqueca pancake tortit|pancake/cake/tortilla/tortita|panqueca/tortit/torti/bolach/galet
galao$|milky coffee/latte/coffee|galão
carapau|horse mackerel|carapau
banan platano|banana|banana
coco$ coconut|coconut|coco
figo$ figos fig$ figs higo figue$|fig|figo
tamara dates$ datil datte|date|tâmara
abacate avocado aguacate avocat$|avocado/guacamole|abacate
mel$ honey miel$|honey|mel
acucar sugar azucar sucre$|sugar/sweeten|açúcar/açucar
canela cinnamon cannelle|cinnamon|canela
baunilha vanilla vainilla vanille|vanilla|baunilha
caramel|caramel/toffee|caramel
bolacha biscoit biscuit galleta cookie|biscuit/cookie/cracker/wafer|bolacha/biscoito/cookie
pao$ paes bread$ pan_ pain$ brot$|bread/bun/roll/loaf/toast/dough|pão/pães
sumo$ juice zumo jus$|juice|sumo/néctar
vinho$ wine$ vino$ vin$|wine|vinho
cerveja beer$ cerveza|beer/lager|cerveja
cafe$ coffee kaffee|coffee/café/cafe|café/cafe
cha$ tea$ te_|tea/infusion|chá/infusão/tea
farinha flour harina farine|flour/meal|farinha
gluten|gluten|glúten/gluten
lactose lactosa|lactose|lactose
sem$ s/ isent zero$ sin$ without$ sans$ ohne$ senza$ -free sugar_free gluten_free fat_free|without/free/no /zero/non/un/less/0%|sem /s/ /isent/livre/zero/0%/não
'''.strip().splitlines():
    w, en, pt = line.split('|'); w = w.split()
    pat = '|'.join((r'\b' if x[0] != '-' else '') + re.escape(x).replace('_', r'[ -]').replace(r'\$', r'\b').replace(r'\.', '.') for x in w)
    FOODS.append((re.compile(pat), en.split('/'), pt.split('/')))

# A new one of these in the answer is no mistake (corn galettes -> "bread"...); a new nut, fish, meat, fruit or vegetable is.
GENERIC = {i for i, (_, en, _) in enumerate(FOODS) if i < 11 or en[0] in ('corn', 'milk', 'cheese', 'yogurt', 'butter', 'egg', 'biscuit', 'bread', 'juice', 'without', 'pea', 'bean', 'pancake', 'milky coffee', 'flour', 'rice', 'wheat', 'coffee', 'tea', 'ham', 'sausage', 'potato', 'caramel', 'sugar', 'leek')}
def concepts(s):
    s, found = norm(s), set()
    for i, (r, _, _) in enumerate(FOODS):
        s, n = r.subn(' ' if i < 11 else lambda m: m[0], s)
        if n: found.add(i)
    return found
def digits(s): return sorted(re.findall(r'\d+', s))

def ask(msgs, n):
    d = json.dumps(dict(messages=msgs, temperature=0, max_tokens=n, cache_prompt=True)).encode()
    for t in range(4):
        try: return json.load(urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:8199/v1/chat/completions', d, {'Content-Type': 'application/json'}), timeout=300))['choices'][0]['message']['content'].strip()
        except OSError:
            if t == 3: raise
            time.sleep(2)

def chat(system, few): return [dict(role='system', content=system)] + [dict(role=r, content=c) for a, b in few for r, c in (('user', a), ('assistant', b))]

NAMES = chat('''És tradutor de nomes de produtos de supermercado. Recebes o nome escrito na embalagem, em qualquer língua. Responde só com JSON:
{"l": língua do nome (pt, en, es, fr, it, de ou - se for só marca), "en": nome em inglês, "pt": nome em português de Portugal}
Traduz as palavras de alimentos, sabores e descrições. Mantém marcas e nomes próprios (Nutella, Tuc, Actimel, Planta, Becel). Se o nome já está numa das línguas, copia-o igual para essa língua. Respeita o glossário quando vier um. Português de Portugal: sumo, gelado, fiambre, bolachas, natas, sésamo, frigorífico.''',
 [('Extra fine dark chocolate', '{"l":"en","en":"Extra fine dark chocolate","pt":"Chocolate preto extra fino"}'),
  ('Amendoins Chocolate Negro\nGlossário: amendoim = peanut', '{"l":"pt","en":"Dark chocolate peanuts","pt":"Amendoins Chocolate Negro"}'),
  ('Yogur estilo griego natural', '{"l":"es","en":"Plain Greek-style yogurt","pt":"Iogurte natural estilo grego"}'),
  ('Pão de Forma Sem Côdea\nGlossário: pão de forma = bread', '{"l":"pt","en":"Crustless sliced bread","pt":"Pão de Forma Sem Côdea"}'),
  ('Tuc Original', '{"l":"-","en":"Tuc Original","pt":"Tuc Original"}')])

def bad(src, x, k):
    """What is wrong with [x], the name in English (k 1) or Portuguese (k 2); None when nothing is."""
    if x == src: return None
    c = concepts(src)
    if not x or len(x) > 3 * len(src) + 25: return 'nome estranho'
    if digits(x) != digits(src): return 'os números têm de ficar iguais'
    lost = [i for i in c if not any(norm(w) in norm(x) + ' ' for w in FOODS[i][k])]
    if lost: return f'falta "{FOODS[lost[0]][k][0].strip()}"'
    new = concepts(x) - c - GENERIC
    return f'"{FOODS[min(new)][k][0].strip()}" não está no nome' if new else None

def name(src):
    c = concepts(src); hint = ', '.join(f'{FOODS[i][2][0].strip()} = {(FOODS[i][1][0] + ' / ' + FOODS[i][1][1]) if FOODS[i][1][0] == 'cow' else FOODS[i][1][0]}' for i in sorted(c))
    msgs = NAMES + [dict(role='user', content=src + (f'\nGlossário: {hint}' if hint else ''))]
    en = pt = why = None
    for t in range(3):
        a = ask(msgs, 220)
        try: o = json.loads(a[a.index('{'):a.rindex('}') + 1]); l, e, p = str(o['l']), ' '.join(o['en'].split()), ' '.join(o['pt'].split())
        except (ValueError, KeyError, AttributeError): why = 'responde só com o JSON'; e = p = ''; l = ''
        else:
            if l == '-': return ['', src, src]
            if l == 'pt' or norm(p) == norm(src): p = src
            if l == 'en' or norm(e) == norm(src): e = src
            be, bp = bad(src, e, 1), bad(src, p, 2)
            if not be: en = en or e
            if not bp: pt = pt or p
            if en and pt: return [l, en, pt]
            why = (f'em inglês: {be}. ' if be else '') + (f'em português: {bp}.' if bp else '')
        msgs = msgs + [dict(role='assistant', content=a), dict(role='user', content='Corrige: ' + why)]
    return ['!', en or src, pt or src]

STEPS = chat('''Traduz para português de Portugal (europeu) instruções de exercícios de ginásio. Trata o leitor por "tu" (dobra, mantém, puxa) e usa "os teus". Termos: barbell = barra; dumbbell = haltere; bench = banco; grip = pega; overhand/pronated grip = pega pronada; underhand/supinated grip = pega supinada; shins = canelas; hips = ancas; waist = cintura; knees = joelhos; torso = tronco; upper body = parte de cima do corpo; cable = cabo; pulley = roldana; rack = suporte; squat = agachamento; lunge = afundo; push-up = flexão; crunch = abdominal; dip (Olympic lifts) = pequena flexão dos joelhos; hang (a bar, your arms) = ficar pendurado; kettlebell = kettlebell; band = elástico; exercise ball = bola de exercício; reps = repetições; yards = metros. Nunca uses "você", "seus" nem o gerúndio brasileiro ("estar fazendo"). Responde só com a tradução.''',
 [('Bend your knees slightly while keeping your back straight. This will be your starting position.', 'Dobra ligeiramente os joelhos, mantendo as costas direitas. Esta será a tua posição inicial.'),
  ('Lower the barbell slowly as you inhale. Tip: Keep your elbows close to your torso.', 'Desce a barra lentamente enquanto inspiras. Dica: mantém os cotovelos junto ao tronco.')])
WANT = [('dumbbell', 'halter'), ('barbell', 'barra'), ('kettlebell', 'kettlebell'), ('bench', 'banco|supino|bench'), ('elbow', 'cotovelo'), ('knees?', 'joelho|quatro|gatas'), ('kneel', 'joelh'), ('ankle', 'tornozel'), ('wrist', 'pulso'), ('shoulder', 'ombr|escapul|omoplat'), ('heel', 'calcanhar'), ('left (arm|leg|hand|foot|knee|side|elbow|shoulder)', 'esquerd'), ('right (arm|leg|hand|foot|knee|side|elbow|shoulder)', 'direit'), ('inhale', 'inspir|inal'), ('exhale', 'expir|exal'), ('breathe out', 'expir')]
WRONG = [(r'\bvoce\b|\bvoces\b', 'trata por tu'), (r'\b(esta|estao|estar|estiver)\s+\w+ndo\b', 'usa "a fazer", não o gerúndio'), (r'(?<!parceiro )(?<!os )\b(coloque|mantenha|segure|puxe|levante|dobre|abaixe|repita|volte|certifique)\b', 'trata por tu (coloca, mantém)'), (r'\bhalterofil', 'haltere'), (r'polegadas?\b(?! d)|\bjardas?\b|\bpes (de distancia|para tras|atras|de altura|da|de comprimento)', 'converte para centímetros ou metros')]
IMPERIAL = re.compile(r'\b(inch|inches|foot|feet|yards?|pounds?|lbs?)\b|"')
def step_wrong(src, a):
    n, s = norm(a), norm(src)
    why = [f'falta traduzir "{e}"' for e, p in WANT if re.search(rf'\b{e}s?\b', s) and not re.search(p, n)] + [m for r, m in WRONG if re.search(r, n)]
    if digits(a) != digits(src) and not IMPERIAL.search(s): why.append('os números têm de ficar iguais')
    if 'posicao inicial' in n and not re.search(r'start|initial|beginning|original', s): why.append('não acrescentes frases que não estão no original')  # it repeats the example
    if n.startswith('dobra ligeiramente os joelhos, mantendo') and not re.search(r'knee', s): why.append('não repitas o exemplo')
    if len(a) > 2.2 * len(src) + 30 or len(a) < 0.5 * len(src): why.append('traduz tudo e só isso')
    return why

def step(src):
    if not src: return ['', '']  # some exercises have an empty step
    msgs = STEPS + [dict(role='user', content=src)]
    best = None
    for t in range(3):
        a = ' '.join(ask(msgs, 900).split())
        if re.search(r'kneel', norm(src)) and 'squat' not in norm(src): a = re.sub(r'\b([Aa])gach', lambda m: ('Aj' if m[1] == 'A' else 'aj') + 'oelh', a)
        why = step_wrong(src, a)
        if best is None or len(why) < best[0]: best = (len(why), a, why)
        if not why: break
        msgs = msgs + [dict(role='assistant', content=a), dict(role='user', content='Corrige: ' + '; '.join(why))]
    return ['!' + '; '.join(best[2]) if best[0] else '', best[1]]

# Brazilian words the model still writes -> what is said in Portugal, with the articles before them.
FEM = {'o': 'a', 'os': 'as', 'do': 'da', 'dos': 'das', 'no': 'na', 'nos': 'nas', 'ao': 'à', 'aos': 'às', 'pelo': 'pela', 'pelos': 'pelas', 'teu': 'tua', 'teus': 'tuas', 'seu': 'tua', 'seus': 'tuas', 'um': 'uma'}
MASC = {b: a for a, b in FEM.items() if a not in ('seu', 'seus')}
def swap(t, word, new, arts):
    def f(m):
        pre = re.sub(r'\w+', lambda a: (lambda n: n.capitalize() if a[0][0].isupper() else n)(arts.get(a[0].lower(), a[0])), m[1] or '')
        return pre + (new.capitalize() if m[2][0].isupper() else new)
    return re.sub(rf'((?:\b(?:{"|".join(arts)})\s+){{0,2}})\b({word})\b', f, t, flags=re.I)
def tidy(t):
    for w, n, a in (('quadris', 'ancas', FEM), ('quadril', 'anca', FEM), ('panturrilhas', 'gémeos', MASC), ('panturrilha', 'gémeo', MASC)): t = swap(t, w, n, a)
    for a, b in (('rotacion', 'rod'), ('Rotacion', 'Rod'), ('Tenha', 'Tem'), ('tenha cuidado', 'tem cuidado'), ('Comece', 'Começa'), ('Faça', 'Faz'), ('Certifique-se', 'Certifica-te'), ('certifique-se', 'certifica-te'),
                 ('Mantenha', 'Mantém'), ('abdômen', 'abdómen'), ('bench', 'banco'), (r'pegada\b', 'pega'), (r'pegadas\b', 'pegas')): t = re.sub(rf'\b{a}', b, t)
    for a, b in (('alguns pés (de distância|atrás)', r'meio metro \1'), ('(um par de|dois) pés (de distância|para trás)', r'60 cm \2'), ('dois a três pés de', '60 a 90 cm de'), ('seis a oito polegadas', '15 a 20 cm'),
                 ('três polegadas e meia', '9 cm'), ('41 polegadas', '104 cm'), ('Contraia', 'Contrai')): t = re.sub(rf'\b{a}\b', b, t)
    return re.sub(r'\b([Ll])impa (?=(?:a|o|as|os|uma|duas|um) (?:barra|kettlebell|halter|peso))', lambda m: 'Faz o clean com ' if m[1] == 'L' else 'faz o clean com ', t)

# Read by hand (nuts matter): packet name -> English, Portuguese.
FIXED = {'Muesli crunchy 4 noix': ('Crunchy muesli with 4 nuts', 'Muesli crocante com 4 frutos secos'), 'Poker Nocciola': ('Poker Hazelnut', 'Poker Avelã'),
         'Barras Amendoins, Avelãs, Cajus & Arandos': ('Peanut, hazelnut, cashew & cranberry bars', None), 'Snack Crocante Amendoins, Amêndoas e Cajús': ('Crunchy peanut, almond and cashew snack', None),
         'Nuts & Raw Fruits Bar Cacao, Nocciole e Avena': ('Nuts & Raw Fruits Bar Cocoa, Hazelnut and Oat', 'Barra Nuts & Raw Fruits Cacau, Avelã e Aveia'), 'Wafers alla nocciola': ('Hazelnut wafers', 'Wafers de avelã')}
def tidy_name(pt):
    for a, b in ((r'digest(?:ível|ivos?|ivas?)', 'Digestive'), (r'sucos?', 'sumo'), (r'sorvetes?', 'gelado'), (r'gergelim', 'sésamo'), (r'azeite de oliva', 'azeite'), (r'abacaxi', 'ananás'), (r'esmalte de unhas', 'verniz de unhas'), (r'laca de unhas', 'verniz de unhas'),
                 (r'orgânic(?=[oa]s?\b)', 'biológic'), (r'chocolate escuro', 'chocolate preto'), (r'extra escuro', 'extra preto'), (r'café da manhã', 'pequeno-almoço'), (r'xampu', 'champô'), (r'espaguetes?', 'esparguete'), (r'peônia', 'peónia'), (r'morango e creme', 'morango e natas')):
        pt = re.sub(rf'\b{a}' + ('' if '(?=' in a else r'\b'), lambda m: b.capitalize() if m[0][0].isupper() else b, pt, flags=re.I)
    return pt

def run(kind, f, todo):
    cache = json.load(open(CACHE, encoding='utf-8')) if os.path.exists(CACHE) else {}
    mine = cache.setdefault(kind, {})
    ok = (lambda x, v: v[0] != '!' and not bad(x, v[1], 1) and not bad(x, v[2], 2)) if kind == 'names' else lambda x, v: not v[0] and not (x and step_wrong(x, v[1])) and (x or not v[1])
    if '--again' in sys.argv: # answers that fail the checks as they are now
        for x in [x for x, v in mine.items() if not ok(x, v)]: del mine[x]
    todo = [x for x in dict.fromkeys(todo) if x not in mine]
    lock, t0 = threading.Lock(), time.time()
    def save(): json.dump(cache, open(CACHE + '.tmp', 'w', encoding='utf-8'), ensure_ascii=False); os.replace(CACHE + '.tmp', CACHE)
    def one(x):
        r = f(x)
        with lock:
            mine[x] = r
            if len(mine) % 200 == 0: save(); print(len(mine), 'done,', round(time.time() - t0), 's', flush=True)
    with ThreadPoolExecutor(10) as e: list(e.map(one, todo))
    save(); return mine

def split(label):
    m = re.fullmatch(r'(.+?)(\s*\([^()]*\))', label)
    return (m[1], m[2]) if m else (label, '')

if __name__ == '__main__':
    limit = int(sys.argv[2]) if sys.argv[2:3] and sys.argv[2].isdigit() else None  # a first look at a few
    if sys.argv[1] == 'names':
        files = {n: json.load(open(A + n, encoding='utf-8')) for n in ('foods_pt.json', 'shop.json')}
        packed = [f for l in files.values() for f in l if f['id'][0] in 'ox' and f['id'][1:].isdigit()]
        done = {}  # from the last commit: label on the packet -> names
        for n in files:
            for f in json.loads(subprocess.run(['git', 'show', 'HEAD:' + A + n], capture_output=True).stdout):
                if 'n' in f: done[f['id']] = f
        # a label not yet translated: its own is in "pt" and it has no "n"
        new = [f for f in packed if 'n' not in f and not (f['id'] in done and done[f['id']]['n'] == split(f['pt'])[0])]
        if limit: new = new[::max(1, len(new) // limit)]
        r = run('names', name, [split(f['pt'])[0] for f in new])
        if limit: [print(k, '=>', v) for k, v in list(r.items())[-limit:]]; sys.exit()
        for f in packed:
            if 'n' in f: continue
            src, brand = split(f['pt'])
            if f['id'] in done and done[f['id']]['n'] == src: en, pt = done[f['id']].get('en'), done[f['id']]['pt']
            else:
                _, en, pt = r[src]; f_en, f_pt = FIXED.get(src, (None, None)); en, pt = f_en or en, f_pt or pt
                if pt != src: pt = tidy_name(pt)
                en += brand; pt += brand
            if en == pt == f['pt']: continue
            f.update(en=en, pt=pt, n=src)
        for n, l in files.items(): json.dump(l, open(A + n, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
        print('kept as on the packet after 3 tries:', sum(r[split(f['pt'])[0]][0] == '!' for f in new if split(f['pt'])[0] in r))
    else:
        out = json.load(open(A + 'exercise_steps_pt.json', encoding='utf-8')) if os.path.exists(A + 'exercise_steps_pt.json') else {}
        ex = json.load(open('app/build/steps_missing.json', encoding='utf-8'))
        lines = [x.strip() for l in ex.values() for x in l]
        if limit: lines = lines[::max(1, len(lines) // limit)]
        r = run('steps', step, lines)
        if limit: [print(k, '\n  =>', v) for k, v in list(r.items())[-limit:]]; sys.exit()
        for k, l in ex.items(): out[k] = [tidy(r[x.strip()][1]) for x in l]
        json.dump(out, open(A + 'exercise_steps_pt.json', 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
        bad = {k: v for k, v in r.items() if v[0]}; print(len(out), 'exercises;', len(bad), 'steps to read by hand')
