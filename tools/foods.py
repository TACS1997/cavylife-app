"""Builds app/src/main/assets/foods.json from USDA FoodData Central SR Legacy (public domain, CC0).
Usage: python tools/foods.py <path to extracted FoodData_Central_sr_legacy_food_csv_2018-04>
Each line below: group | EN name | PT name | exact USDA description | portion (kind:grams, kinds u unit, s slice, t tbsp, g glass/cup) """
import csv, json, sys, os

FOODS = """
fruit|Apple|Maçã|Apples, raw, gala, with skin (Includes foods for USDA's Food Distribution Program)|u:180
fruit|Banana|Banana|Bananas, raw|u:120
fruit|Orange|Laranja|Oranges, raw, all commercial varieties|u:140
fruit|Pear|Pera|Pears, raw|u:180
fruit|Grapes|Uvas|Grapes, red or green (European type, such as Thompson seedless), raw|
fruit|Strawberries|Morangos|Strawberries, raw|
fruit|Blueberries|Mirtilos|Blueberries, raw|
fruit|Raspberries|Framboesas|Raspberries, raw|
fruit|Watermelon|Melancia|Watermelon, raw|s:280
fruit|Melon|Melão|Melons, cantaloupe, raw|s:160
fruit|Pineapple|Ananás|Pineapple, raw, all varieties|s:110
fruit|Mango|Manga|Mangos, raw|u:200
fruit|Kiwi|Kiwi|Kiwifruit, green, raw|u:75
fruit|Peach|Pêssego|Peaches, yellow, raw|u:150
fruit|Plum|Ameixa|Plums, raw|u:65
fruit|Cherries|Cerejas|Cherries, sweet, raw|
fruit|Avocado|Abacate|Avocados, raw, all commercial varieties|u:150
fruit|Lemon|Limão|Lemons, raw, without peel|u:60
fruit|Figs|Figos|Figs, raw|u:50
fruit|Dates|Tâmaras|Dates, medjool|u:24
fruit|Raisins|Passas|Raisins, dark, seedless (Includes foods for USDA's Food Distribution Program)|t:10
fruit|Tangerine|Tangerina|Tangerines, (mandarin oranges), raw|u:90
veg|Broccoli|Brócolos|Broccoli, cooked, boiled, drained, without salt|
veg|Carrot|Cenoura|Carrots, raw|u:60
veg|Tomato|Tomate|Tomatoes, red, ripe, raw, year round average|u:120
veg|Lettuce|Alface|Lettuce, cos or romaine, raw|
veg|Spinach|Espinafres|Spinach, raw|
veg|Cucumber|Pepino|Cucumber, with peel, raw|u:300
veg|Onion|Cebola|Onions, raw|u:110
veg|Red pepper|Pimento vermelho|Peppers, sweet, red, raw|u:120
veg|Green pepper|Pimento verde|Peppers, sweet, green, raw|u:120
veg|Boiled potatoes|Batata cozida|Potatoes, boiled, cooked without skin, flesh, without salt|u:150
veg|Baked potato|Batata assada|Potatoes, baked, flesh and skin, without salt|u:170
veg|Sweet potato|Batata-doce|Sweet potato, cooked, baked in skin, flesh, without salt|u:150
veg|Cauliflower|Couve-flor|Cauliflower, cooked, boiled, drained, without salt|
veg|Cabbage|Couve|Cabbage, cooked, boiled, drained, without salt|
veg|Kale|Couve-galega|Kale, cooked, boiled, drained, without salt|
veg|Zucchini|Curgete|Squash, summer, zucchini, includes skin, raw|u:200
veg|Mushrooms|Cogumelos|Mushrooms, white, raw|
veg|Green beans|Feijão-verde|Beans, snap, green, cooked, boiled, drained, without salt|
veg|Peas|Ervilhas|Peas, green, frozen, cooked, boiled, drained, without salt|
veg|Sweet corn|Milho doce|Corn, sweet, yellow, canned, whole kernel, drained solids|t:15
veg|Garlic|Alho|Garlic, raw|u:3
veg|Pumpkin|Abóbora|Pumpkin, cooked, boiled, drained, without salt|
veg|Eggplant|Beringela|Eggplant, cooked, boiled, drained, without salt|
veg|Asparagus|Espargos|Asparagus, cooked, boiled, drained|
veg|Brussels sprouts|Couves-de-bruxelas|Brussels sprouts, cooked, boiled, drained, without salt|
veg|Beetroot|Beterraba|Beets, cooked, boiled, drained|u:50
veg|Celery|Aipo|Celery, raw|
veg|Turnip greens|Grelos|Turnip greens, cooked, boiled, drained, without salt|
legume|Chickpeas|Grão-de-bico|Chickpeas (garbanzo beans, bengal gram), mature seeds, cooked, boiled, without salt|
legume|Lentils|Lentilhas|Lentils, mature seeds, cooked, boiled, without salt|
legume|Red beans|Feijão encarnado|Beans, kidney, red, mature seeds, cooked, boiled, without salt|
legume|Black beans|Feijão preto|Beans, black, mature seeds, cooked, boiled, without salt|
legume|White beans|Feijão branco|Beans, white, mature seeds, cooked, boiled, without salt|
legume|Tofu|Tofu|Tofu, raw, firm, prepared with calcium sulfate|
legume|Soy drink|Bebida de soja|Soymilk, original and vanilla, unfortified|g:250
legume|Hummus|Húmus|Hummus, commercial|t:15
legume|Peanuts|Amendoins|Peanuts, all types, dry-roasted, without salt|
legume|Peanut butter|Manteiga de amendoim|Peanut butter, smooth style, without salt|t:16
legume|Edamame|Edamame|Edamame, frozen, prepared|
grain|White rice|Arroz branco|Rice, white, long-grain, regular, enriched, cooked|
grain|Brown rice|Arroz integral|Rice, brown, long-grain, cooked (Includes foods for USDA's Food Distribution Program)|
grain|Pasta|Massa|Pasta, cooked, enriched, without added salt|
grain|Wholewheat pasta|Massa integral|Pasta, whole-wheat, cooked (Includes foods for USDA's Food Distribution Program)|
grain|White bread|Pão branco|Bread, white, commercially prepared (includes soft bread crumbs)|s:30
grain|Wholemeal bread|Pão integral|Bread, whole-wheat, commercially prepared|s:30
grain|Bread roll|Pão (carcaça)|Rolls, dinner, plain, commercially prepared (includes brown-and-serve)|u:45
grain|Corn bread|Broa de milho|Bread, cornbread, prepared from recipe, made with low fat (2%) milk|s:60
grain|Oats|Aveia|Cereals, oats, regular and quick, not fortified, dry|t:8
grain|Quinoa|Quinoa|Quinoa, cooked|
grain|Couscous|Cuscuz|Couscous, cooked|
grain|Flour tortilla|Tortilha de trigo|Tortillas, ready-to-bake or -fry, flour, refrigerated|u:45
grain|Corn flakes|Flocos de milho|Cereals ready-to-eat, RALSTON Corn Flakes|g:30
grain|Granola|Granola|Cereals ready-to-eat, granola, homemade|t:12
grain|Bagel|Bagel|Bagels, plain, enriched, with calcium propionate (includes onion, poppy, sesame)|u:100
grain|Popcorn|Pipocas|Snacks, popcorn, air-popped|
grain|Rice cakes|Bolachas de arroz|Snacks, rice cakes, brown rice, multigrain|u:9
grain|Crackers|Bolachas de água e sal|Crackers, saltines (includes oyster, soda, soup)|u:3
grain|Croissant|Croissant|Croissants, butter|u:57
dairy|Whole milk|Leite gordo|Milk, whole, 3.25% milkfat, with added vitamin D|g:250
dairy|Semi-skimmed milk|Leite meio-gordo|Milk, reduced fat, fluid, 2% milkfat, with added vitamin A and vitamin D|g:250
dairy|Skimmed milk|Leite magro|Milk, nonfat, fluid, with added vitamin A and vitamin D (fat free or skim)|g:250
dairy|Plain yogurt|Iogurte natural|Yogurt, plain, whole milk|u:125
dairy|Greek yogurt 0%|Iogurte grego 0%|Yogurt, Greek, plain, nonfat (Includes foods for USDA's Food Distribution Program)|u:150
dairy|Greek yogurt|Iogurte grego|Yogurt, Greek, plain, whole milk|u:150
dairy|Cheddar|Queijo cheddar|Cheese, cheddar (Includes foods for USDA's Food Distribution Program)|s:20
dairy|Mozzarella|Mozarela|Cheese, mozzarella, whole milk|s:20
dairy|Parmesan|Parmesão|Cheese, parmesan, grated|t:5
dairy|Cottage cheese|Queijo cottage|Cheese, cottage, lowfat, 2% milkfat|
dairy|Feta|Queijo feta|Cheese, feta|
dairy|Cream cheese|Queijo creme|Cheese, cream|t:15
dairy|Fresh cheese|Queijo fresco|Cheese, ricotta, part skim milk|
dairy|Sliced cheese|Queijo flamengo|Cheese, gouda|s:20
dairy|Butter|Manteiga|Butter, salted|t:10
dairy|Cream|Natas|Cream, fluid, heavy whipping|t:15
dairy|Vanilla ice cream|Gelado de baunilha|Ice creams, vanilla|
egg|Egg|Ovo|Egg, whole, raw, fresh|u:50
egg|Boiled egg|Ovo cozido|Egg, whole, cooked, hard-boiled|u:50
egg|Fried egg|Ovo estrelado|Egg, whole, cooked, fried|u:46
egg|Scrambled eggs|Ovos mexidos|Egg, whole, cooked, scrambled|
egg|Egg white|Clara de ovo|Egg, white, raw, fresh|u:33
meat|Chicken breast|Peito de frango|Chicken, broilers or fryers, breast, meat only, cooked, roasted|
meat|Chicken thigh|Coxa de frango|Chicken, broilers or fryers, thigh, meat only, cooked, roasted|
meat|Turkey breast|Peito de peru|Turkey, whole, breast, meat only, cooked, roasted|
meat|Minced beef 15%|Carne picada 15%|Beef, ground, 85% lean meat / 15% fat, patty, cooked, broiled|
meat|Lean minced beef|Carne picada magra|Beef, ground, 95% lean meat / 5% fat, patty, cooked, broiled|
meat|Beef steak|Bife de vaca|Beef, top sirloin, steak, separable lean only, trimmed to 1/8" fat, choice, cooked, broiled|
meat|Pork loin|Lombo de porco|Pork, fresh, loin, whole, separable lean only, cooked, roasted|
meat|Pork chop|Costeleta de porco|Pork, fresh, loin, center rib (chops), bone-in, separable lean and fat, cooked, broiled|
meat|Ham|Fiambre|Ham, sliced, regular (approximately 11% fat)|s:15
meat|Bacon|Bacon|Pork, cured, bacon, cooked, baked|s:8
meat|Sausage|Salsicha|Frankfurter, beef, unheated|u:45
meat|Chorizo|Chouriço|Sausage, pork, chorizo, link or ground, raw|s:10
meat|Lamb|Borrego|Lamb, leg, shank half, separable lean only, trimmed to 1/4" fat, choice, cooked, roasted|
meat|Turkey ham|Fiambre de peru|Turkey breast, sliced, prepackaged|s:15
fish|Salmon|Salmão|Fish, salmon, Atlantic, farmed, cooked, dry heat|
fish|Tuna in water|Atum ao natural|Fish, tuna, light, canned in water, drained solids (Includes foods for USDA's Food Distribution Program)|u:56
fish|Tuna in oil|Atum em óleo|Fish, tuna, light, canned in oil, drained solids|u:56
fish|Cod|Bacalhau fresco|Fish, cod, Atlantic, cooked, dry heat|
fish|Salt cod (soaked)|Bacalhau demolhado|Fish, cod, Atlantic, cooked, dry heat|
fish|Sardines in oil|Sardinhas em óleo|Fish, sardine, Atlantic, canned in oil, drained solids with bone|u:24
fish|Mackerel|Cavala|Fish, mackerel, Atlantic, cooked, dry heat|
fish|Hake / white fish|Pescada|Fish, haddock, cooked, dry heat|
fish|Shrimp|Camarão|Crustaceans, shrimp, cooked|
fish|Octopus|Polvo|Mollusks, octopus, common, cooked, moist heat|
fish|Squid|Lulas|Mollusks, squid, mixed species, raw|
nuts|Almonds|Amêndoas|Nuts, almonds|u:1.2
nuts|Walnuts|Nozes|Nuts, walnuts, english|u:4
nuts|Cashews|Cajus|Nuts, cashew nuts, raw|u:1.5
nuts|Pistachios|Pistácios|Nuts, pistachio nuts, raw|
nuts|Chia seeds|Sementes de chia|Seeds, chia seeds, dried|t:12
nuts|Flaxseed|Linhaça|Seeds, flaxseed|t:10
nuts|Sunflower seeds|Sementes de girassol|Seeds, sunflower seed kernels, dried|t:9
fat|Olive oil|Azeite|Oil, olive, salad or cooking|t:13
fat|Sunflower oil|Óleo de girassol|Oil, sunflower, linoleic, (approx. 65%)|t:13
fat|Margarine|Margarina|Margarine-like vegetable-oil spread, stick/tub/bottle, 60% fat, with added vitamin D|t:10
fat|Mayonnaise|Maionese|Salad dressing, mayonnaise, regular|t:14
sweet|Sugar|Açúcar|Sugars, granulated|t:12
sweet|Honey|Mel|Honey|t:21
sweet|Dark chocolate|Chocolate negro|Chocolate, dark, 70-85% cacao solids|s:10
sweet|Milk chocolate|Chocolate de leite|Candies, milk chocolate|s:10
sweet|Chocolate chip cookies|Bolachas com pepitas|Cookies, chocolate chip, commercially prepared, regular, lower fat|u:10
sweet|Plain biscuits|Bolacha Maria|Cookies, butter, commercially prepared, enriched|u:6
sweet|Jam|Doce / compota|Jams and preserves|t:20
sweet|Cake|Bolo|Cake, pound, commercially prepared, butter (includes fresh and frozen)|s:60
sweet|Doughnut|Donut|Doughnuts, yeast-leavened, glazed, enriched (includes honey buns)|u:60
sweet|Custard tart|Pastel de nata|Pie, egg custard, commercially prepared|u:60
drink|Orange juice|Sumo de laranja|Orange juice, raw (Includes foods for USDA's Food Distribution Program)|g:250
drink|Apple juice|Sumo de maçã|Apple juice, canned or bottled, unsweetened, without added ascorbic acid|g:250
drink|Cola|Cola|Beverages, carbonated, cola, regular|g:330
drink|Beer|Cerveja|Alcoholic beverage, beer, regular, all|g:330
drink|Red wine|Vinho tinto|Alcoholic beverage, wine, table, red|g:150
drink|White wine|Vinho branco|Alcoholic beverage, wine, table, white|g:150
drink|Coffee|Café|Beverages, coffee, brewed, prepared with tap water|g:50
drink|Tea|Chá|Beverages, tea, black, brewed, prepared with tap water|g:250
drink|Whey protein|Proteína whey|Beverages, Protein powder whey based|t:30
fast|Pizza|Pizza|Pizza, cheese topping, regular crust, frozen, cooked|s:100
fast|Burger|Hambúrguer|Fast foods, hamburger; single, regular patty; plain|u:100
fast|French fries|Batatas fritas|Fast foods, potato, french fried in vegetable oil|
fast|Crisps|Batatas fritas de pacote|Snacks, potato chips, plain, salted|
fast|Ketchup|Ketchup|Catsup|t:17
fast|Chicken nuggets|Nuggets de frango|Fast foods, chicken tenders|u:16
legume|Lupini beans (tremoços)|Tremoços|Lupins, mature seeds, cooked, boiled, with salt|
grain|Salted popcorn|Pipocas com sal|Snacks, popcorn, oil-popped, white popcorn, salt added|
sweet|Caramel popcorn|Pipocas doces|Snacks, popcorn, caramel-coated, without peanuts|
"""

NUTR = {"1008": "k", "1003": "p", "1005": "c", "1004": "f", "1079": "fi", "2000": "su"}

def main(src):
    food = {r["description"]: r["fdc_id"] for r in csv.DictReader(open(os.path.join(src, "food.csv"), encoding="utf-8"))}
    lines = [l.split("|") for l in FOODS.strip().splitlines()]
    missing = [l[3] for l in lines if l[3] not in food]
    if missing:
        print("MISSING:", *missing, sep="\n  "); sys.exit(1)
    want = {food[l[3]] for l in lines}
    vals = {}
    for r in csv.DictReader(open(os.path.join(src, "food_nutrient.csv"), encoding="utf-8")):
        if r["fdc_id"] in want and r["nutrient_id"] in NUTR:
            vals.setdefault(r["fdc_id"], {})[NUTR[r["nutrient_id"]]] = round(float(r["amount"]), 1)
    out = []
    for i, (group, en, pt, desc, portion) in enumerate(lines):
        v = vals[food[desc]]
        f = {"id": "u" + food[desc] + ("" if en != "Salt cod (soaked)" else "b"), "en": en, "pt": pt, "g": group, **{k: v.get(k, 0.0) for k in ("k", "p", "c", "f", "fi")}}
        if portion: kind, gr = portion.split(":"); f["u"] = kind; f["ug"] = float(gr)
        out.append(f)
    dest = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "foods.json")
    json.dump(out, open(dest, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
    print(len(out), "foods ->", dest)

main(sys.argv[1])
