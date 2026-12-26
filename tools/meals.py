"""Writes app/src/main/assets/meals.json: the built-in meals for the Food plan.
Each meal: id, en, pt, slot (b breakfast, m main = lunch or dinner, s snack), min (minutes), skill (0 easy, 1 some),
cost (0 cheap, 1 normal, 2 pricier), cuisine (pt, med, asian, mex, intl), items [[food id, grams], ...] for one portion,
steps [[en, pt], ...]. Macros come from foods.json (USDA SR Legacy, CC0) at run time. Salt, pepper, herbs, spices,
vinegar and soy sauce are "to taste" and not counted. Plates follow the usual healthy-plate idea: half vegetables or fruit,
a quarter protein, a quarter whole grains or potatoes, some olive oil. Written for CavyLife (own text)."""
import json, pathlib

F = dict(apple='u168204', banana='u173944', orange='u169097', pear='u169118', grapes='u174683', strawb='u167762', blueb='u171711', rasp='u167755',
         melon='u169092', pineapple='u169124', mango='u169910', kiwi='u168153', peach='u169928', avocado='u171705', lemon='u167746', figs='u173021',
         dates='u168191', raisins='u168165', tangerine='u169105',
         broccoli='u169967', carrot='u170393', tomato='u170457', lettuce='u169247', spinach='u168462', cucumber='u168409', onion='u170000',
         redpep='u170108', greenpep='u170427', potato='u170440', bakedpot='u170093', sweetpot='u168483', cauli='u170397', cabbage='u169976',
         kale='u169238', zucchini='u169291', mush='u169251', gbeans='u169141', peas='u170017', corn='u169214', garlic='u169230', pumpkin='u168449',
         eggplant='u169229', asparagus='u168390', bsprouts='u169971', beet='u169146', celery='u169988', turnipgr='u170466',
         chickpeas='u173757', lentils='u172421', redbeans='u175194', blackbeans='u173735', whitebeans='u175203', tofu='u172475',
         soydrink='u172446', hummus='u174289', peanuts='u173806', pb='u172470', edamame='u168411',
         rice='u168878', brownrice='u169704', pasta='u169737', wwpasta='u168910', whitebread='u174924', wmbread='u172688', roll='u172793',
         oats='u173904', quinoa='u168917', couscous='u169700', tortilla='u175037', granola='u171646', bagel='u174899', ricecakes='u169680',
         crackers='u172746', popcorn='u167959',
         wholemilk='u171265', milk='u171267', yogurt='u171284', greek0='u170894', greek='u171304', cheddar='u173414', mozz='u170845',
         parm='u171247', cottage='u172182', feta='u173420', creamch='u173418', freshch='u171248', slicedch='u171241', butter='u173410',
         cream='u170859',
         egg='u171287', boiledegg='u173424', eggwhite='u172183',
         chicken='u171477', thigh='u172388', turkey='u171496', mince='u174032', leanbeef='u171791', steak='u173118', pork='u168233',
         porkchop='u167831', ham='u173864', bacon='u167914', sausage='u173862', chorizo='u173859', lamb='u172487', turkeyham='u172941',
         salmon='u175168', tuna='u173709', freshcod='u171956', saltcod='u171956b', sardines='u175139', mackerel='u175120', hake='u174198',
         shrimp='u175180', octopus='u174249', squid='u174223',
         almonds='u170567', walnuts='u170187', cashews='u170162', pistachios='u170184', chia='u170554', flax='u169414', sunseeds='u170562',
         oil='u171413', mayo='u171009', honey='u169640', jam='u169641', darkchoc='u170273', whey='u173180')

def m(id, en, pt, slot, mins, skill, cost, cuisine, items, steps):
    return dict(id=id, en=en, pt=pt, slot=slot, min=mins, skill=skill, cost=cost, cuisine=cuisine,
                items=[[F[k], g] for k, g in items], steps=[list(s) for s in steps])

S = lambda *pairs: list(pairs)  # steps: (en, pt), ...

MEALS = [
  # ---------------- Breakfasts ----------------
  m('oats_banana', 'Oats with milk and banana', 'Papas de aveia com leite e banana', 'b', 5, 0, 0, 'intl',
    [('oats', 50), ('milk', 250), ('banana', 100)], S(
    ('Put the oats and milk in a small pan (or a bowl for the microwave).', 'Põe a aveia e o leite num tacho pequeno (ou numa taça para o micro-ondas).'),
    ('Cook on low heat for 3–4 minutes, stirring, until thick (microwave: 2 minutes, stir halfway).', 'Coze em lume brando 3–4 minutos, a mexer, até engrossar (micro-ondas: 2 minutos, mexe a meio).'),
    ('Slice the banana on top. A pinch of cinnamon is nice.', 'Corta a banana às rodelas por cima. Uma pitada de canela fica bem.'))),
  m('oats_berries_soy', 'Oats with soy drink and berries', 'Aveia com bebida de soja e frutos vermelhos', 'b', 5, 0, 1, 'intl',
    [('oats', 50), ('soydrink', 250), ('blueb', 80), ('chia', 10)], S(
    ('Cook the oats in the soy drink for 3–4 minutes, stirring.', 'Coze a aveia na bebida de soja 3–4 minutos, a mexer.'),
    ('Stir in the chia seeds and let it rest 1 minute.', 'Junta as sementes de chia e deixa repousar 1 minuto.'),
    ('Top with the blueberries.', 'Cobre com os mirtilos.'))),
  m('overnight_oats', 'Overnight oats with yogurt and apple', 'Aveia de véspera com iogurte e maçã', 'b', 5, 0, 0, 'intl',
    [('oats', 45), ('yogurt', 125), ('milk', 100), ('apple', 120), ('walnuts', 10)], S(
    ('The night before: mix the oats, yogurt and milk in a jar.', 'Na véspera: mistura a aveia, o iogurte e o leite num frasco.'),
    ('Close it and leave it in the fridge overnight.', 'Fecha e deixa no frigorífico durante a noite.'),
    ('In the morning, grate or dice the apple on top and add the walnuts.', 'De manhã, rala ou corta a maçã por cima e junta as nozes.'))),
  m('greek_berries', 'Greek yogurt with berries and walnuts', 'Iogurte grego com frutos vermelhos e nozes', 'b', 3, 0, 1, 'med',
    [('greek0', 200), ('strawb', 100), ('walnuts', 15), ('honey', 7)], S(
    ('Put the yogurt in a bowl.', 'Põe o iogurte numa taça.'),
    ('Cut the strawberries and add them with the walnuts.', 'Corta os morangos e junta-os com as nozes.'),
    ('Finish with a thin drizzle of honey.', 'Termina com um fio de mel.'))),
  m('yogurt_granola', 'Yogurt with granola and kiwi', 'Iogurte com granola e kiwi', 'b', 3, 0, 0, 'intl',
    [('yogurt', 200), ('granola', 40), ('kiwi', 75)], S(
    ('Peel and slice the kiwi.', 'Descasca e corta o kiwi.'),
    ('Layer the yogurt, granola and kiwi in a bowl or glass.', 'Faz camadas de iogurte, granola e kiwi numa taça ou copo.'))),
  m('eggs_toast', 'Scrambled eggs on wholemeal toast', 'Ovos mexidos com torrada integral', 'b', 10, 0, 0, 'intl',
    [('egg', 100), ('wmbread', 60), ('butter', 5), ('tomato', 100)], S(
    ('Toast the bread. Slice the tomato.', 'Torra o pão. Corta o tomate às rodelas.'),
    ('Beat the eggs with a pinch of salt.', 'Bate os ovos com uma pitada de sal.'),
    ('Melt the butter in a pan on low heat, add the eggs and stir slowly until just set (2–3 minutes).', 'Derrete a manteiga numa frigideira em lume brando, junta os ovos e mexe devagar até ficarem cremosos (2–3 minutos).'),
    ('Serve the eggs on the toast with the tomato.', 'Serve os ovos sobre a torrada com o tomate.'))),
  m('cheese_toast', 'Wholemeal toast with fresh cheese and tomato', 'Torrada integral com queijo fresco e tomate', 'b', 5, 0, 0, 'pt',
    [('wmbread', 70), ('freshch', 60), ('tomato', 100)], S(
    ('Toast the bread.', 'Torra o pão.'),
    ('Top with slices of fresh cheese and tomato, oregano and a little salt.', 'Cobre com fatias de queijo fresco e tomate, orégãos e um pouco de sal.'))),
  m('ham_roll', 'Roll with turkey ham and cheese', 'Pão com fiambre de peru e queijo', 'b', 3, 0, 0, 'pt',
    [('roll', 70), ('turkeyham', 40), ('slicedch', 20), ('orange', 130)], S(
    ('Cut the roll open and fill it with the ham and cheese.', 'Abre o pão e recheia com o fiambre e o queijo.'),
    ('Have the orange on the side.', 'Come a laranja a acompanhar.'))),
  m('pb_toast', 'Peanut butter toast with banana', 'Torrada com manteiga de amendoim e banana', 'b', 5, 0, 0, 'intl',
    [('wmbread', 60), ('pb', 20), ('banana', 100)], S(
    ('Toast the bread and spread the peanut butter.', 'Torra o pão e barra com a manteiga de amendoim.'),
    ('Slice the banana on top.', 'Corta a banana às rodelas por cima.'))),
  m('avocado_toast', 'Avocado toast with egg', 'Torrada com abacate e ovo', 'b', 10, 0, 1, 'intl',
    [('wmbread', 60), ('avocado', 70), ('boiledegg', 50), ('lemon', 5)], S(
    ('Boil the egg for 9 minutes, cool it in cold water and peel it.', 'Coze o ovo 9 minutos, arrefece-o em água fria e descasca.'),
    ('Toast the bread. Mash the avocado with lemon juice, salt and pepper.', 'Torra o pão. Esmaga o abacate com sumo de limão, sal e pimenta.'),
    ('Spread the avocado on the toast and top with the sliced egg.', 'Barra o abacate na torrada e põe o ovo às rodelas por cima.'))),
  m('tofu_scramble', 'Tofu scramble with spinach and toast', 'Tofu mexido com espinafres e torrada', 'b', 12, 1, 0, 'intl',
    [('tofu', 150), ('spinach', 60), ('onion', 40), ('oil', 5), ('wmbread', 40)], S(
    ('Chop the onion and soften it in the oil for 3 minutes.', 'Pica a cebola e aloura-a no azeite 3 minutos.'),
    ('Crumble the tofu in with your fingers, add a pinch of turmeric, salt and pepper, and cook 4 minutes.', 'Esfarela o tofu com os dedos, junta uma pitada de curcuma, sal e pimenta e cozinha 4 minutos.'),
    ('Add the spinach and stir until it wilts. Serve with the toast.', 'Junta os espinafres e mexe até murcharem. Serve com a torrada.'))),
  m('omelette_keto', 'Cheese and mushroom omelette', 'Omelete de queijo e cogumelos', 'b', 10, 0, 0, 'intl',
    [('egg', 150), ('mush', 80), ('cheddar', 25), ('butter', 5)], S(
    ('Slice the mushrooms and cook them in half the butter for 3 minutes. Take them out.', 'Corta os cogumelos e salteia-os em metade da manteiga 3 minutos. Retira-os.'),
    ('Beat the eggs with salt. Melt the rest of the butter and pour in the eggs.', 'Bate os ovos com sal. Derrete o resto da manteiga e deita os ovos.'),
    ('When the edges set, add the mushrooms and cheese to one half, fold, and cook 1 more minute.', 'Quando as bordas prenderem, põe os cogumelos e o queijo numa metade, dobra e cozinha mais 1 minuto.'))),
  m('eggs_bacon', 'Eggs and bacon with spinach', 'Ovos com bacon e espinafres', 'b', 10, 0, 1, 'intl',
    [('egg', 100), ('bacon', 30), ('spinach', 80), ('butter', 5)], S(
    ('Fry the bacon in a dry pan until crisp. Set it aside.', 'Frita o bacon numa frigideira sem gordura até ficar estaladiço. Reserva.'),
    ('Wilt the spinach in the same pan for 1 minute.', 'Salteia os espinafres na mesma frigideira 1 minuto.'),
    ('Fry the eggs in the butter and serve everything together.', 'Estrela os ovos na manteiga e serve tudo junto.'))),
  m('cottage_fruit', 'Cottage cheese with pear and almonds', 'Requeijão magro com pera e amêndoas', 'b', 3, 0, 0, 'intl',
    [('cottage', 200), ('pear', 120), ('almonds', 15)], S(
    ('Dice the pear.', 'Corta a pera aos cubos.'),
    ('Mix it into the cottage cheese and top with the almonds.', 'Mistura-a no requeijão e cobre com as amêndoas.'))),
  m('smoothie', 'Banana and berry smoothie with yogurt', 'Batido de banana e frutos vermelhos com iogurte', 'b', 5, 0, 0, 'intl',
    [('banana', 100), ('rasp', 80), ('yogurt', 150), ('oats', 20)], S(
    ('Put everything in a blender with a few ice cubes.', 'Põe tudo na liquidificadora com uns cubos de gelo.'),
    ('Blend for 30–60 seconds until smooth.', 'Tritura 30–60 segundos até ficar cremoso.'))),
  m('protein_oats', 'Protein oats with peanut butter', 'Aveia proteica com manteiga de amendoim', 'b', 5, 0, 1, 'intl',
    [('oats', 50), ('milk', 200), ('whey', 25), ('pb', 15), ('banana', 60)], S(
    ('Cook the oats in the milk for 3 minutes.', 'Coze a aveia no leite 3 minutos.'),
    ('Take off the heat and stir in the protein powder (it lumps if it boils).', 'Tira do lume e mexe a proteína em pó (se ferver faz grumos).'),
    ('Top with the peanut butter and sliced banana.', 'Cobre com a manteiga de amendoim e a banana às rodelas.'))),
  m('bagel_creamcheese', 'Bagel with cream cheese and smoked-style salmon', 'Bagel com queijo creme e salmão', 'b', 10, 0, 2, 'intl',
    [('bagel', 90), ('creamch', 30), ('salmon', 50), ('cucumber', 50)], S(
    ('Cook the salmon in a dry pan 3 minutes a side and flake it (or use leftover salmon).', 'Cozinha o salmão numa frigideira 3 minutos de cada lado e desfaz em lascas (ou usa salmão que sobrou).'),
    ('Toast the bagel halves and spread the cream cheese.', 'Torra as metades do bagel e barra com o queijo creme.'),
    ('Top with the salmon and thin cucumber slices.', 'Cobre com o salmão e fatias finas de pepino.'))),
  m('egg_muffins', 'Egg and vegetable cups', 'Queques de ovo e legumes', 'b', 25, 1, 0, 'intl',
    [('egg', 150), ('redpep', 50), ('spinach', 40), ('feta', 20), ('oil', 3)], S(
    ('Heat the oven to 180 °C and oil 4–5 muffin holes.', 'Aquece o forno a 180 °C e unta 4–5 formas de queque.'),
    ('Chop the pepper and spinach, split them into the cups with the crumbled feta.', 'Pica o pimento e os espinafres e divide-os pelas formas com o feta esfarelado.'),
    ('Beat the eggs with salt and pour over. Bake 18–20 minutes until set.', 'Bate os ovos com sal e deita por cima. Leva ao forno 18–20 minutos até prenderem.'),
    ('They keep 3 days in the fridge.', 'Guardam-se 3 dias no frigorífico.'))),
  m('fruit_salad_yogurt', 'Fruit salad with yogurt and seeds', 'Salada de fruta com iogurte e sementes', 'b', 8, 0, 0, 'intl',
    [('apple', 80), ('orange', 100), ('banana', 80), ('yogurt', 125), ('sunseeds', 10)], S(
    ('Cut all the fruit into bite-size pieces.', 'Corta toda a fruta em pedaços pequenos.'),
    ('Spoon the yogurt over and sprinkle the seeds.', 'Deita o iogurte por cima e polvilha as sementes.'))),
  m('chia_pudding', 'Chia pudding with mango', 'Pudim de chia com manga', 'b', 5, 0, 1, 'intl',
    [('chia', 25), ('soydrink', 200), ('mango', 100)], S(
    ('The night before: stir the chia into the soy drink, wait 5 minutes, stir again.', 'Na véspera: mistura a chia na bebida de soja, espera 5 minutos e mexe outra vez.'),
    ('Leave it in the fridge overnight.', 'Deixa no frigorífico durante a noite.'),
    ('Top with diced mango.', 'Cobre com manga aos cubos.'))),

  # ---------------- Mains (lunch or dinner) ----------------
  m('chicken_rice_broc', 'Grilled chicken, brown rice and broccoli', 'Frango grelhado, arroz integral e brócolos', 'm', 25, 0, 0, 'intl',
    [('chicken', 140), ('brownrice', 150), ('broccoli', 150), ('oil', 7)], S(
    ('Cook the rice as the packet says (about 20 minutes).', 'Coze o arroz como diz a embalagem (cerca de 20 minutos).'),
    ('Season the chicken with salt, pepper and garlic powder. Grill it in a hot pan with the oil, 5–6 minutes a side.', 'Tempera o frango com sal, pimenta e alho em pó. Grelha-o numa frigideira quente com o azeite, 5–6 minutos de cada lado.'),
    ('Steam or boil the broccoli for 4–5 minutes.', 'Coze os brócolos a vapor ou em água 4–5 minutos.'),
    ('Slice the chicken and serve with the rice and broccoli.', 'Corta o frango e serve com o arroz e os brócolos.'))),
  m('tuna_salad', 'Tuna salad with chickpeas', 'Salada de atum com grão', 'm', 10, 0, 0, 'med',
    [('tuna', 120), ('chickpeas', 120), ('lettuce', 80), ('tomato', 120), ('cucumber', 80), ('oil', 10)], S(
    ('Drain the tuna and rinse the chickpeas.', 'Escorre o atum e passa o grão por água.'),
    ('Chop the lettuce, tomato and cucumber.', 'Corta a alface, o tomate e o pepino.'),
    ('Mix everything with the olive oil, vinegar, salt and oregano.', 'Mistura tudo com o azeite, vinagre, sal e orégãos.'))),
  m('greek_salad', 'Greek salad with feta and bread', 'Salada grega com feta e pão', 'm', 10, 0, 1, 'med',
    [('feta', 60), ('tomato', 150), ('cucumber', 120), ('onion', 30), ('oil', 10), ('wmbread', 50)], S(
    ('Cut the tomato and cucumber in chunks and the onion in thin rings.', 'Corta o tomate e o pepino em pedaços e a cebola em rodelas finas.'),
    ('Put the feta on top, add oregano and the olive oil.', 'Põe o feta por cima, junta orégãos e o azeite.'),
    ('Serve with the bread.', 'Serve com o pão.'))),
  m('lentil_soup', 'Lentil and vegetable soup with bread', 'Sopa de lentilhas e legumes com pão', 'm', 35, 0, 0, 'med',
    [('lentils', 180), ('carrot', 80), ('onion', 50), ('tomato', 100), ('oil', 7), ('wmbread', 40)], S(
    ('Chop the onion and carrot and soften them in the oil for 5 minutes.', 'Pica a cebola e a cenoura e aloura-as no azeite 5 minutos.'),
    ('Add the chopped tomato, the lentils (rinsed, if dry: 60 g) and 600 ml of water.', 'Junta o tomate picado, as lentilhas (passadas por água; se secas, 60 g) e 600 ml de água.'),
    ('Simmer 25 minutes with salt, pepper and cumin, until the lentils are soft.', 'Deixa cozer 25 minutos com sal, pimenta e cominhos, até as lentilhas ficarem macias.'),
    ('Serve with the bread.', 'Serve com o pão.'))),
  m('chickpea_curry', 'Chickpea and spinach curry with rice', 'Caril de grão e espinafres com arroz', 'm', 30, 1, 0, 'asian',
    [('chickpeas', 180), ('spinach', 100), ('tomato', 150), ('onion', 50), ('oil', 10), ('rice', 150)], S(
    ('Start the rice (about 15 minutes).', 'Põe o arroz a cozer (cerca de 15 minutos).'),
    ('Soften the chopped onion in the oil, then add 1 tsp curry powder and a crushed garlic clove for 1 minute.', 'Aloura a cebola picada no azeite e junta 1 colher de chá de caril e um dente de alho esmagado, 1 minuto.'),
    ('Add the chopped tomato and chickpeas and simmer 10 minutes.', 'Junta o tomate picado e o grão e deixa apurar 10 minutos.'),
    ('Stir in the spinach until it wilts. Serve with the rice.', 'Junta os espinafres até murcharem. Serve com o arroz.'))),
  m('turkey_wrap', 'Turkey and salad wrap', 'Wrap de peru e salada', 'm', 10, 0, 0, 'intl',
    [('tortilla', 60), ('turkey', 100), ('lettuce', 40), ('tomato', 80), ('greek0', 30)], S(
    ('Grill the turkey in a hot pan 4 minutes a side and slice it.', 'Grelha o peru numa frigideira quente 4 minutos de cada lado e corta às tiras.'),
    ('Warm the tortilla 20 seconds in the pan.', 'Aquece a tortilha 20 segundos na frigideira.'),
    ('Spread the yogurt (with salt and lemon), add lettuce, tomato and turkey, and roll it up.', 'Barra o iogurte (com sal e limão), junta alface, tomate e peru, e enrola.'))),
  m('hummus_wrap', 'Hummus and roasted pepper wrap', 'Wrap de húmus e pimento', 'm', 10, 0, 0, 'med',
    [('tortilla', 60), ('hummus', 60), ('redpep', 100), ('spinach', 40), ('carrot', 60)], S(
    ('Cut the pepper into strips and cook it in a hot dry pan for 5 minutes until soft.', 'Corta o pimento em tiras e cozinha-o numa frigideira quente sem gordura 5 minutos.'),
    ('Grate the carrot.', 'Rala a cenoura.'),
    ('Spread the hummus on the tortilla, add spinach, carrot and pepper, and roll it up.', 'Barra o húmus na tortilha, junta espinafres, cenoura e pimento, e enrola.'))),
  m('quinoa_bowl', 'Quinoa bowl with black beans, corn and avocado', 'Taça de quinoa com feijão preto, milho e abacate', 'm', 25, 0, 1, 'mex',
    [('quinoa', 150), ('blackbeans', 100), ('corn', 60), ('avocado', 50), ('tomato', 80)], S(
    ('Rinse the quinoa and cook it 15 minutes in twice its volume of water.', 'Passa a quinoa por água e coze-a 15 minutos no dobro do volume de água.'),
    ('Rinse the beans and corn. Dice the tomato and avocado.', 'Passa o feijão e o milho por água. Corta o tomate e o abacate aos cubos.'),
    ('Put it all in a bowl with lime or lemon juice, salt and a pinch of chilli.', 'Junta tudo numa taça com sumo de lima ou limão, sal e uma pitada de piri-piri.'))),
  m('salmon_salad', 'Salmon salad with potatoes', 'Salada de salmão com batata', 'm', 25, 0, 2, 'intl',
    [('salmon', 120), ('potato', 180), ('lettuce', 80), ('cucumber', 80), ('oil', 7)], S(
    ('Boil the potatoes in chunks for 15 minutes.', 'Coze as batatas aos pedaços 15 minutos.'),
    ('Cook the salmon in a pan, skin down, 4 minutes, then 2 on the other side.', 'Cozinha o salmão numa frigideira, com a pele para baixo, 4 minutos e 2 do outro lado.'),
    ('Toss the lettuce and cucumber with the oil, lemon and salt; add the potatoes and flaked salmon.', 'Tempera a alface e o pepino com o azeite, limão e sal; junta as batatas e o salmão em lascas.'))),
  m('pasta_tomato_tuna', 'Wholewheat pasta with tomato and tuna', 'Massa integral com tomate e atum', 'm', 20, 0, 0, 'med',
    [('wwpasta', 180), ('tuna', 100), ('tomato', 150), ('onion', 30), ('oil', 7)], S(
    ('Cook the pasta (dry weight about 70 g) in salted water as the packet says.', 'Coze a massa (cerca de 70 g em seco) em água com sal como diz a embalagem.'),
    ('Meanwhile soften the chopped onion and garlic in the oil, add the chopped tomato and cook 8 minutes.', 'Entretanto aloura a cebola e o alho picados no azeite, junta o tomate picado e cozinha 8 minutos.'),
    ('Stir in the drained tuna, then the pasta.', 'Junta o atum escorrido e depois a massa.'))),
  m('chicken_caesar_keto', 'Chicken salad with avocado and parmesan', 'Salada de frango com abacate e parmesão', 'm', 15, 0, 1, 'intl',
    [('chicken', 150), ('lettuce', 100), ('avocado', 70), ('parm', 15), ('oil', 10)], S(
    ('Grill the seasoned chicken 5–6 minutes a side and slice it.', 'Grelha o frango temperado 5–6 minutos de cada lado e corta às tiras.'),
    ('Tear the lettuce, slice the avocado.', 'Rasga a alface e corta o abacate.'),
    ('Dress with the oil, lemon and salt, and shave the parmesan on top.', 'Tempera com o azeite, limão e sal, e põe lascas de parmesão por cima.'))),
  m('sardine_plate', 'Sardines with tomato salad and boiled potatoes', 'Sardinhas com salada de tomate e batata cozida', 'm', 20, 0, 0, 'pt',
    [('sardines', 100), ('tomato', 150), ('onion', 30), ('potato', 200), ('oil', 5)], S(
    ('Boil the potatoes in their skin for 15–20 minutes.', 'Coze as batatas com casca 15–20 minutos.'),
    ('Slice the tomato and onion, season with salt, oregano and the olive oil.', 'Corta o tomate e a cebola, tempera com sal, orégãos e o azeite.'),
    ('Warm the sardines in a pan or eat them as they are, with the salad and potatoes.', 'Aquece as sardinhas numa frigideira ou come-as assim, com a salada e as batatas.'))),
  m('beans_rice', 'Red beans with rice and peppers', 'Feijão vermelho com arroz e pimentos', 'm', 25, 0, 0, 'mex',
    [('redbeans', 180), ('rice', 150), ('redpep', 100), ('onion', 50), ('oil', 7)], S(
    ('Start the rice.', 'Põe o arroz a cozer.'),
    ('Soften the chopped onion and pepper in the oil for 6 minutes with cumin and paprika.', 'Aloura a cebola e o pimento picados no azeite 6 minutos com cominhos e colorau.'),
    ('Add the rinsed beans and a splash of water and cook 5 minutes. Serve over the rice.', 'Junta o feijão passado por água e um pouco de água e cozinha 5 minutos. Serve com o arroz.'))),
  m('tofu_stirfry', 'Tofu stir-fry with vegetables and rice', 'Salteado de tofu com legumes e arroz', 'm', 20, 1, 0, 'asian',
    [('tofu', 160), ('broccoli', 100), ('carrot', 80), ('redpep', 80), ('oil', 10), ('rice', 150)], S(
    ('Start the rice. Press the tofu dry with a towel and cut it in cubes.', 'Põe o arroz a cozer. Seca o tofu com um pano e corta-o aos cubos.'),
    ('Brown the tofu in half the oil on high heat, 5 minutes. Set it aside.', 'Aloura o tofu em metade do azeite em lume forte, 5 minutos. Reserva.'),
    ('Stir-fry the cut vegetables in the rest of the oil for 4–5 minutes, keeping them crisp.', 'Salteia os legumes cortados no resto do azeite 4–5 minutos, para ficarem estaladiços.'),
    ('Add the tofu and a splash of soy sauce and serve with the rice.', 'Junta o tofu e um pouco de molho de soja e serve com o arroz.'))),
  m('egg_salad_keto', 'Egg and tuna salad with olive oil', 'Salada de ovo e atum com azeite', 'm', 15, 0, 0, 'med',
    [('boiledegg', 100), ('tuna', 80), ('lettuce', 80), ('cucumber', 80), ('oil', 15)], S(
    ('Boil the eggs 9 minutes, cool and peel them.', 'Coze os ovos 9 minutos, arrefece-os e descasca.'),
    ('Cut the lettuce and cucumber, add the tuna and quartered eggs.', 'Corta a alface e o pepino, junta o atum e os ovos aos quartos.'),
    ('Dress with the oil, vinegar and salt.', 'Tempera com o azeite, vinagre e sal.'))),
  m('steak_salad_keto', 'Steak with green beans and butter', 'Bife com feijão-verde e manteiga', 'm', 20, 1, 2, 'intl',
    [('steak', 160), ('gbeans', 150), ('butter', 10)], S(
    ('Boil the green beans 6 minutes and drain.', 'Coze o feijão-verde 6 minutos e escorre.'),
    ('Take the steak out of the fridge 10 minutes before. Salt it and sear it in a very hot pan, 2–3 minutes a side.', 'Tira o bife do frigorífico 10 minutos antes. Salga e sela numa frigideira muito quente, 2–3 minutos de cada lado.'),
    ('Rest the steak 3 minutes. Toss the beans in the butter in the same pan.', 'Deixa o bife repousar 3 minutos. Salteia o feijão na manteiga na mesma frigideira.'))),
  m('soup_ham_roll', 'Vegetable soup with a ham roll', 'Sopa de legumes com pão com fiambre', 'm', 30, 0, 0, 'pt',
    [('pumpkin', 150), ('carrot', 80), ('potato', 100), ('onion', 50), ('oil', 7), ('roll', 60), ('turkeyham', 30)], S(
    ('Peel and chop the pumpkin, carrot, potato and onion.', 'Descasca e corta a abóbora, a cenoura, a batata e a cebola.'),
    ('Cover with water, add salt and boil 20 minutes.', 'Cobre com água, junta sal e coze 20 minutos.'),
    ('Blend smooth and stir in the olive oil.', 'Tritura e junta o azeite.'),
    ('Serve with the roll filled with ham.', 'Serve com o pão com fiambre.'))),
  m('couscous_veg', 'Couscous with roasted vegetables and feta', 'Cuscuz com legumes assados e feta', 'm', 30, 0, 0, 'med',
    [('couscous', 150), ('zucchini', 100), ('eggplant', 100), ('redpep', 80), ('feta', 40), ('oil', 10)], S(
    ('Heat the oven to 200 °C. Cut the vegetables in chunks, toss with the oil and salt, roast 25 minutes.', 'Aquece o forno a 200 °C. Corta os legumes em pedaços, envolve no azeite e sal e assa 25 minutos.'),
    ('Pour boiling water over the couscous (same volume), cover 5 minutes, then fluff with a fork.', 'Deita água a ferver sobre o cuscuz (o mesmo volume), tapa 5 minutos e solta com um garfo.'),
    ('Mix the vegetables into the couscous and crumble the feta on top.', 'Mistura os legumes no cuscuz e esfarela o feta por cima.'))),
  m('salmon_sweetpot', 'Baked salmon with sweet potato and asparagus', 'Salmão no forno com batata-doce e espargos', 'm', 30, 0, 2, 'intl',
    [('salmon', 140), ('sweetpot', 180), ('asparagus', 120), ('oil', 5)], S(
    ('Heat the oven to 200 °C. Cut the sweet potato in wedges, oil and salt them, roast 25 minutes.', 'Aquece o forno a 200 °C. Corta a batata-doce em gomos, tempera com azeite e sal e assa 25 minutos.'),
    ('After 12 minutes add the salmon and asparagus to the tray, with salt and lemon.', 'Ao fim de 12 minutos junta o salmão e os espargos ao tabuleiro, com sal e limão.'),
    ('Bake together until the salmon flakes (about 13 minutes).', 'Assa tudo até o salmão lascar (cerca de 13 minutos).'))),
  m('cod_potatoes', 'Cod with boiled potatoes, egg and greens', 'Bacalhau com batatas, ovo e grelos', 'm', 30, 0, 1, 'pt',
    [('saltcod', 150), ('potato', 200), ('boiledegg', 50), ('turnipgr', 100), ('oil', 10)], S(
    ('Use cod that was soaked 24–48 h (change the water a few times).', 'Usa bacalhau demolhado 24–48 h (muda a água algumas vezes).'),
    ('Boil the potatoes 15 minutes; add the egg for the last 10 and the cod and greens for the last 8.', 'Coze as batatas 15 minutos; junta o ovo nos últimos 10 e o bacalhau e os grelos nos últimos 8.'),
    ('Drain and serve with the olive oil and a crushed garlic clove.', 'Escorre e serve com o azeite e um dente de alho esmagado.'))),
  m('hake_veg', 'Hake with steamed vegetables and potatoes', 'Pescada com legumes e batata cozida', 'm', 25, 0, 1, 'pt',
    [('hake', 160), ('potato', 180), ('carrot', 80), ('broccoli', 100), ('oil', 7)], S(
    ('Boil the potatoes and carrot 15 minutes.', 'Coze as batatas e a cenoura 15 minutos.'),
    ('Add the hake and broccoli for the last 7 minutes (or steam them on top).', 'Junta a pescada e os brócolos nos últimos 7 minutos (ou coze-os a vapor por cima).'),
    ('Serve with the olive oil and lemon.', 'Serve com o azeite e limão.'))),
  m('chicken_thigh_keto', 'Roast chicken thighs with broccoli', 'Coxas de frango no forno com brócolos', 'm', 40, 0, 0, 'intl',
    [('thigh', 180), ('broccoli', 200), ('oil', 10)], S(
    ('Heat the oven to 200 °C. Rub the thighs with salt, paprika and garlic.', 'Aquece o forno a 200 °C. Esfrega as coxas com sal, colorau e alho.'),
    ('Roast 25 minutes.', 'Assa 25 minutos.'),
    ('Add the broccoli tossed in the oil and roast 12 more minutes.', 'Junta os brócolos envolvidos no azeite e assa mais 12 minutos.'))),
  m('turkey_pasta', 'Turkey bolognese with wholewheat pasta', 'Massa integral à bolonhesa de peru', 'm', 30, 1, 0, 'med',
    [('turkey', 130), ('wwpasta', 180), ('tomato', 150), ('onion', 40), ('carrot', 50), ('oil', 7)], S(
    ('Chop the onion and carrot finely and soften in the oil for 5 minutes.', 'Pica a cebola e a cenoura e aloura no azeite 5 minutos.'),
    ('Add the minced turkey and brown it, breaking it up, 5 minutes.', 'Junta o peru picado e aloura, a desfazer, 5 minutos.'),
    ('Add the chopped tomato, salt and oregano and simmer 15 minutes.', 'Junta o tomate picado, sal e orégãos e deixa apurar 15 minutos.'),
    ('Meanwhile cook the pasta, then mix.', 'Entretanto coze a massa e mistura.'))),
  m('beef_chili', 'Lean beef chilli with rice', 'Chili de carne magra com arroz', 'm', 35, 1, 1, 'mex',
    [('leanbeef', 120), ('redbeans', 100), ('tomato', 150), ('onion', 50), ('redpep', 60), ('rice', 130)], S(
    ('Soften the chopped onion and pepper in a pot for 5 minutes.', 'Aloura a cebola e o pimento picados num tacho 5 minutos.'),
    ('Add the beef and brown it. Add cumin, paprika and chilli to taste.', 'Junta a carne e aloura. Junta cominhos, colorau e piri-piri a gosto.'),
    ('Add the tomato and beans and simmer 20 minutes.', 'Junta o tomate e o feijão e deixa apurar 20 minutos.'),
    ('Serve with the rice.', 'Serve com o arroz.'))),
  m('pork_cabbage', 'Pork loin with cabbage and potatoes', 'Lombo de porco com couve e batata', 'm', 30, 0, 1, 'pt',
    [('pork', 150), ('cabbage', 150), ('potato', 180), ('oil', 7)], S(
    ('Boil the potatoes 15 minutes; add the sliced cabbage for the last 6.', 'Coze as batatas 15 minutos; junta a couve cortada nos últimos 6.'),
    ('Season the pork slices with salt, garlic and bay leaf and grill them 3–4 minutes a side.', 'Tempera os bifes de lombo com sal, alho e louro e grelha 3–4 minutos de cada lado.'),
    ('Serve with the olive oil over the vegetables.', 'Serve com o azeite por cima dos legumes.'))),
  m('shrimp_rice', 'Shrimp with garlic, peas and rice', 'Camarão com alho, ervilhas e arroz', 'm', 20, 1, 2, 'pt',
    [('shrimp', 150), ('garlic', 5), ('peas', 80), ('rice', 150), ('oil', 10)], S(
    ('Start the rice; add the peas for the last 4 minutes.', 'Põe o arroz a cozer; junta as ervilhas nos últimos 4 minutos.'),
    ('Warm the oil with the sliced garlic, add the shrimp and cook 2–3 minutes until pink.', 'Aquece o azeite com o alho às lâminas, junta o camarão e cozinha 2–3 minutos até ficar rosado.'),
    ('Add coriander or parsley and lemon, and serve over the rice.', 'Junta coentros ou salsa e limão, e serve com o arroz.'))),
  m('octopus_potatoes', 'Octopus with potatoes and olive oil', 'Polvo com batatas e azeite', 'm', 50, 1, 2, 'pt',
    [('octopus', 180), ('potato', 200), ('garlic', 5), ('oil', 12)], S(
    ('Boil the (thawed) octopus with an onion for 40 minutes, until a fork goes in easily.', 'Coze o polvo (descongelado) com uma cebola 40 minutos, até o garfo entrar bem.'),
    ('Boil the potatoes in their skin for 20 minutes.', 'Coze as batatas com casca 20 minutos.'),
    ('Cut the octopus, crush the potatoes lightly, pour over the oil warmed with the garlic.', 'Corta o polvo, dá um murro nas batatas e rega com o azeite aquecido com o alho.'))),
  m('veg_lasagne', 'Lentil and vegetable pasta bake', 'Massa no forno com lentilhas e legumes', 'm', 45, 1, 0, 'med',
    [('lentils', 150), ('pasta', 150), ('zucchini', 100), ('tomato', 150), ('mozz', 40)], S(
    ('Cook the pasta 2 minutes less than the packet says. Heat the oven to 200 °C.', 'Coze a massa menos 2 minutos do que diz a embalagem. Aquece o forno a 200 °C.'),
    ('Cook the diced courgette and tomato 10 minutes, add the lentils, salt and oregano.', 'Cozinha a curgete e o tomate aos cubos 10 minutos, junta as lentilhas, sal e orégãos.'),
    ('Mix with the pasta in a dish, top with the mozzarella and bake 20 minutes.', 'Mistura com a massa num pirex, cobre com a mozzarella e leva ao forno 20 minutos.'))),
  m('tofu_curry', 'Tofu and vegetable curry with rice', 'Caril de tofu e legumes com arroz', 'm', 30, 1, 0, 'asian',
    [('tofu', 150), ('cauli', 120), ('peas', 60), ('tomato', 120), ('oil', 10), ('rice', 150)], S(
    ('Start the rice. Cube the tofu and brown it in the oil, 5 minutes.', 'Põe o arroz a cozer. Corta o tofu aos cubos e aloura-o no azeite 5 minutos.'),
    ('Add 1 tsp curry powder, then the cauliflower florets and chopped tomato with a splash of water.', 'Junta 1 colher de chá de caril, depois a couve-flor em raminhos e o tomate picado com um pouco de água.'),
    ('Cover and simmer 12 minutes, add the peas for the last 3. Serve with the rice.', 'Tapa e deixa cozer 12 minutos; junta as ervilhas nos últimos 3. Serve com o arroz.'))),
  m('omelette_dinner', 'Spinach omelette with salad and potatoes', 'Omelete de espinafres com salada e batata', 'm', 20, 0, 0, 'intl',
    [('egg', 150), ('spinach', 80), ('lettuce', 60), ('tomato', 100), ('potato', 150), ('oil', 7)], S(
    ('Boil the potatoes in chunks 15 minutes.', 'Coze as batatas aos pedaços 15 minutos.'),
    ('Wilt the spinach in a little oil, pour in the beaten, salted eggs and cook on low heat until set; fold.', 'Salteia os espinafres num pouco de azeite, deita os ovos batidos com sal e cozinha em lume brando até prender; dobra.'),
    ('Serve with the lettuce and tomato salad and the potatoes.', 'Serve com a salada de alface e tomate e as batatas.'))),
  m('mackerel_salad', 'Grilled mackerel with salad and rice', 'Cavala grelhada com salada e arroz', 'm', 20, 0, 0, 'pt',
    [('mackerel', 140), ('lettuce', 80), ('tomato', 120), ('rice', 130)], S(
    ('Start the rice.', 'Põe o arroz a cozer.'),
    ('Salt the mackerel and grill it in a hot pan, skin down first, 4 minutes then 2.', 'Salga a cavala e grelha-a numa frigideira quente, primeiro com a pele para baixo, 4 minutos e depois 2.'),
    ('Serve with the salad dressed with vinegar and salt, and the rice.', 'Serve com a salada temperada com vinagre e sal, e o arroz.'))),
  m('chicken_fajitas', 'Chicken fajitas with peppers', 'Fajitas de frango com pimentos', 'm', 25, 0, 1, 'mex',
    [('chicken', 140), ('tortilla', 90), ('redpep', 120), ('onion', 60), ('oil', 7), ('greek0', 40)], S(
    ('Cut the chicken, pepper and onion in strips. Season the chicken with cumin, paprika, salt and lime.', 'Corta o frango, o pimento e a cebola em tiras. Tempera o frango com cominhos, colorau, sal e lima.'),
    ('Cook the chicken in the hot oil 5 minutes, add the vegetables and cook 5 more.', 'Cozinha o frango no azeite quente 5 minutos, junta os legumes e cozinha mais 5.'),
    ('Warm the tortillas, fill them and top with the yogurt.', 'Aquece as tortilhas, recheia-as e põe o iogurte por cima.'))),
  m('stuffed_zucchini_keto', 'Courgette with minced beef and cheese', 'Curgete com carne picada e queijo', 'm', 35, 1, 1, 'med',
    [('leanbeef', 140), ('zucchini', 250), ('tomato', 80), ('mozz', 30), ('oil', 5)], S(
    ('Heat the oven to 200 °C. Halve the courgettes lengthwise and scoop out the middle; chop the scooped part.', 'Aquece o forno a 200 °C. Corta as curgetes ao meio no comprimento e tira o miolo; pica o miolo.'),
    ('Brown the beef in the oil with the chopped courgette, tomato, salt and oregano, 8 minutes.', 'Aloura a carne no azeite com o miolo picado, tomate, sal e orégãos, 8 minutos.'),
    ('Fill the courgettes, top with mozzarella and bake 20 minutes.', 'Recheia as curgetes, cobre com a mozzarella e leva ao forno 20 minutos.'))),
  m('salmon_keto', 'Salmon with spinach and butter', 'Salmão com espinafres e manteiga', 'm', 20, 0, 2, 'intl',
    [('salmon', 160), ('spinach', 150), ('butter', 10)], S(
    ('Salt the salmon and cook it skin down in a hot pan 5 minutes, turn and cook 3 more.', 'Salga o salmão e cozinha-o com a pele para baixo numa frigideira quente 5 minutos; vira e cozinha mais 3.'),
    ('Take it out, melt the butter with a garlic clove and wilt the spinach, 2 minutes.', 'Retira-o, derrete a manteiga com um dente de alho e salteia os espinafres 2 minutos.'),
    ('Serve with lemon.', 'Serve com limão.'))),
  m('bean_stew', 'White bean and kale stew with bread', 'Feijoada de feijão branco e couve com pão', 'm', 35, 0, 0, 'pt',
    [('whitebeans', 200), ('kale', 100), ('carrot', 60), ('onion', 50), ('oil', 10), ('wmbread', 40)], S(
    ('Soften the chopped onion, garlic and carrot in the oil for 6 minutes.', 'Aloura a cebola, o alho e a cenoura picados no azeite 6 minutos.'),
    ('Add the beans, a bay leaf, paprika and 300 ml water and simmer 15 minutes.', 'Junta o feijão, uma folha de louro, colorau e 300 ml de água e deixa cozer 15 minutos.'),
    ('Add the shredded kale and cook 8 more minutes. Serve with the bread.', 'Junta a couve cortada fina e coze mais 8 minutos. Serve com o pão.'))),
  m('chickpea_quinoa', 'Chickpea and quinoa salad with lemon', 'Salada de grão e quinoa com limão', 'm', 20, 0, 0, 'med',
    [('chickpeas', 150), ('quinoa', 120), ('cucumber', 100), ('tomato', 100), ('lemon', 10), ('oil', 10)], S(
    ('Cook the rinsed quinoa 15 minutes and let it cool a little.', 'Coze a quinoa passada por água 15 minutos e deixa arrefecer um pouco.'),
    ('Dice the cucumber and tomato; rinse the chickpeas.', 'Corta o pepino e o tomate aos cubos; passa o grão por água.'),
    ('Mix everything with the lemon juice, oil, salt and fresh herbs.', 'Mistura tudo com o sumo de limão, o azeite, sal e ervas frescas.'))),
  # new mains
  m('caldo_verde', 'Caldo verde (kale and potato soup) with chorizo', 'Caldo verde com chouriço', 'm', 30, 0, 0, 'pt',
    [('potato', 250), ('kale', 100), ('onion', 50), ('chorizo', 20), ('oil', 10), ('wmbread', 40)], S(
    ('Boil the peeled potatoes and onion in 600 ml salted water for 20 minutes, then blend smooth.', 'Coze as batatas e a cebola descascadas em 600 ml de água com sal 20 minutos e tritura.'),
    ('Shred the kale very thinly and boil it in the soup for 5 minutes.', 'Corta a couve muito fina e coze-a na sopa 5 minutos.'),
    ('Add the olive oil and serve with chorizo slices and the bread.', 'Junta o azeite e serve com rodelas de chouriço e o pão.'))),
  m('bacalhau_bras', 'Bacalhau à Brás (cod, egg and potato)', 'Bacalhau à Brás', 'm', 30, 1, 1, 'pt',
    [('saltcod', 130), ('egg', 100), ('potato', 150), ('onion', 60), ('oil', 12)], S(
    ('Use soaked cod: boil it 5 minutes, then flake it without skin and bones.', 'Usa bacalhau demolhado: coze-o 5 minutos e desfaz em lascas sem pele nem espinhas.'),
    ('Cut the potatoes in very thin sticks and pan-fry them in half the oil until golden; set aside.', 'Corta as batatas em palitos muito finos e aloura-as em metade do azeite; reserva.'),
    ('Soften the sliced onion and garlic in the rest of the oil, add the cod, then the potatoes.', 'Aloura a cebola às meias-luas e o alho no resto do azeite, junta o bacalhau e depois a batata.'),
    ('Pour in the beaten eggs and stir off the heat until creamy. Add parsley and olives.', 'Deita os ovos batidos e mexe fora do lume até ficar cremoso. Junta salsa e azeitonas.'))),
  m('arroz_frango', 'Portuguese chicken rice', 'Arroz de frango', 'm', 35, 0, 0, 'pt',
    [('thigh', 150), ('rice', 160), ('onion', 50), ('tomato', 80), ('carrot', 50), ('peas', 50), ('oil', 7)], S(
    ('Brown the chicken pieces in the oil with salt, 6 minutes.', 'Aloura os pedaços de frango no azeite com sal, 6 minutos.'),
    ('Add the chopped onion, garlic, tomato and carrot and cook 5 minutes.', 'Junta a cebola, o alho, o tomate e a cenoura picados e cozinha 5 minutos.'),
    ('Add the rice (about 60 g dry) and twice its volume of hot water; cook 15 minutes, add the peas for the last 5.', 'Junta o arroz (cerca de 60 g em cru) e o dobro do volume de água quente; coze 15 minutos, as ervilhas nos últimos 5.'),
    ('Leave it a little wet (malandrinho) and add parsley.', 'Deixa-o malandrinho e junta salsa.'))),
  m('bitoque', 'Steak with egg, rice and salad (bitoque)', 'Bitoque', 'm', 25, 0, 2, 'pt',
    [('steak', 140), ('egg', 50), ('rice', 130), ('lettuce', 60), ('tomato', 80), ('oil', 7)], S(
    ('Start the rice.', 'Põe o arroz a cozer.'),
    ('Season the steak with garlic, bay leaf, salt and a splash of white wine (optional) and sear it 2–3 minutes a side.', 'Tempera o bife com alho, louro, sal e um pouco de vinho branco (opcional) e sela 2–3 minutos de cada lado.'),
    ('Fry the egg in the same pan and put it on the steak.', 'Estrela o ovo na mesma frigideira e põe-no sobre o bife.'),
    ('Serve with the rice and the salad.', 'Serve com o arroz e a salada.'))),
  m('caldeirada', 'Fish stew with potatoes and peppers', 'Caldeirada de peixe', 'm', 40, 1, 1, 'pt',
    [('hake', 170), ('potato', 200), ('tomato', 120), ('redpep', 60), ('onion', 60), ('oil', 10)], S(
    ('In a wide pot make layers: sliced onion, potato, pepper, tomato, then the fish on top.', 'Num tacho largo faz camadas: cebola às rodelas, batata, pimento, tomate e o peixe por cima.'),
    ('Add salt, paprika, a bay leaf, the oil and 150 ml water (or white wine and water).', 'Junta sal, colorau, uma folha de louro, o azeite e 150 ml de água (ou vinho branco e água).'),
    ('Cover and cook on low heat 25–30 minutes without stirring, just shaking the pot. Add parsley.', 'Tapa e coze em lume brando 25–30 minutos sem mexer, só abanando o tacho. Junta salsa.'))),
  m('feijoada_light', 'Bean stew with pork and chorizo (light feijoada)', 'Feijoada leve com porco e chouriço', 'm', 40, 1, 1, 'pt',
    [('redbeans', 180), ('pork', 100), ('chorizo', 20), ('carrot', 60), ('cabbage', 80), ('onion', 50), ('rice', 100)], S(
    ('Brown the diced pork and sliced chorizo in a pot, 5 minutes.', 'Aloura o porco aos cubos e o chouriço às rodelas num tacho, 5 minutos.'),
    ('Add the onion, garlic and carrot and cook 5 minutes.', 'Junta a cebola, o alho e a cenoura e cozinha 5 minutos.'),
    ('Add the beans, cabbage, paprika and 250 ml water and simmer 25 minutes.', 'Junta o feijão, a couve, colorau e 250 ml de água e deixa cozer 25 minutos.'),
    ('Serve with a little rice.', 'Serve com um pouco de arroz.'))),
  m('grao_bacalhau', 'Chickpeas with cod, egg and olive oil', 'Grão com bacalhau', 'm', 25, 0, 1, 'pt',
    [('chickpeas', 180), ('saltcod', 120), ('boiledegg', 50), ('onion', 30), ('oil', 12)], S(
    ('Boil the soaked cod 8 minutes and the egg 9 minutes.', 'Coze o bacalhau demolhado 8 minutos e o ovo 9 minutos.'),
    ('Warm the rinsed chickpeas in the cod water for 3 minutes and drain.', 'Aquece o grão passado por água na água do bacalhau 3 minutos e escorre.'),
    ('Serve the cod and chickpeas with the egg, raw onion, parsley, olive oil and vinegar.', 'Serve o bacalhau e o grão com o ovo, cebola crua, salsa, azeite e vinagre.'))),
  m('frango_assado', 'Roast chicken with salad and baked potato', 'Frango assado com salada e batata', 'm', 50, 0, 0, 'pt',
    [('thigh', 180), ('bakedpot', 200), ('lettuce', 80), ('tomato', 100), ('oil', 7)], S(
    ('Heat the oven to 200 °C. Rub the chicken with garlic, paprika, salt, lemon and a little oil.', 'Aquece o forno a 200 °C. Esfrega o frango com alho, colorau, sal, limão e um pouco de azeite.'),
    ('Roast the chicken and the potatoes (halved) for 40–45 minutes.', 'Assa o frango e as batatas (cortadas ao meio) 40–45 minutos.'),
    ('Serve with the lettuce and tomato salad.', 'Serve com a salada de alface e tomate.'))),
  m('prego', 'Steak sandwich with salad (prego)', 'Prego no pão com salada', 'm', 15, 0, 1, 'pt',
    [('steak', 110), ('roll', 70), ('lettuce', 50), ('tomato', 80), ('oil', 3)], S(
    ('Flatten the steak, season with garlic, salt and bay leaf.', 'Achata o bife e tempera com alho, sal e louro.'),
    ('Sear it 1–2 minutes a side in a very hot pan.', 'Sela-o 1–2 minutos de cada lado numa frigideira muito quente.'),
    ('Put it in the roll (mustard is nice) with lettuce and tomato.', 'Põe-no no pão (com mostarda fica bem) com alface e tomate.'))),
  m('bifana', 'Pork in a roll with salad (bifana)', 'Bifana com salada', 'm', 15, 0, 0, 'pt',
    [('pork', 110), ('roll', 70), ('lettuce', 60), ('tomato', 80), ('oil', 5)], S(
    ('Cut the pork in thin slices and season with garlic, paprika, bay leaf, salt and a splash of white wine.', 'Corta o porco em bifes finos e tempera com alho, colorau, louro, sal e um pouco de vinho branco.'),
    ('Cook in the oil 2 minutes a side, pour in the marinade and let it reduce.', 'Cozinha no azeite 2 minutos de cada lado, deita a marinada e deixa reduzir.'),
    ('Serve in the roll with the salad on the side.', 'Serve no pão com a salada a acompanhar.'))),
  m('octopus_salad', 'Octopus salad', 'Salada de polvo', 'm', 15, 0, 2, 'pt',
    [('octopus', 160), ('onion', 40), ('redpep', 60), ('greenpep', 40), ('oil', 12)], S(
    ('Use boiled octopus (or boil it 40 minutes the day before) and cut it in pieces.', 'Usa polvo cozido (ou coze-o 40 minutos na véspera) e corta em pedaços.'),
    ('Finely chop the onion and peppers.', 'Pica a cebola e os pimentos.'),
    ('Mix with the olive oil, vinegar, salt and lots of coriander or parsley; leave 10 minutes.', 'Mistura com o azeite, vinagre, sal e muitos coentros ou salsa; deixa 10 minutos.'))),
  m('pescada_cozida', 'Boiled hake with egg and green beans', 'Pescada cozida com ovo e feijão-verde', 'm', 20, 0, 1, 'pt',
    [('hake', 170), ('gbeans', 150), ('boiledegg', 50), ('potato', 150), ('oil', 10)], S(
    ('Boil the potatoes 15 minutes with the egg; add the green beans for the last 7 and the hake for the last 6.', 'Coze as batatas 15 minutos com o ovo; junta o feijão-verde nos últimos 7 e a pescada nos últimos 6.'),
    ('Serve with the olive oil, vinegar and salt.', 'Serve com azeite, vinagre e sal.'))),
  m('squid_grilled', 'Grilled squid with potatoes and salad', 'Lulas grelhadas com batata e salada', 'm', 25, 1, 1, 'pt',
    [('squid', 180), ('potato', 180), ('lettuce', 60), ('tomato', 80), ('oil', 10)], S(
    ('Boil the potatoes 15 minutes.', 'Coze as batatas 15 minutos.'),
    ('Clean the squid, score it lightly, salt it and grill it in a very hot pan, 2 minutes a side.', 'Limpa as lulas, faz uns golpes leves, salga e grelha numa frigideira muito quente, 2 minutos de cada lado.'),
    ('Pour over the oil with garlic and parsley; serve with the potatoes and salad.', 'Rega com azeite com alho e salsa; serve com as batatas e a salada.'))),
  m('shakshuka', 'Shakshuka (eggs in tomato and pepper) with bread', 'Shakshuka (ovos em tomate e pimento) com pão', 'm', 25, 0, 0, 'med',
    [('egg', 100), ('tomato', 250), ('redpep', 100), ('onion', 50), ('oil', 8), ('wmbread', 50)], S(
    ('Soften the sliced onion and pepper in the oil for 8 minutes.', 'Aloura a cebola e o pimento às tiras no azeite 8 minutos.'),
    ('Add the chopped tomato, garlic, cumin, paprika and salt and simmer 10 minutes.', 'Junta o tomate picado, alho, cominhos, colorau e sal e deixa apurar 10 minutos.'),
    ('Make 2 hollows, crack in the eggs, cover and cook 5–6 minutes until the whites set.', 'Faz 2 covas, parte os ovos lá dentro, tapa e cozinha 5–6 minutos até as claras prenderem.'),
    ('Serve with the bread.', 'Serve com o pão.'))),
  m('tortilla_espanola', 'Potato omelette with salad', 'Tortilha de batata com salada', 'm', 35, 1, 0, 'med',
    [('egg', 150), ('potato', 200), ('onion', 60), ('oil', 12), ('lettuce', 60), ('tomato', 80)], S(
    ('Slice the potatoes and onion thinly and cook them slowly in the oil, covered, 15 minutes until soft.', 'Corta as batatas e a cebola às fatias finas e cozinha-as devagar no azeite, tapadas, 15 minutos até ficarem macias.'),
    ('Mix them into the beaten, salted eggs.', 'Mistura-as nos ovos batidos com sal.'),
    ('Pour back into the pan, cook on low 6 minutes, flip with a plate and cook 3 more.', 'Volta a deitar na frigideira, cozinha em lume brando 6 minutos, vira com um prato e cozinha mais 3.'),
    ('Serve with the salad.', 'Serve com a salada.'))),
  m('feta_spinach_pasta', 'Pasta with spinach, feta and tomato', 'Massa com espinafres, feta e tomate', 'm', 20, 0, 0, 'med',
    [('wwpasta', 180), ('spinach', 100), ('tomato', 120), ('feta', 40), ('oil', 7)], S(
    ('Cook the pasta.', 'Coze a massa.'),
    ('Warm the oil with garlic, add halved cherry or chopped tomatoes for 4 minutes, then the spinach until wilted.', 'Aquece o azeite com alho, junta o tomate picado 4 minutos e depois os espinafres até murcharem.'),
    ('Mix in the pasta and crumble the feta on top.', 'Mistura a massa e esfarela o feta por cima.'))),
  m('minestrone', 'Minestrone (vegetable, bean and pasta soup)', 'Minestrone (sopa de legumes, feijão e massa)', 'm', 35, 0, 0, 'med',
    [('whitebeans', 120), ('pasta', 80), ('carrot', 60), ('celery', 40), ('zucchini', 80), ('tomato', 120), ('onion', 40), ('oil', 8), ('parm', 10)], S(
    ('Soften the chopped onion, carrot and celery in the oil for 6 minutes.', 'Aloura a cebola, a cenoura e o aipo picados no azeite 6 minutos.'),
    ('Add the tomato, courgette, beans and 600 ml water with salt and herbs; simmer 15 minutes.', 'Junta o tomate, a curgete, o feijão e 600 ml de água com sal e ervas; deixa cozer 15 minutos.'),
    ('Add the small pasta and cook until done (8–10 minutes). Serve with parmesan.', 'Junta a massinha e coze até estar (8–10 minutos). Serve com parmesão.'))),
  m('mushroom_risotto', 'Mushroom risotto', 'Risoto de cogumelos', 'm', 35, 1, 1, 'med',
    [('rice', 180), ('mush', 150), ('onion', 40), ('parm', 20), ('butter', 8), ('oil', 5)], S(
    ('Soften the chopped onion in the oil, add the sliced mushrooms and cook 5 minutes.', 'Aloura a cebola picada no azeite, junta os cogumelos laminados e cozinha 5 minutos.'),
    ('Add the rice (about 70 g dry) and stir 1 minute.', 'Junta o arroz (cerca de 70 g em cru) e mexe 1 minuto.'),
    ('Add hot stock a ladle at a time, stirring, for 18 minutes until creamy.', 'Junta caldo quente uma concha de cada vez, a mexer, durante 18 minutos até ficar cremoso.'),
    ('Off the heat stir in the butter and parmesan.', 'Fora do lume junta a manteiga e o parmesão.'))),
  m('caprese_pasta', 'Pasta salad with tomato, mozzarella and basil', 'Salada de massa com tomate, mozzarella e manjericão', 'm', 20, 0, 1, 'med',
    [('pasta', 170), ('tomato', 150), ('mozz', 50), ('spinach', 30), ('oil', 10)], S(
    ('Cook the pasta, rinse in cold water and drain.', 'Coze a massa, passa por água fria e escorre.'),
    ('Cut the tomato and mozzarella in cubes.', 'Corta o tomate e a mozzarella aos cubos.'),
    ('Mix with the spinach leaves, oil, salt and basil.', 'Mistura com as folhas de espinafre, azeite, sal e manjericão.'))),
  m('eggplant_bake', 'Aubergine and lentil bake with cheese', 'Beringela no forno com lentilhas e queijo', 'm', 45, 1, 0, 'med',
    [('eggplant', 250), ('lentils', 120), ('tomato', 150), ('onion', 40), ('mozz', 40), ('oil', 8)], S(
    ('Heat the oven to 200 °C. Slice the aubergine, brush with oil and bake 15 minutes.', 'Aquece o forno a 200 °C. Corta a beringela às fatias, pincela com azeite e assa 15 minutos.'),
    ('Meanwhile cook the onion and tomato 8 minutes, add the lentils, salt and oregano.', 'Entretanto cozinha a cebola e o tomate 8 minutos, junta as lentilhas, sal e orégãos.'),
    ('Layer aubergine and lentils in a dish, top with mozzarella, bake 20 minutes.', 'Faz camadas de beringela e lentilhas num pirex, cobre com a mozzarella e leva ao forno 20 minutos.'))),
  m('lamb_couscous', 'Lamb with couscous and roasted vegetables', 'Borrego com cuscuz e legumes assados', 'm', 35, 1, 2, 'med',
    [('lamb', 130), ('couscous', 130), ('zucchini', 100), ('carrot', 80), ('oil', 8)], S(
    ('Roast the courgette and carrot in chunks with half the oil at 200 °C for 25 minutes.', 'Assa a curgete e a cenoura aos pedaços com metade do azeite a 200 °C, 25 minutos.'),
    ('Season the lamb with cumin, garlic and salt and cook it in the rest of the oil, 4 minutes a side.', 'Tempera o borrego com cominhos, alho e sal e cozinha no resto do azeite 4 minutos de cada lado.'),
    ('Make the couscous with boiling water, 5 minutes covered, and serve everything together.', 'Prepara o cuscuz com água a ferver, 5 minutos tapado, e serve tudo junto.'))),
  m('chicken_souvlaki', 'Chicken skewers with yogurt sauce and pitta-style bread', 'Espetadas de frango com molho de iogurte e pão', 'm', 25, 0, 1, 'med',
    [('chicken', 140), ('greek0', 60), ('cucumber', 60), ('tomato', 100), ('tortilla', 60), ('oil', 6)], S(
    ('Cube the chicken and mix with oil, lemon, oregano, garlic and salt; thread onto skewers.', 'Corta o frango aos cubos e mistura com azeite, limão, orégãos, alho e sal; enfia em espetos.'),
    ('Grill them in a hot pan or oven grill 10–12 minutes, turning.', 'Grelha numa frigideira quente ou no grill 10–12 minutos, a virar.'),
    ('Mix the yogurt with grated cucumber, salt and garlic.', 'Mistura o iogurte com pepino ralado, sal e alho.'),
    ('Serve with the warm flatbread and tomato.', 'Serve com o pão quente e o tomate.'))),
  m('fried_rice_tofu', 'Vegetable fried rice with tofu', 'Arroz salteado com legumes e tofu', 'm', 20, 0, 0, 'asian',
    [('rice', 170), ('tofu', 120), ('peas', 60), ('carrot', 60), ('corn', 40), ('oil', 10)], S(
    ('Use cold cooked rice (cooked earlier or the day before) – it fries better.', 'Usa arroz cozido frio (da véspera ou de antes) – salteia melhor.'),
    ('Brown the cubed tofu in the oil, add the diced carrot, peas and corn and cook 4 minutes.', 'Aloura o tofu aos cubos no azeite, junta a cenoura aos cubos, as ervilhas e o milho e cozinha 4 minutos.'),
    ('Add the rice and soy sauce and stir-fry on high heat 4 minutes.', 'Junta o arroz e molho de soja e salteia em lume forte 4 minutos.'))),
  m('egg_fried_rice', 'Egg fried rice with vegetables', 'Arroz salteado com ovo e legumes', 'm', 15, 0, 0, 'asian',
    [('rice', 170), ('egg', 100), ('peas', 60), ('carrot', 50), ('onion', 30), ('oil', 8)], S(
    ('Use cold cooked rice.', 'Usa arroz cozido frio.'),
    ('Stir-fry the onion, carrot and peas in the oil for 3 minutes.', 'Salteia a cebola, a cenoura e as ervilhas no azeite 3 minutos.'),
    ('Push to one side, scramble the eggs, then add the rice and soy sauce and toss 3 minutes.', 'Afasta para um lado, mexe os ovos, junta o arroz e o molho de soja e salteia 3 minutos.'))),
  m('chicken_stirfry_noodles', 'Chicken and vegetable noodles', 'Massa salteada com frango e legumes', 'm', 20, 0, 1, 'asian',
    [('chicken', 130), ('pasta', 160), ('broccoli', 80), ('redpep', 70), ('carrot', 50), ('oil', 8)], S(
    ('Cook the noodles or spaghetti and drain.', 'Coze a massa (esparguete ou noodles) e escorre.'),
    ('Stir-fry the chicken strips in the oil on high heat 5 minutes.', 'Salteia o frango às tiras no azeite em lume forte 5 minutos.'),
    ('Add the cut vegetables, garlic and ginger and cook 4 minutes.', 'Junta os legumes cortados, alho e gengibre e cozinha 4 minutos.'),
    ('Add the noodles and soy sauce and toss.', 'Junta a massa e o molho de soja e envolve.'))),
  m('peanut_tofu_rice', 'Peanut tofu with greens and rice', 'Tofu com molho de amendoim, legumes e arroz', 'm', 25, 1, 0, 'asian',
    [('tofu', 140), ('pb', 20), ('broccoli', 100), ('gbeans', 80), ('rice', 150), ('oil', 6)], S(
    ('Start the rice. Brown the cubed tofu in the oil.', 'Põe o arroz a cozer. Aloura o tofu aos cubos no azeite.'),
    ('Steam the broccoli and green beans for 5 minutes.', 'Coze os brócolos e o feijão-verde a vapor 5 minutos.'),
    ('Mix the peanut butter with soy sauce, lime and a little hot water into a sauce.', 'Mistura a manteiga de amendoim com molho de soja, lima e um pouco de água quente para fazer um molho.'),
    ('Toss the tofu and greens in the sauce and serve with the rice.', 'Envolve o tofu e os legumes no molho e serve com o arroz.'))),
  m('lentil_sweetpot_curry', 'Red lentil and sweet potato curry', 'Caril de lentilhas e batata-doce', 'm', 30, 0, 0, 'asian',
    [('lentils', 160), ('sweetpot', 150), ('spinach', 60), ('tomato', 100), ('onion', 50), ('oil', 7), ('rice', 100)], S(
    ('Soften the onion in the oil, add curry powder, garlic and ginger for 1 minute.', 'Aloura a cebola no azeite e junta caril, alho e gengibre por 1 minuto.'),
    ('Add the diced sweet potato, tomato, lentils and 300 ml water; simmer 20 minutes.', 'Junta a batata-doce aos cubos, o tomate, as lentilhas e 300 ml de água; deixa cozer 20 minutos.'),
    ('Stir in the spinach and serve with the rice.', 'Junta os espinafres e serve com o arroz.'))),
  m('pumpkin_chickpea_curry', 'Pumpkin and chickpea curry', 'Caril de abóbora e grão', 'm', 30, 0, 0, 'asian',
    [('pumpkin', 200), ('chickpeas', 150), ('onion', 50), ('tomato', 100), ('oil', 7), ('rice', 130)], S(
    ('Start the rice. Soften the onion in the oil with curry powder.', 'Põe o arroz a cozer. Aloura a cebola no azeite com caril.'),
    ('Add the diced pumpkin, tomato and a splash of water; cook covered 15 minutes.', 'Junta a abóbora aos cubos, o tomate e um pouco de água; cozinha tapado 15 minutos.'),
    ('Add the chickpeas for 5 minutes. Serve with the rice.', 'Junta o grão por 5 minutos. Serve com o arroz.'))),
  m('salmon_teriyaki', 'Glazed salmon with rice and edamame', 'Salmão glaceado com arroz e edamame', 'm', 25, 0, 2, 'asian',
    [('salmon', 130), ('rice', 140), ('edamame', 80), ('honey', 8), ('cucumber', 60)], S(
    ('Start the rice. Boil the edamame 4 minutes.', 'Põe o arroz a cozer. Coze o edamame 4 minutos.'),
    ('Cook the salmon in a pan 4 minutes skin down, 2 on the other side.', 'Cozinha o salmão numa frigideira 4 minutos com a pele para baixo e 2 do outro lado.'),
    ('Add the honey with 1 tbsp soy sauce to the pan and spoon it over the salmon for 1 minute.', 'Junta o mel com 1 colher de sopa de molho de soja à frigideira e rega o salmão 1 minuto.'),
    ('Serve with the rice, edamame and cucumber.', 'Serve com o arroz, o edamame e o pepino.'))),
  m('shrimp_zucchini_keto', 'Garlic shrimp with courgette ribbons', 'Camarão com alho e fitas de curgete', 'm', 15, 0, 2, 'intl',
    [('shrimp', 160), ('zucchini', 250), ('butter', 10), ('garlic', 5), ('parm', 10)], S(
    ('Cut the courgette in thin ribbons with a peeler.', 'Corta a curgete em fitas finas com um descascador.'),
    ('Melt the butter with the garlic, add the shrimp and cook 2–3 minutes.', 'Derrete a manteiga com o alho, junta o camarão e cozinha 2–3 minutos.'),
    ('Add the courgette and toss 2 minutes. Finish with parmesan and lemon.', 'Junta a curgete e salteia 2 minutos. Termina com parmesão e limão.'))),
  m('burger_bowl_keto', 'Burger bowl with salad and cheese', 'Hambúrguer no prato com salada e queijo', 'm', 15, 0, 1, 'intl',
    [('leanbeef', 150), ('cheddar', 25), ('lettuce', 80), ('tomato', 80), ('cucumber', 60), ('oil', 8)], S(
    ('Shape the beef into a patty with salt and pepper.', 'Molda a carne num hambúrguer com sal e pimenta.'),
    ('Cook it in a hot pan 3–4 minutes a side; put the cheese on top for the last minute.', 'Cozinha numa frigideira quente 3–4 minutos de cada lado; põe o queijo por cima no último minuto.'),
    ('Serve on the salad dressed with the oil and vinegar (mustard is nice).', 'Serve sobre a salada temperada com o azeite e vinagre (mostarda fica bem).'))),
  m('cod_spinach_keto', 'Cod with spinach and butter', 'Bacalhau fresco com espinafres e manteiga', 'm', 20, 0, 1, 'intl',
    [('freshcod', 180), ('spinach', 150), ('butter', 12), ('garlic', 4)], S(
    ('Salt the cod and cook it in half the butter, 4 minutes a side.', 'Salga o bacalhau e cozinha-o em metade da manteiga, 4 minutos de cada lado.'),
    ('Take it out, add the rest of the butter and the garlic, and wilt the spinach 2 minutes.', 'Retira-o, junta o resto da manteiga e o alho e salteia os espinafres 2 minutos.'),
    ('Serve with lemon.', 'Serve com limão.'))),
  m('pork_beans_keto', 'Pork chop with green beans and mushrooms', 'Costeleta de porco com feijão-verde e cogumelos', 'm', 25, 0, 0, 'intl',
    [('porkchop', 170), ('gbeans', 120), ('mush', 80), ('oil', 8)], S(
    ('Boil the green beans 6 minutes.', 'Coze o feijão-verde 6 minutos.'),
    ('Season the chop and cook it in the oil 4–5 minutes a side; rest it.', 'Tempera a costeleta e cozinha-a no azeite 4–5 minutos de cada lado; deixa repousar.'),
    ('Fry the mushrooms in the same pan 4 minutes, add the beans and toss.', 'Salteia os cogumelos na mesma frigideira 4 minutos, junta o feijão e envolve.'))),
  m('turkey_cauli_keto', 'Turkey with cauliflower mash', 'Peru com puré de couve-flor', 'm', 25, 0, 0, 'intl',
    [('turkey', 160), ('cauli', 250), ('butter', 10), ('cheddar', 15)], S(
    ('Boil the cauliflower 10 minutes, drain well and mash with the butter, cheese and salt.', 'Coze a couve-flor 10 minutos, escorre bem e esmaga com a manteiga, o queijo e sal.'),
    ('Grill the seasoned turkey 4–5 minutes a side.', 'Grelha o peru temperado 4–5 minutos de cada lado.'),
    ('Serve together.', 'Serve junto.'))),
  m('sardine_salad_keto', 'Sardine and avocado salad', 'Salada de sardinha e abacate', 'm', 10, 0, 0, 'pt',
    [('sardines', 110), ('avocado', 70), ('lettuce', 80), ('cucumber', 60), ('tomato', 60)], S(
    ('Cut the lettuce, cucumber, tomato and avocado.', 'Corta a alface, o pepino, o tomate e o abacate.'),
    ('Add the sardines (with a little of their oil) and season with lemon, salt and pepper.', 'Junta as sardinhas (com um pouco do óleo) e tempera com limão, sal e pimenta.'))),
  m('lamb_greens_keto', 'Lamb with green beans and garlic yogurt', 'Borrego com feijão-verde e iogurte de alho', 'm', 25, 1, 2, 'med',
    [('lamb', 150), ('gbeans', 150), ('greek', 50), ('oil', 6)], S(
    ('Boil the green beans 6 minutes.', 'Coze o feijão-verde 6 minutos.'),
    ('Season the lamb with rosemary, garlic and salt and cook in the oil 4 minutes a side; rest 3 minutes.', 'Tempera o borrego com alecrim, alho e sal e cozinha no azeite 4 minutos de cada lado; repousa 3 minutos.'),
    ('Mix the yogurt with crushed garlic and salt and serve on the side.', 'Mistura o iogurte com alho esmagado e sal e serve ao lado.'))),
  m('chicken_pesto_keto', 'Chicken with courgette and mozzarella', 'Frango com curgete e mozzarella', 'm', 25, 0, 1, 'med',
    [('chicken', 150), ('zucchini', 200), ('tomato', 60), ('mozz', 40), ('oil', 10)], S(
    ('Cook the seasoned chicken in the oil 5–6 minutes a side.', 'Cozinha o frango temperado no azeite 5–6 minutos de cada lado.'),
    ('Add the sliced courgette and tomato around it and cook 5 minutes.', 'Junta a curgete às rodelas e o tomate à volta e cozinha 5 minutos.'),
    ('Put the mozzarella on the chicken, cover 2 minutes to melt. Add basil.', 'Põe a mozzarella sobre o frango e tapa 2 minutos para derreter. Junta manjericão.'))),
  m('burrito_bowl', 'Burrito bowl with chicken, beans and rice', 'Taça burrito com frango, feijão e arroz', 'm', 25, 0, 1, 'mex',
    [('chicken', 120), ('blackbeans', 100), ('rice', 130), ('corn', 50), ('tomato', 80), ('lettuce', 40), ('greek0', 30)], S(
    ('Start the rice.', 'Põe o arroz a cozer.'),
    ('Cook the chicken strips with cumin, paprika and salt, 6–7 minutes.', 'Cozinha o frango às tiras com cominhos, colorau e sal, 6–7 minutos.'),
    ('Warm the beans and corn. Chop the tomato and lettuce.', 'Aquece o feijão e o milho. Pica o tomate e a alface.'),
    ('Build the bowl and top with the yogurt and lime.', 'Monta a taça e põe o iogurte e lima por cima.'))),
  m('bean_tacos', 'Black bean tacos with avocado', 'Tacos de feijão preto com abacate', 'm', 15, 0, 0, 'mex',
    [('blackbeans', 150), ('tortilla', 70), ('avocado', 50), ('tomato', 80), ('onion', 20), ('cabbage', 50)], S(
    ('Warm the beans with cumin and salt, mashing them a little.', 'Aquece o feijão com cominhos e sal, esmagando um pouco.'),
    ('Chop the tomato and onion; slice the cabbage thin; mash the avocado with lime.', 'Pica o tomate e a cebola; corta a couve fina; esmaga o abacate com lima.'),
    ('Warm the small tortillas and fill them.', 'Aquece as tortilhas pequenas e recheia.'))),
  m('quesadilla', 'Chicken and pepper quesadilla with salad', 'Quesadilla de frango e pimento com salada', 'm', 15, 0, 1, 'mex',
    [('tortilla', 90), ('chicken', 90), ('cheddar', 30), ('redpep', 60), ('lettuce', 60), ('tomato', 60)], S(
    ('Cook the chicken strips and pepper with cumin and salt, 6 minutes.', 'Cozinha o frango às tiras e o pimento com cominhos e sal, 6 minutos.'),
    ('Fill a tortilla with them and the cheese, cover with another tortilla.', 'Recheia uma tortilha com isso e o queijo e tapa com outra tortilha.'),
    ('Toast it in a dry pan 2 minutes a side and cut in wedges. Serve with the salad.', 'Tosta numa frigideira sem gordura 2 minutos de cada lado e corta em triângulos. Serve com a salada.'))),
  m('huevos_rancheros', 'Eggs with beans and tomato salsa', 'Ovos com feijão e molho de tomate', 'm', 20, 0, 0, 'mex',
    [('egg', 100), ('blackbeans', 120), ('tomato', 150), ('onion', 30), ('tortilla', 45), ('oil', 5)], S(
    ('Cook the chopped onion and tomato in the oil with chilli and salt, 8 minutes.', 'Cozinha a cebola e o tomate picados no azeite com piri-piri e sal, 8 minutos.'),
    ('Warm the beans. Fry the eggs.', 'Aquece o feijão. Estrela os ovos.'),
    ('Put the beans and eggs on a warm tortilla and spoon the salsa over.', 'Põe o feijão e os ovos sobre uma tortilha quente e deita o molho por cima.'))),
  m('chili_sin_carne', 'Bean and lentil chilli with rice', 'Chili de feijão e lentilhas com arroz', 'm', 35, 0, 0, 'mex',
    [('redbeans', 130), ('lentils', 100), ('tomato', 150), ('redpep', 80), ('onion', 50), ('oil', 7), ('rice', 120)], S(
    ('Soften the onion and pepper in the oil, add cumin, paprika and chilli.', 'Aloura a cebola e o pimento no azeite, junta cominhos, colorau e piri-piri.'),
    ('Add the tomato, beans and lentils and simmer 20 minutes.', 'Junta o tomate, o feijão e as lentilhas e deixa apurar 20 minutos.'),
    ('Serve with the rice and lime.', 'Serve com o arroz e lima.'))),
  m('stuffed_peppers', 'Peppers stuffed with rice, beans and cheese', 'Pimentos recheados com arroz, feijão e queijo', 'm', 45, 1, 0, 'mex',
    [('redpep', 200), ('rice', 100), ('blackbeans', 100), ('tomato', 80), ('cheddar', 25)], S(
    ('Heat the oven to 190 °C. Halve the peppers and take out the seeds.', 'Aquece o forno a 190 °C. Corta os pimentos ao meio e tira as sementes.'),
    ('Mix the cooked rice, beans, chopped tomato, cumin and salt; fill the peppers.', 'Mistura o arroz cozido, o feijão, o tomate picado, cominhos e sal; recheia os pimentos.'),
    ('Top with the cheese and bake 30 minutes.', 'Cobre com o queijo e leva ao forno 30 minutos.'))),
  m('chicken_soup', 'Chicken and vegetable soup with pasta', 'Canja de galinha com legumes', 'm', 35, 0, 0, 'pt',
    [('chicken', 110), ('pasta', 60), ('carrot', 80), ('onion', 40), ('celery', 40), ('wmbread', 30)], S(
    ('Put the chicken, onion, carrot and celery in 700 ml water with salt and a bay leaf; simmer 20 minutes.', 'Põe o frango, a cebola, a cenoura e o aipo em 700 ml de água com sal e louro; deixa cozer 20 minutos.'),
    ('Take out the chicken and shred it.', 'Retira o frango e desfia-o.'),
    ('Cook the small pasta in the broth 8 minutes, add the chicken back and mint. Serve with the bread.', 'Coze a massinha no caldo 8 minutos, volta a juntar o frango e hortelã. Serve com o pão.'))),
  m('sausage_veg_tray', 'Sausages with roasted vegetables', 'Salsichas com legumes assados', 'm', 35, 0, 0, 'intl',
    [('sausage', 100), ('potato', 150), ('redpep', 80), ('onion', 60), ('zucchini', 100), ('oil', 5)], S(
    ('Heat the oven to 200 °C. Cut the potato and vegetables in chunks and toss with the oil, salt and herbs.', 'Aquece o forno a 200 °C. Corta a batata e os legumes em pedaços e envolve no azeite, sal e ervas.'),
    ('Put the sausages on top and roast 30 minutes, turning once.', 'Põe as salsichas por cima e assa 30 minutos, virando uma vez.'))),
  m('pasta_lentil_bolognese', 'Lentil bolognese with pasta', 'Massa à bolonhesa de lentilhas', 'm', 30, 0, 0, 'med',
    [('lentils', 160), ('wwpasta', 170), ('tomato', 180), ('carrot', 50), ('onion', 40), ('oil', 8)], S(
    ('Soften the chopped onion and carrot in the oil 6 minutes.', 'Aloura a cebola e a cenoura picadas no azeite 6 minutos.'),
    ('Add the tomato, lentils, oregano and salt and simmer 15 minutes.', 'Junta o tomate, as lentilhas, orégãos e sal e deixa apurar 15 minutos.'),
    ('Cook the pasta and mix.', 'Coze a massa e mistura.'))),
  m('white_bean_pasta', 'Pasta with white beans, tomato and spinach', 'Massa com feijão branco, tomate e espinafres', 'm', 20, 0, 0, 'med',
    [('pasta', 150), ('whitebeans', 120), ('tomato', 150), ('spinach', 60), ('oil', 8)], S(
    ('Cook the pasta.', 'Coze a massa.'),
    ('Warm the oil with garlic and chilli, add the tomato for 5 minutes, then the beans and spinach.', 'Aquece o azeite com alho e piri-piri, junta o tomate 5 minutos e depois o feijão e os espinafres.'),
    ('Mix with the pasta.', 'Mistura com a massa.'))),
  m('tofu_buddha_bowl', 'Tofu and quinoa bowl with vegetables', 'Taça de tofu e quinoa com legumes', 'm', 25, 0, 1, 'intl',
    [('tofu', 130), ('quinoa', 120), ('carrot', 60), ('cabbage', 60), ('edamame', 60), ('hummus', 30)], S(
    ('Cook the quinoa 15 minutes. Boil the edamame 4 minutes.', 'Coze a quinoa 15 minutos. Coze o edamame 4 minutos.'),
    ('Brown the cubed tofu in a hot pan with soy sauce.', 'Aloura o tofu aos cubos numa frigideira quente com molho de soja.'),
    ('Grate the carrot and slice the cabbage thinly; build the bowl and add the hummus.', 'Rala a cenoura e corta a couve fina; monta a taça e junta o húmus.'))),
  m('chickpea_spinach_stew', 'Chickpea and spinach stew with bread', 'Estufado de grão e espinafres com pão', 'm', 20, 0, 0, 'med',
    [('chickpeas', 200), ('spinach', 120), ('tomato', 120), ('onion', 40), ('oil', 8), ('wmbread', 40)], S(
    ('Soften the onion and garlic in the oil with cumin and paprika.', 'Aloura a cebola e o alho no azeite com cominhos e colorau.'),
    ('Add the tomato and chickpeas and simmer 10 minutes.', 'Junta o tomate e o grão e deixa apurar 10 minutos.'),
    ('Stir in the spinach until wilted. Serve with the bread.', 'Junta os espinafres até murcharem. Serve com o pão.'))),
  m('veg_soup_egg', 'Vegetable soup with a boiled egg and toast', 'Sopa de legumes com ovo cozido e torrada', 'm', 30, 0, 0, 'pt',
    [('pumpkin', 120), ('carrot', 70), ('zucchini', 80), ('onion', 40), ('potato', 80), ('oil', 7), ('boiledegg', 50), ('wmbread', 40)], S(
    ('Boil the chopped vegetables in salted water 20 minutes and blend.', 'Coze os legumes cortados em água com sal 20 minutos e tritura.'),
    ('Boil the egg 9 minutes.', 'Coze o ovo 9 minutos.'),
    ('Add the olive oil to the soup; serve with the egg and toast.', 'Junta o azeite à sopa; serve com o ovo e a torrada.'))),
  m('tuna_potato_salad', 'Tuna, potato and green bean salad', 'Salada de atum, batata e feijão-verde', 'm', 20, 0, 0, 'med',
    [('tuna', 100), ('potato', 180), ('gbeans', 100), ('boiledegg', 50), ('onion', 20), ('oil', 10)], S(
    ('Boil the potatoes 15 minutes, with the egg; add the green beans for the last 6.', 'Coze as batatas 15 minutos com o ovo; junta o feijão-verde nos últimos 6.'),
    ('Cool a little, then mix with the tuna, onion, oil, vinegar and salt.', 'Deixa arrefecer um pouco e mistura com o atum, a cebola, o azeite, vinagre e sal.'))),
  m('chicken_wrap_hummus', 'Chicken, hummus and salad wrap', 'Wrap de frango, húmus e salada', 'm', 15, 0, 1, 'med',
    [('chicken', 110), ('tortilla', 60), ('hummus', 40), ('lettuce', 40), ('cucumber', 50), ('tomato', 50)], S(
    ('Grill the seasoned chicken 5 minutes a side and slice.', 'Grelha o frango temperado 5 minutos de cada lado e corta.'),
    ('Spread the hummus on the tortilla, add the salad and chicken, roll up.', 'Barra o húmus na tortilha, junta a salada e o frango e enrola.'))),
  m('salmon_quinoa', 'Salmon with quinoa and broccoli', 'Salmão com quinoa e brócolos', 'm', 25, 0, 2, 'intl',
    [('salmon', 130), ('quinoa', 130), ('broccoli', 150), ('oil', 4)], S(
    ('Cook the quinoa 15 minutes.', 'Coze a quinoa 15 minutos.'),
    ('Steam the broccoli 5 minutes.', 'Coze os brócolos a vapor 5 minutos.'),
    ('Cook the salmon in the oil 4 minutes skin down, 2 on the other side. Serve with lemon.', 'Cozinha o salmão no azeite 4 minutos com a pele para baixo e 2 do outro lado. Serve com limão.'))),
  m('turkey_sweetpot', 'Turkey with sweet potato and Brussels sprouts', 'Peru com batata-doce e couves-de-bruxelas', 'm', 35, 0, 0, 'intl',
    [('turkey', 140), ('sweetpot', 170), ('bsprouts', 120), ('oil', 8)], S(
    ('Roast the sweet potato cubes and halved sprouts with the oil at 200 °C for 25 minutes.', 'Assa a batata-doce aos cubos e as couves cortadas ao meio com o azeite a 200 °C, 25 minutos.'),
    ('Grill the seasoned turkey 4–5 minutes a side.', 'Grelha o peru temperado 4–5 minutos de cada lado.'),
    ('Serve together.', 'Serve junto.'))),
  m('beef_broccoli_rice', 'Beef and broccoli with rice', 'Carne de vaca com brócolos e arroz', 'm', 20, 1, 1, 'asian',
    [('steak', 120), ('broccoli', 150), ('rice', 140), ('onion', 30), ('oil', 7)], S(
    ('Start the rice. Slice the beef thin.', 'Põe o arroz a cozer. Corta a carne em tiras finas.'),
    ('Stir-fry the beef in the hot oil 2 minutes and set aside.', 'Salteia a carne no azeite bem quente 2 minutos e reserva.'),
    ('Stir-fry the broccoli and onion 4 minutes with a splash of water, add the beef, soy sauce and ginger.', 'Salteia os brócolos e a cebola 4 minutos com um pouco de água, junta a carne, molho de soja e gengibre.'),
    ('Serve with the rice.', 'Serve com o arroz.'))),

  # ---------------- Snacks ----------------
  m('apple_almonds', 'Apple and almonds', 'Maçã e amêndoas', 's', 1, 0, 0, 'intl', [('apple', 150), ('almonds', 20)], S(
    ('Wash the apple and have it with the almonds.', 'Lava a maçã e come-a com as amêndoas.'),)),
  m('greek_honey', 'Greek yogurt with honey', 'Iogurte grego com mel', 's', 1, 0, 0, 'med', [('greek0', 170), ('honey', 10)], S(
    ('Drizzle the honey over the yogurt.', 'Deita o mel sobre o iogurte.'),)),
  m('carrots_hummus', 'Carrot sticks with hummus', 'Palitos de cenoura com húmus', 's', 3, 0, 0, 'med', [('carrot', 120), ('hummus', 50)], S(
    ('Peel the carrots and cut them in sticks; dip in the hummus.', 'Descasca as cenouras e corta em palitos; molha no húmus.'),)),
  m('ricecakes_pb', 'Rice cakes with peanut butter', 'Bolachas de arroz com manteiga de amendoim', 's', 2, 0, 0, 'intl', [('ricecakes', 20), ('pb', 15)], S(
    ('Spread the peanut butter on the rice cakes.', 'Barra a manteiga de amendoim nas bolachas de arroz.'),)),
  m('banana_snack', 'Banana and walnuts', 'Banana e nozes', 's', 1, 0, 0, 'intl', [('banana', 120), ('walnuts', 15)], S(
    ('Have the banana with the walnuts.', 'Come a banana com as nozes.'),)),
  m('edamame_snack', 'Edamame', 'Edamame', 's', 5, 0, 1, 'asian', [('edamame', 150)], S(
    ('Boil the edamame 4 minutes, drain and sprinkle with salt.', 'Coze o edamame 4 minutos, escorre e polvilha com sal.'),)),
  m('cheese_cucumber_keto', 'Cheese with cucumber', 'Queijo com pepino', 's', 2, 0, 0, 'intl', [('cheddar', 30), ('cucumber', 120)], S(
    ('Slice the cucumber and cheese and eat them together.', 'Corta o pepino e o queijo e come-os juntos.'),)),
  m('eggs_snack_keto', 'Two boiled eggs', 'Dois ovos cozidos', 's', 10, 0, 0, 'intl', [('boiledegg', 100)], S(
    ('Boil the eggs 9 minutes, cool in cold water and peel. Salt and pepper.', 'Coze os ovos 9 minutos, arrefece em água fria e descasca. Sal e pimenta.'),)),
  m('cottage_snack', 'Cottage cheese with strawberries', 'Requeijão com morangos', 's', 2, 0, 0, 'intl', [('cottage', 150), ('strawb', 100)], S(
    ('Cut the strawberries over the cottage cheese.', 'Corta os morangos sobre o requeijão.'),)),
  m('choc_nuts', 'Dark chocolate and cashews', 'Chocolate negro e cajus', 's', 1, 0, 1, 'intl', [('darkchoc', 20), ('cashews', 15)], S(
    ('Two squares of dark chocolate with the cashews.', 'Dois quadrados de chocolate negro com os cajus.'),)),
  m('orange_snack', 'Orange and a few almonds', 'Laranja e umas amêndoas', 's', 1, 0, 0, 'intl', [('orange', 150), ('almonds', 10)], S(
    ('Peel the orange and have it with the almonds.', 'Descasca a laranja e come-a com as amêndoas.'),)),
  m('pear_cheese', 'Pear with fresh cheese', 'Pera com queijo fresco', 's', 2, 0, 0, 'pt', [('pear', 150), ('freshch', 50)], S(
    ('Slice the pear and the fresh cheese.', 'Corta a pera e o queijo fresco às fatias.'),)),
  m('popcorn_snack', 'Homemade popcorn', 'Pipocas caseiras', 's', 5, 0, 0, 'intl', [('popcorn', 25)], S(
    ('Pop the corn in a covered pot with a few drops of oil (or air-popped), shaking. Salt lightly.', 'Faz as pipocas num tacho tapado com umas gotas de azeite, a abanar. Pouco sal.'),)),
  m('yogurt_seeds', 'Yogurt with flax and blueberries', 'Iogurte com linhaça e mirtilos', 's', 2, 0, 0, 'intl', [('yogurt', 125), ('flax', 10), ('blueb', 60)], S(
    ('Stir the ground flax into the yogurt and top with blueberries.', 'Mistura a linhaça moída no iogurte e cobre com os mirtilos.'),)),
  m('pistachio_tangerine', 'Pistachios and a tangerine', 'Pistácios e uma tangerina', 's', 1, 0, 1, 'intl', [('pistachios', 20), ('tangerine', 100)], S(
    ('Have the pistachios with the tangerine.', 'Come os pistácios com a tangerina.'),)),
  m('crackers_cheese', 'Crackers with cheese and tomato', 'Tostas com queijo e tomate', 's', 3, 0, 0, 'intl', [('crackers', 25), ('slicedch', 20), ('tomato', 60)], S(
    ('Top the crackers with the cheese and tomato slices.', 'Põe o queijo e o tomate às rodelas sobre as tostas.'),)),
  m('protein_shake', 'Protein shake with milk and banana', 'Batido de proteína com leite e banana', 's', 2, 0, 1, 'intl', [('whey', 25), ('milk', 250), ('banana', 80)], S(
    ('Blend or shake the protein with the milk and banana.', 'Tritura ou agita a proteína com o leite e a banana.'),)),
  m('celery_pb', 'Celery with peanut butter', 'Aipo com manteiga de amendoim', 's', 2, 0, 0, 'intl', [('celery', 100), ('pb', 15)], S(
    ('Cut the celery in sticks and fill with the peanut butter.', 'Corta o aipo em palitos e recheia com a manteiga de amendoim.'),)),
  m('dates_walnuts', 'Dates and walnuts', 'Tâmaras e nozes', 's', 1, 0, 1, 'med', [('dates', 30), ('walnuts', 15)], S(
    ('Have two or three dates with the walnuts.', 'Come duas ou três tâmaras com as nozes.'),)),
  m('melon_ham', 'Melon with ham', 'Melão com presunto', 's', 3, 0, 1, 'pt', [('melon', 200), ('ham', 30)], S(
    ('Cut the melon in slices and wrap with the ham.', 'Corta o melão às fatias e enrola com o presunto.'),)),

  # ---------------- more (1.42) ----------------
  m('vegan_toast_tomato', 'Toast with avocado, tomato and seeds', 'Torrada com abacate, tomate e sementes', 'b', 5, 0, 1, 'intl',
    [('wmbread', 70), ('avocado', 60), ('tomato', 100), ('sunseeds', 10)], S(
    ('Toast the bread and mash the avocado on it with salt and lemon.', 'Torra o pão e esmaga o abacate por cima com sal e limão.'),
    ('Top with tomato slices and the seeds.', 'Cobre com rodelas de tomate e as sementes.'))),
  m('hummus_toast', 'Hummus toast with cucumber', 'Torrada com húmus e pepino', 'b', 3, 0, 0, 'med',
    [('wmbread', 70), ('hummus', 50), ('cucumber', 80), ('orange', 130)], S(
    ('Toast the bread and spread the hummus.', 'Torra o pão e barra com o húmus.'),
    ('Top with cucumber slices; have the orange on the side.', 'Cobre com pepino às rodelas; come a laranja a acompanhar.'))),
  m('pb_oats_vegan', 'Oats with soy drink, peanut butter and apple', 'Aveia com bebida de soja, manteiga de amendoim e maçã', 'b', 5, 0, 0, 'intl',
    [('oats', 50), ('soydrink', 250), ('pb', 15), ('apple', 100)], S(
    ('Cook the oats in the soy drink 3–4 minutes.', 'Coze a aveia na bebida de soja 3–4 minutos.'),
    ('Stir in the peanut butter and top with diced apple and cinnamon.', 'Junta a manteiga de amendoim e cobre com maçã aos cubos e canela.'))),
  m('ham_cheese_omelette_keto', 'Ham and cheese omelette', 'Omelete de fiambre e queijo', 'b', 8, 0, 0, 'intl',
    [('egg', 150), ('ham', 40), ('slicedch', 20), ('butter', 5)], S(
    ('Beat the eggs with a little salt.', 'Bate os ovos com um pouco de sal.'),
    ('Melt the butter, pour in the eggs, add the chopped ham and cheese when the edges set, fold and cook 1 minute.', 'Derrete a manteiga, deita os ovos, junta o fiambre picado e o queijo quando as bordas prenderem, dobra e cozinha 1 minuto.'))),
  m('greek_nuts_keto', 'Full-fat Greek yogurt with walnuts and raspberries', 'Iogurte grego com nozes e framboesas', 'b', 2, 0, 1, 'med',
    [('greek', 170), ('walnuts', 20), ('rasp', 40)], S(
    ('Top the yogurt with the walnuts and raspberries.', 'Cobre o iogurte com as nozes e as framboesas.'),)),
  m('egg_potato_hash', 'Egg and potato hash with peppers', 'Batata salteada com pimento e ovo', 'b', 20, 0, 0, 'intl',
    [('potato', 150), ('redpep', 60), ('onion', 30), ('egg', 100), ('oil', 7)], S(
    ('Dice the boiled potatoes, pepper and onion and fry them in the oil until golden, 10 minutes.', 'Corta a batata cozida, o pimento e a cebola aos cubos e aloura no azeite 10 minutos.'),
    ('Make two hollows, crack in the eggs, cover and cook 4 minutes.', 'Faz duas covas, parte os ovos, tapa e cozinha 4 minutos.'))),
  m('tuna_med_salad', 'Mediterranean tuna salad with white beans', 'Salada mediterrânica de atum com feijão branco', 'm', 10, 0, 0, 'med',
    [('tuna', 120), ('whitebeans', 120), ('tomato', 120), ('cucumber', 80), ('onion', 20), ('lemon', 10), ('oil', 10)], S(
    ('Rinse the beans and drain the tuna.', 'Passa o feijão por água e escorre o atum.'),
    ('Chop the tomato, cucumber and onion.', 'Pica o tomate, o pepino e a cebola.'),
    ('Mix with lemon juice, oil, salt, pepper and parsley (capers are nice).', 'Mistura com sumo de limão, azeite, sal, pimenta e salsa (alcaparras ficam bem).'))),
  m('greek_chicken_bowl', 'Greek chicken rice bowl with yogurt sauce', 'Taça grega de frango e arroz com molho de iogurte', 'm', 25, 0, 1, 'med',
    [('chicken', 130), ('rice', 130), ('chickpeas', 60), ('cucumber', 80), ('tomato', 80), ('greek0', 50), ('oil', 5)], S(
    ('Start the rice. Season the chicken with oregano, lemon, garlic and salt.', 'Põe o arroz a cozer. Tempera o frango com orégãos, limão, alho e sal.'),
    ('Grill the chicken 5–6 minutes a side and slice.', 'Grelha o frango 5–6 minutos de cada lado e corta.'),
    ('Mix the yogurt with grated cucumber, garlic and salt.', 'Mistura o iogurte com pepino ralado, alho e sal.'),
    ('Build the bowl: rice, chicken, chickpeas, tomato, cucumber and the sauce.', 'Monta a taça: arroz, frango, grão, tomate, pepino e o molho.'))),
  m('chicken_bean_soup', 'Chicken, white bean and pasta soup', 'Sopa de frango, feijão branco e massinha', 'm', 30, 0, 0, 'med',
    [('chicken', 100), ('whitebeans', 100), ('pasta', 60), ('carrot', 60), ('spinach', 50), ('onion', 40), ('oil', 6)], S(
    ('Soften the onion and carrot in the oil 5 minutes; add the diced chicken for 3 minutes.', 'Aloura a cebola e a cenoura no azeite 5 minutos; junta o frango aos cubos 3 minutos.'),
    ('Add 700 ml water, salt and herbs and simmer 10 minutes.', 'Junta 700 ml de água, sal e ervas e deixa cozer 10 minutos.'),
    ('Add the small pasta and beans for 8 minutes, then the spinach. Finish with lemon.', 'Junta a massinha e o feijão 8 minutos, depois os espinafres. Termina com limão.'))),
  m('chicken_meatballs', 'Chicken meatballs in tomato sauce with pasta', 'Almôndegas de frango em tomate com massa', 'm', 35, 1, 0, 'med',
    [('chicken', 130), ('egg', 25), ('oats', 15), ('tomato', 200), ('wwpasta', 150), ('oil', 6)], S(
    ('Chop the chicken finely (or use mince) and mix with the egg, oats, garlic, salt and parsley; roll into balls.', 'Pica o frango (ou usa picado) e mistura com o ovo, a aveia, alho, sal e salsa; faz bolinhas.'),
    ('Brown them in the oil, add the chopped tomato and simmer covered 15 minutes.', 'Aloura-as no azeite, junta o tomate picado e deixa cozer tapado 15 minutos.'),
    ('Cook the pasta and serve with the meatballs.', 'Coze a massa e serve com as almôndegas.'))),
  m('turkey_meatballs_veg', 'Turkey meatballs with roasted vegetables', 'Almôndegas de peru com legumes assados', 'm', 35, 1, 0, 'intl',
    [('turkey', 140), ('egg', 25), ('zucchini', 120), ('redpep', 80), ('potato', 150), ('oil', 7)], S(
    ('Heat the oven to 200 °C. Cut the vegetables and potato in chunks, toss in oil and salt and roast 30 minutes.', 'Aquece o forno a 200 °C. Corta os legumes e a batata em pedaços, envolve em azeite e sal e assa 30 minutos.'),
    ('Mix the minced turkey with the egg, garlic, salt and herbs and roll into balls.', 'Mistura o peru picado com o ovo, alho, sal e ervas e faz bolinhas.'),
    ('Add them to the tray for the last 15 minutes.', 'Junta-as ao tabuleiro nos últimos 15 minutos.'))),
  m('shrimp_tomato_pasta', 'Spicy shrimp and tomato pasta', 'Massa com camarão e tomate picante', 'm', 20, 0, 2, 'med',
    [('shrimp', 130), ('pasta', 170), ('tomato', 180), ('garlic', 5), ('oil', 8)], S(
    ('Cook the pasta.', 'Coze a massa.'),
    ('Warm the oil with garlic and chilli, add the tomato and cook 8 minutes.', 'Aquece o azeite com alho e piri-piri, junta o tomate e cozinha 8 minutos.'),
    ('Add the shrimp for 3 minutes, then the pasta and parsley.', 'Junta o camarão 3 minutos, depois a massa e salsa.'))),
  m('greek_chicken_tray', 'Greek chicken traybake with potatoes and peppers', 'Frango à grega no tabuleiro com batata e pimento', 'm', 45, 0, 0, 'med',
    [('thigh', 160), ('potato', 200), ('redpep', 80), ('onion', 50), ('lemon', 10), ('oil', 8)], S(
    ('Heat the oven to 200 °C. Cut the potatoes in wedges and the pepper and onion in chunks.', 'Aquece o forno a 200 °C. Corta as batatas em gomos e o pimento e a cebola em pedaços.'),
    ('Toss everything with the chicken, oil, lemon, oregano, garlic and salt.', 'Envolve tudo com o frango, azeite, limão, orégãos, alho e sal.'),
    ('Roast 40 minutes, turning once.', 'Assa 40 minutos, virando uma vez.'))),
  m('salmon_tray', 'Sheet-pan salmon with broccoli and potatoes', 'Salmão no tabuleiro com brócolos e batata', 'm', 35, 0, 2, 'intl',
    [('salmon', 130), ('broccoli', 150), ('potato', 180), ('oil', 6), ('lemon', 10)], S(
    ('Heat the oven to 200 °C. Roast the potato chunks with the oil and salt 20 minutes.', 'Aquece o forno a 200 °C. Assa a batata aos pedaços com o azeite e sal 20 minutos.'),
    ('Add the broccoli and salmon with lemon and salt; roast 12–15 minutes more.', 'Junta os brócolos e o salmão com limão e sal; assa mais 12–15 minutos.'))),
  m('chickpea_patties', 'Chickpea patties with salad and yogurt', 'Pataniscas de grão com salada e iogurte', 'm', 30, 1, 0, 'med',
    [('chickpeas', 180), ('oats', 25), ('onion', 30), ('lettuce', 60), ('tomato', 100), ('greek0', 50), ('oil', 10)], S(
    ('Mash the chickpeas with the oats, chopped onion, garlic, cumin, parsley and salt.', 'Esmaga o grão com a aveia, a cebola picada, alho, cominhos, salsa e sal.'),
    ('Shape 4 patties and fry them in the oil 3–4 minutes a side.', 'Faz 4 pataniscas e frita-as no azeite 3–4 minutos de cada lado.'),
    ('Serve with the salad and the yogurt with lemon.', 'Serve com a salada e o iogurte com limão.'))),
  m('noodle_edamame_bowl', 'Noodle bowl with edamame and vegetables', 'Taça de massa com edamame e legumes', 'm', 20, 0, 1, 'asian',
    [('pasta', 150), ('edamame', 100), ('carrot', 60), ('cabbage', 60), ('cucumber', 60), ('pb', 10)], S(
    ('Cook the noodles (or spaghetti) and rinse in cold water. Boil the edamame 4 minutes.', 'Coze a massa (noodles ou esparguete) e passa por água fria. Coze o edamame 4 minutos.'),
    ('Cut the carrot, cabbage and cucumber in thin strips.', 'Corta a cenoura, a couve e o pepino em tiras finas.'),
    ('Whisk the peanut butter with soy sauce, lime and water; toss everything.', 'Mistura a manteiga de amendoim com molho de soja, lima e água; envolve tudo.'))),
  m('lentil_salad', 'Lentil salad with feta and peppers', 'Salada de lentilhas com feta e pimento', 'm', 15, 0, 0, 'med',
    [('lentils', 180), ('redpep', 80), ('cucumber', 60), ('onion', 20), ('feta', 40), ('oil', 10)], S(
    ('Use cooked lentils (or boil 60 g dry ones 20 minutes and cool).', 'Usa lentilhas cozidas (ou coze 60 g secas 20 minutos e arrefece).'),
    ('Dice the pepper, cucumber and onion.', 'Corta o pimento, o pepino e a cebola aos cubos.'),
    ('Mix with the oil, vinegar, salt and crumbled feta.', 'Mistura com o azeite, vinagre, sal e o feta esfarelado.'))),
  m('pork_stirfry', 'Pork stir-fry with peppers and rice', 'Salteado de porco com pimentos e arroz', 'm', 20, 0, 0, 'asian',
    [('pork', 130), ('redpep', 80), ('greenpep', 60), ('onion', 40), ('rice', 140), ('oil', 7)], S(
    ('Start the rice. Slice the pork, peppers and onion in strips.', 'Põe o arroz a cozer. Corta o porco, os pimentos e a cebola em tiras.'),
    ('Stir-fry the pork in hot oil 3 minutes, add the vegetables for 4 minutes.', 'Salteia o porco no azeite quente 3 minutos e junta os legumes 4 minutos.'),
    ('Add soy sauce, garlic and ginger. Serve with the rice.', 'Junta molho de soja, alho e gengibre. Serve com o arroz.'))),
  m('cod_tomato', 'Cod in tomato sauce with rice', 'Bacalhau fresco com molho de tomate e arroz', 'm', 25, 0, 1, 'pt',
    [('freshcod', 160), ('tomato', 180), ('onion', 40), ('redpep', 50), ('rice', 130), ('oil', 7)], S(
    ('Start the rice. Soften the onion and pepper in the oil 5 minutes.', 'Põe o arroz a cozer. Aloura a cebola e o pimento no azeite 5 minutos.'),
    ('Add the tomato, a bay leaf and salt and cook 8 minutes.', 'Junta o tomate, uma folha de louro e sal e cozinha 8 minutos.'),
    ('Lay the cod in the sauce, cover and cook 8 minutes. Add coriander.', 'Põe o bacalhau no molho, tapa e cozinha 8 minutos. Junta coentros.'))),
  m('arroz_atum', 'Tuna rice with peas and carrot', 'Arroz de atum com ervilhas e cenoura', 'm', 25, 0, 0, 'pt',
    [('tuna', 110), ('rice', 160), ('peas', 60), ('carrot', 60), ('onion', 40), ('tomato', 60), ('oil', 7)], S(
    ('Soften the onion, carrot and tomato in the oil 5 minutes.', 'Aloura a cebola, a cenoura e o tomate no azeite 5 minutos.'),
    ('Add the rice (about 60 g dry) and twice its volume of hot water; cook 15 minutes, the peas for the last 5.', 'Junta o arroz (cerca de 60 g em cru) e o dobro do volume de água quente; coze 15 minutos, as ervilhas nos últimos 5.'),
    ('Stir in the drained tuna and parsley.', 'Junta o atum escorrido e salsa.'))),
  m('jardineira', 'Beef stew with potatoes, carrots and peas', 'Jardineira de vaca', 'm', 60, 1, 1, 'pt',
    [('leanbeef', 140), ('potato', 180), ('carrot', 80), ('peas', 60), ('onion', 50), ('tomato', 60), ('oil', 7)], S(
    ('Brown the beef cubes in the oil with salt.', 'Aloura a carne aos cubos no azeite com sal.'),
    ('Add the onion, garlic, tomato, bay leaf and paprika and cook 5 minutes; add 400 ml water and simmer covered 35 minutes.', 'Junta a cebola, alho, tomate, louro e colorau e cozinha 5 minutos; junta 400 ml de água e deixa estufar tapado 35 minutos.'),
    ('Add the potato and carrot chunks for 15 minutes and the peas for the last 5.', 'Junta a batata e a cenoura aos pedaços 15 minutos e as ervilhas nos últimos 5.'))),
  m('pescada_ervilhas', 'Hake with peas and egg (Portuguese style)', 'Pescada com ervilhas e ovo', 'm', 25, 0, 1, 'pt',
    [('hake', 160), ('peas', 120), ('egg', 50), ('onion', 40), ('potato', 120), ('oil', 7)], S(
    ('Soften the onion in the oil, add the peas and a splash of water and cook 5 minutes.', 'Aloura a cebola no azeite, junta as ervilhas e um pouco de água e cozinha 5 minutos.'),
    ('Lay the hake on top, cover and cook 7 minutes.', 'Põe a pescada por cima, tapa e cozinha 7 minutos.'),
    ('Crack the egg in, cover 4 minutes more. Serve with boiled potatoes.', 'Parte o ovo lá dentro e tapa mais 4 minutos. Serve com batata cozida.'))),
  m('salmon_lentils', 'Salmon with warm lentils and spinach', 'Salmão com lentilhas e espinafres', 'm', 20, 0, 2, 'intl',
    [('salmon', 120), ('lentils', 150), ('spinach', 80), ('onion', 30), ('oil', 5)], S(
    ('Warm the cooked lentils with the onion softened in the oil; add the spinach to wilt.', 'Aquece as lentilhas cozidas com a cebola alourada no azeite; junta os espinafres para murcharem.'),
    ('Cook the salmon 4 minutes skin down, 2 on the other side.', 'Cozinha o salmão 4 minutos com a pele para baixo e 2 do outro lado.'),
    ('Serve on the lentils with lemon and mustard.', 'Serve sobre as lentilhas com limão e mostarda.'))),
  m('chicken_curry', 'Chicken curry with rice', 'Caril de frango com arroz', 'm', 30, 0, 0, 'asian',
    [('chicken', 140), ('onion', 50), ('tomato', 120), ('yogurt', 60), ('spinach', 50), ('rice', 140), ('oil', 7)], S(
    ('Start the rice. Soften the onion in the oil with garlic, ginger and 1–2 tsp curry powder.', 'Põe o arroz a cozer. Aloura a cebola no azeite com alho, gengibre e 1–2 colheres de chá de caril.'),
    ('Add the chicken pieces for 5 minutes, then the tomato; simmer 12 minutes.', 'Junta o frango aos pedaços 5 minutos e depois o tomate; deixa cozer 12 minutos.'),
    ('Off the heat stir in the yogurt and spinach.', 'Fora do lume junta o iogurte e os espinafres.'))),
  m('veg_cheese_skewers', 'Vegetable and cheese skewers with couscous', 'Espetadas de legumes e queijo com cuscuz', 'm', 25, 0, 1, 'med',
    [('zucchini', 120), ('redpep', 80), ('mush', 80), ('freshch', 80), ('couscous', 130), ('oil', 8)], S(
    ('Cut the vegetables and firm cheese in chunks and thread onto skewers; brush with oil, oregano and salt.', 'Corta os legumes e o queijo em pedaços e enfia em espetos; pincela com azeite, orégãos e sal.'),
    ('Grill in a hot pan or grill 8–10 minutes, turning.', 'Grelha numa frigideira quente ou grelhador 8–10 minutos, a virar.'),
    ('Make the couscous with boiling water and serve.', 'Prepara o cuscuz com água a ferver e serve.'))),
  m('stuffed_sweetpot', 'Baked sweet potato with black beans and yogurt', 'Batata-doce assada com feijão preto e iogurte', 'm', 45, 0, 0, 'mex',
    [('sweetpot', 250), ('blackbeans', 120), ('corn', 40), ('greek0', 50), ('tomato', 60)], S(
    ('Bake the sweet potato at 200 °C for 40 minutes (or microwave 8–10 minutes).', 'Assa a batata-doce a 200 °C durante 40 minutos (ou 8–10 minutos no micro-ondas).'),
    ('Warm the beans and corn with cumin and salt.', 'Aquece o feijão e o milho com cominhos e sal.'),
    ('Split the potato, fill it and top with the yogurt and diced tomato.', 'Abre a batata, recheia e cobre com o iogurte e tomate aos cubos.'))),
  m('cauli_chickpea_roast', 'Roasted cauliflower and chickpeas with yogurt sauce', 'Couve-flor e grão assados com molho de iogurte', 'm', 35, 0, 0, 'med',
    [('cauli', 250), ('chickpeas', 150), ('greek0', 60), ('oil', 10), ('couscous', 80)], S(
    ('Heat the oven to 210 °C. Toss the cauliflower florets and chickpeas with the oil, cumin, paprika and salt.', 'Aquece o forno a 210 °C. Envolve a couve-flor em raminhos e o grão no azeite, cominhos, colorau e sal.'),
    ('Roast 25–30 minutes until golden.', 'Assa 25–30 minutos até alourar.'),
    ('Serve on the couscous with the yogurt mixed with lemon and garlic.', 'Serve sobre o cuscuz com o iogurte misturado com limão e alho.'))),
  m('sardine_pasta', 'Pasta with sardines, tomato and lemon', 'Massa com sardinhas, tomate e limão', 'm', 20, 0, 0, 'med',
    [('wwpasta', 170), ('sardines', 90), ('tomato', 150), ('garlic', 5), ('lemon', 10)], S(
    ('Cook the pasta.', 'Coze a massa.'),
    ('Warm the garlic in a little oil from the sardines, add the tomato for 5 minutes, then the sardines broken in pieces.', 'Aquece o alho num pouco do óleo das sardinhas, junta o tomate 5 minutos e depois as sardinhas aos pedaços.'),
    ('Mix with the pasta, lemon zest and parsley.', 'Mistura com a massa, raspa de limão e salsa.'))),
  m('mackerel_potato_salad', 'Mackerel and potato salad with beetroot', 'Salada de cavala, batata e beterraba', 'm', 20, 0, 0, 'intl',
    [('mackerel', 120), ('potato', 180), ('beet', 80), ('lettuce', 50), ('greek0', 30)], S(
    ('Boil the potatoes 15 minutes and cool a little. Grill the mackerel 3 minutes a side.', 'Coze as batatas 15 minutos e deixa arrefecer um pouco. Grelha a cavala 3 minutos de cada lado.'),
    ('Dice the cooked beetroot.', 'Corta a beterraba cozida aos cubos.'),
    ('Mix the potato, beetroot and lettuce with the yogurt, mustard and salt; flake the mackerel on top.', 'Mistura a batata, a beterraba e a alface com o iogurte, mostarda e sal; põe a cavala em lascas por cima.'))),
  m('chicken_veg_tray', 'Chicken traybake with sweet potato and courgette', 'Frango no tabuleiro com batata-doce e curgete', 'm', 40, 0, 0, 'intl',
    [('chicken', 140), ('sweetpot', 160), ('zucchini', 120), ('onion', 40), ('oil', 8)], S(
    ('Heat the oven to 200 °C. Cut everything in chunks.', 'Aquece o forno a 200 °C. Corta tudo em pedaços.'),
    ('Toss with the oil, paprika, garlic and salt and roast 30–35 minutes.', 'Envolve no azeite, colorau, alho e sal e assa 30–35 minutos.'))),
  m('egg_veg_frittata', 'Vegetable frittata with salad', 'Fritada de legumes com salada', 'm', 25, 0, 0, 'med',
    [('egg', 150), ('zucchini', 100), ('redpep', 60), ('parm', 15), ('lettuce', 60), ('oil', 6)], S(
    ('Soften the diced courgette and pepper in the oil 6 minutes in an oven-safe pan.', 'Aloura a curgete e o pimento aos cubos no azeite 6 minutos numa frigideira que vá ao forno.'),
    ('Pour in the beaten eggs with parmesan and salt; cook on low 5 minutes.', 'Deita os ovos batidos com parmesão e sal; cozinha em lume brando 5 minutos.'),
    ('Finish under the grill 3 minutes. Serve with the salad.', 'Termina no grill 3 minutos. Serve com a salada.'))),
  m('tofu_noodle_soup', 'Tofu and vegetable noodle soup', 'Sopa de massa com tofu e legumes', 'm', 20, 0, 0, 'asian',
    [('tofu', 130), ('pasta', 90), ('spinach', 60), ('carrot', 60), ('mush', 60)], S(
    ('Bring 600 ml water or stock to the boil with garlic, ginger and soy sauce.', 'Leva 600 ml de água ou caldo a ferver com alho, gengibre e molho de soja.'),
    ('Add the noodles, sliced carrot and mushrooms and cook 6 minutes.', 'Junta a massa, a cenoura e os cogumelos laminados e coze 6 minutos.'),
    ('Add the tofu cubes and spinach for 2 minutes.', 'Junta o tofu aos cubos e os espinafres 2 minutos.'))),
  m('lamb_stew_beans', 'Lamb and white bean stew', 'Estufado de borrego com feijão branco', 'm', 60, 1, 2, 'med',
    [('lamb', 120), ('whitebeans', 130), ('carrot', 60), ('tomato', 100), ('onion', 40), ('oil', 5)], S(
    ('Brown the lamb cubes in the oil with salt and rosemary.', 'Aloura o borrego aos cubos no azeite com sal e alecrim.'),
    ('Add the onion, garlic, carrot and tomato and 300 ml water; simmer covered 40 minutes.', 'Junta a cebola, alho, cenoura, tomate e 300 ml de água; deixa estufar tapado 40 minutos.'),
    ('Add the beans for the last 10 minutes.', 'Junta o feijão nos últimos 10 minutos.'))),
  m('squid_rice', 'Squid and tomato rice', 'Arroz de lulas', 'm', 35, 1, 1, 'pt',
    [('squid', 150), ('rice', 160), ('tomato', 100), ('redpep', 50), ('onion', 40), ('oil', 7)], S(
    ('Cut the squid in rings and soften the onion, pepper and tomato in the oil 5 minutes.', 'Corta as lulas às argolas e aloura a cebola, o pimento e o tomate no azeite 5 minutos.'),
    ('Add the squid for 3 minutes, then the rice (about 60 g dry) and twice its volume of hot water.', 'Junta as lulas 3 minutos e depois o arroz (cerca de 60 g em cru) e o dobro do volume de água quente.'),
    ('Cook 15 minutes, keeping it a little wet. Add coriander.', 'Coze 15 minutos, deixando-o malandrinho. Junta coentros.'))),
  m('turkey_stew', 'Turkey and vegetable stew with rice', 'Estufado de peru com legumes e arroz', 'm', 35, 0, 0, 'pt',
    [('turkey', 140), ('carrot', 70), ('peas', 50), ('mush', 60), ('tomato', 80), ('rice', 120), ('oil', 6)], S(
    ('Brown the turkey cubes in the oil.', 'Aloura o peru aos cubos no azeite.'),
    ('Add the tomato, carrot, mushrooms, a bay leaf, salt and a splash of water; cook covered 20 minutes.', 'Junta o tomate, a cenoura, os cogumelos, louro, sal e um pouco de água; estufa tapado 20 minutos.'),
    ('Add the peas for 5 minutes. Serve with the rice.', 'Junta as ervilhas 5 minutos. Serve com o arroz.'))),
  m('egg_tuna_wrap', 'Tuna and egg wrap', 'Wrap de atum e ovo', 'm', 12, 0, 0, 'intl',
    [('tortilla', 60), ('tuna', 90), ('boiledegg', 50), ('lettuce', 40), ('tomato', 60), ('greek0', 30)], S(
    ('Boil the egg 9 minutes and chop it.', 'Coze o ovo 9 minutos e pica-o.'),
    ('Mix the tuna and egg with the yogurt, mustard and salt.', 'Mistura o atum e o ovo com o iogurte, mostarda e sal.'),
    ('Fill the tortilla with lettuce, tomato and the mix, and roll.', 'Recheia a tortilha com alface, tomate e a mistura, e enrola.'))),
  m('black_bean_soup', 'Black bean soup with yogurt', 'Sopa de feijão preto com iogurte', 'm', 25, 0, 0, 'mex',
    [('blackbeans', 200), ('onion', 50), ('carrot', 50), ('tomato', 80), ('greek0', 40), ('oil', 6), ('tortilla', 30)], S(
    ('Soften the onion and carrot in the oil with cumin.', 'Aloura a cebola e a cenoura no azeite com cominhos.'),
    ('Add the beans, tomato and 400 ml water; simmer 15 minutes and blend half.', 'Junta o feijão, o tomate e 400 ml de água; deixa cozer 15 minutos e tritura metade.'),
    ('Serve with a spoon of yogurt and toasted tortilla strips.', 'Serve com uma colher de iogurte e tiras de tortilha tostada.'))),
  m('beef_lettuce_wraps_keto', 'Beef lettuce wraps', 'Embrulhos de alface com carne', 'm', 15, 0, 1, 'asian',
    [('leanbeef', 150), ('lettuce', 100), ('carrot', 40), ('cucumber', 60), ('oil', 5)], S(
    ('Brown the beef in the oil with garlic, ginger and soy sauce, 6 minutes.', 'Aloura a carne no azeite com alho, gengibre e molho de soja, 6 minutos.'),
    ('Spoon it into lettuce leaves with grated carrot and cucumber sticks.', 'Põe-na em folhas de alface com cenoura ralada e palitos de pepino.'))),
  m('chicken_mushroom_keto', 'Chicken with creamy mushrooms and green beans', 'Frango com cogumelos cremosos e feijão-verde', 'm', 25, 0, 1, 'intl',
    [('chicken', 150), ('mush', 120), ('cream', 30), ('gbeans', 120), ('oil', 6)], S(
    ('Boil the green beans 6 minutes.', 'Coze o feijão-verde 6 minutos.'),
    ('Cook the seasoned chicken in the oil 5–6 minutes a side; take it out.', 'Cozinha o frango temperado no azeite 5–6 minutos de cada lado; retira-o.'),
    ('Fry the mushrooms 4 minutes, add the cream and garlic, bubble 2 minutes and pour over the chicken.', 'Salteia os cogumelos 4 minutos, junta as natas e alho, deixa ferver 2 minutos e deita sobre o frango.'))),
  m('salmon_avocado_keto', 'Salmon and avocado salad', 'Salada de salmão e abacate', 'm', 15, 0, 2, 'intl',
    [('salmon', 130), ('avocado', 70), ('lettuce', 80), ('cucumber', 60), ('oil', 5)], S(
    ('Cook the salmon 4 minutes skin down, 2 on the other side, and flake it.', 'Cozinha o salmão 4 minutos com a pele para baixo e 2 do outro lado, e desfaz em lascas.'),
    ('Toss the lettuce, cucumber and avocado with the oil, lemon and salt; add the salmon.', 'Tempera a alface, o pepino e o abacate com o azeite, limão e sal; junta o salmão.'))),
  m('pork_cabbage_keto', 'Pork with sautéed cabbage and bacon', 'Porco com couve salteada e bacon', 'm', 20, 0, 0, 'pt',
    [('pork', 150), ('cabbage', 200), ('bacon', 20), ('oil', 5)], S(
    ('Fry the bacon until crisp; add the sliced cabbage and cook 6–8 minutes.', 'Frita o bacon até estalar; junta a couve cortada e cozinha 6–8 minutos.'),
    ('Grill the seasoned pork in the oil 3–4 minutes a side.', 'Grelha o porco temperado no azeite 3–4 minutos de cada lado.'))),
  m('tofu_spinach_keto', 'Crispy tofu with spinach and mushrooms', 'Tofu estaladiço com espinafres e cogumelos', 'm', 20, 0, 0, 'asian',
    [('tofu', 200), ('spinach', 120), ('mush', 100), ('oil', 12)], S(
    ('Press the tofu dry, cube it and fry in the oil until golden, 8 minutes.', 'Seca o tofu, corta aos cubos e frita no azeite até alourar, 8 minutos.'),
    ('Add the mushrooms for 4 minutes, then the spinach, garlic and soy sauce.', 'Junta os cogumelos 4 minutos e depois os espinafres, alho e molho de soja.'))),
  m('fruit_nut_snack', 'Grapes and cashews', 'Uvas e cajus', 's', 1, 0, 1, 'intl', [('grapes', 120), ('cashews', 15)], S(
    ('Have the grapes with the cashews.', 'Come as uvas com os cajus.'),)),
  m('kiwi_yogurt', 'Kiwi with plain yogurt', 'Kiwi com iogurte natural', 's', 2, 0, 0, 'intl', [('kiwi', 150), ('yogurt', 125)], S(
    ('Slice the kiwis over the yogurt.', 'Corta os kiwis sobre o iogurte.'),)),
  m('hummus_crackers', 'Crackers with hummus and pepper', 'Tostas com húmus e pimento', 's', 3, 0, 0, 'med', [('crackers', 20), ('hummus', 40), ('redpep', 60)], S(
    ('Dip the crackers and pepper strips in the hummus.', 'Molha as tostas e as tiras de pimento no húmus.'),)),
  m('tuna_cucumber_keto', 'Tuna on cucumber slices', 'Atum em rodelas de pepino', 's', 3, 0, 0, 'intl', [('tuna', 60), ('cucumber', 120), ('mayo', 5)], S(
    ('Mix the tuna with the mayonnaise and pepper and spoon onto cucumber slices.', 'Mistura o atum com a maionese e pimenta e põe sobre rodelas de pepino.'),)),

  # ---------------- more (1.43): everyday Portuguese, quick vegetarian, more snacks ----------------
  m('sopa_pedra', 'Stone soup (beans, potato and chorizo)', 'Sopa da pedra', 'm', 40, 0, 0, 'pt',
    [('redbeans', 150), ('potato', 120), ('carrot', 60), ('cabbage', 60), ('onion', 40), ('chorizo', 25), ('wmbread', 30)], S(
    ('Put the sliced chorizo, chopped onion, potato, carrot and 700 ml water in a pot with salt and a bay leaf.', 'Põe o chouriço às rodelas, a cebola, a batata e a cenoura picadas e 700 ml de água num tacho com sal e louro.'),
    ('Simmer 20 minutes, add the beans and cabbage and cook 10 more.', 'Deixa cozer 20 minutos, junta o feijão e a couve e coze mais 10.'),
    ('Add coriander and serve with the bread.', 'Junta coentros e serve com o pão.'))),
  m('sopa_grao', 'Chickpea and spinach soup', 'Sopa de grão com espinafres', 'm', 30, 0, 0, 'pt',
    [('chickpeas', 200), ('spinach', 100), ('carrot', 60), ('onion', 50), ('oil', 8), ('wmbread', 40)], S(
    ('Soften the onion and carrot in the oil; add half the chickpeas and 600 ml water and cook 15 minutes.', 'Aloura a cebola e a cenoura no azeite; junta metade do grão e 600 ml de água e coze 15 minutos.'),
    ('Blend smooth, add the rest of the chickpeas and the spinach and cook 5 minutes.', 'Tritura, junta o resto do grão e os espinafres e coze 5 minutos.'),
    ('Serve with the bread.', 'Serve com o pão.'))),
  m('arroz_tomate_peixe', 'Tomato rice with grilled fish', 'Arroz de tomate com peixe grelhado', 'm', 30, 0, 1, 'pt',
    [('hake', 160), ('rice', 150), ('tomato', 150), ('onion', 40), ('oil', 8), ('lettuce', 60)], S(
    ('Soften the onion in the oil, add the chopped tomato and cook 5 minutes.', 'Aloura a cebola no azeite, junta o tomate picado e cozinha 5 minutos.'),
    ('Add the rice (about 60 g dry) and twice its volume of hot water with salt; cook 15 minutes, leave it a little wet.', 'Junta o arroz (cerca de 60 g em cru) e o dobro do volume de água quente com sal; coze 15 minutos e deixa-o malandrinho.'),
    ('Grill the salted fish 3–4 minutes a side and serve with the rice and salad.', 'Grelha o peixe salgado 3–4 minutos de cada lado e serve com o arroz e a salada.'))),
  m('arroz_feijao_febras', 'Pork steaks with bean rice', 'Febras com arroz de feijão', 'm', 30, 0, 0, 'pt',
    [('pork', 140), ('rice', 130), ('redbeans', 100), ('onion', 30), ('lettuce', 60), ('tomato', 60), ('oil', 7)], S(
    ('Soften the onion in half the oil, add the rice, beans and twice the rice volume of hot water; cook 15 minutes.', 'Aloura a cebola em metade do azeite, junta o arroz, o feijão e o dobro do volume de água quente; coze 15 minutos.'),
    ('Season the pork with garlic, salt and bay leaf and grill it in the rest of the oil 3 minutes a side.', 'Tempera as febras com alho, sal e louro e grelha no resto do azeite 3 minutos de cada lado.'),
    ('Serve with the rice and salad.', 'Serve com o arroz e a salada.'))),
  m('empadao_carne', 'Shepherd\'s pie (empadão de carne)', 'Empadão de carne', 'm', 45, 1, 0, 'pt',
    [('leanbeef', 130), ('potato', 220), ('milk', 50), ('onion', 40), ('tomato', 80), ('carrot', 40), ('oil', 5)], S(
    ('Boil the potatoes 20 minutes and mash with the warm milk and salt.', 'Coze as batatas 20 minutos e faz puré com o leite quente e sal.'),
    ('Brown the beef with the onion, carrot and tomato, salt and nutmeg, 10 minutes.', 'Aloura a carne com a cebola, a cenoura e o tomate, sal e noz-moscada, 10 minutos.'),
    ('Put the meat in a dish, cover with the mash and bake at 200 °C for 15 minutes until golden.', 'Põe a carne num pirex, cobre com o puré e leva ao forno a 200 °C 15 minutos até alourar.'))),
  m('empadao_atum', 'Tuna and potato bake (empadão de atum)', 'Empadão de atum', 'm', 40, 0, 0, 'pt',
    [('tuna', 120), ('potato', 220), ('milk', 50), ('onion', 40), ('tomato', 80), ('egg', 25)], S(
    ('Make a mash with the boiled potatoes, warm milk and salt.', 'Faz puré com as batatas cozidas, leite quente e sal.'),
    ('Soften the onion with the tomato, add the tuna and parsley.', 'Aloura a cebola com o tomate e junta o atum e salsa.'),
    ('Layer mash, tuna, mash in a dish, brush with beaten egg and bake 15 minutes at 200 °C.', 'Faz camadas de puré, atum e puré num pirex, pincela com ovo batido e leva ao forno 15 minutos a 200 °C.'))),
  m('bacalhau_natas', 'Cod with cream and potatoes (lighter bacalhau com natas)', 'Bacalhau com natas (mais leve)', 'm', 45, 1, 1, 'pt',
    [('saltcod', 130), ('potato', 180), ('onion', 60), ('cream', 50), ('milk', 80), ('oil', 7)], S(
    ('Boil the soaked cod 5 minutes and flake it. Cut the potatoes in small cubes and fry them in the oil until golden.', 'Coze o bacalhau demolhado 5 minutos e desfaz em lascas. Corta as batatas em cubinhos e aloura-as no azeite.'),
    ('Soften the onion, add the cod and potatoes.', 'Aloura a cebola e junta o bacalhau e as batatas.'),
    ('Pour over the cream mixed with the milk, salt and nutmeg and bake at 200 °C for 20 minutes.', 'Rega com as natas misturadas com o leite, sal e noz-moscada e leva ao forno a 200 °C 20 minutos.'))),
  m('frango_estufado', 'Stewed chicken with peas and carrots', 'Frango estufado com ervilhas e cenoura', 'm', 40, 0, 0, 'pt',
    [('thigh', 160), ('peas', 80), ('carrot', 70), ('tomato', 100), ('onion', 50), ('potato', 150), ('oil', 6)], S(
    ('Brown the chicken pieces in the oil with salt.', 'Aloura o frango aos pedaços no azeite com sal.'),
    ('Add the onion, garlic, tomato, bay leaf and a splash of white wine or water; cover and cook 20 minutes.', 'Junta a cebola, alho, tomate, louro e um pouco de vinho branco ou água; tapa e estufa 20 minutos.'),
    ('Add the potato and carrot in chunks for 15 minutes and the peas for the last 5.', 'Junta a batata e a cenoura aos pedaços 15 minutos e as ervilhas nos últimos 5.'))),
  m('salada_grao_atum', 'Chickpea and tuna salad with egg', 'Salada de grão com atum e ovo', 'm', 12, 0, 0, 'pt',
    [('chickpeas', 160), ('tuna', 90), ('boiledegg', 50), ('onion', 25), ('redpep', 50), ('oil', 10)], S(
    ('Boil the egg 9 minutes.', 'Coze o ovo 9 minutos.'),
    ('Mix the chickpeas, tuna, chopped onion and pepper with the oil, vinegar, salt and parsley.', 'Mistura o grão, o atum, a cebola e o pimento picados com o azeite, vinagre, sal e salsa.'),
    ('Top with the quartered egg.', 'Põe o ovo aos quartos por cima.'))),
  m('arroz_grelos_sardinha', 'Turnip-greens rice with sardines', 'Arroz de grelos com sardinhas', 'm', 25, 0, 0, 'pt',
    [('rice', 150), ('turnipgr', 120), ('sardines', 100), ('onion', 30), ('oil', 6)], S(
    ('Soften the onion and garlic in the oil, add the rice and twice its volume of hot water with salt.', 'Aloura a cebola e o alho no azeite, junta o arroz e o dobro do volume de água quente com sal.'),
    ('After 10 minutes add the chopped greens and cook 5 more; keep it wet.', 'Ao fim de 10 minutos junta os grelos picados e coze mais 5; deixa-o malandrinho.'),
    ('Serve with the sardines (grilled or tinned).', 'Serve com as sardinhas (grelhadas ou de lata).'))),
  m('peixe_forno', 'Baked fish with potatoes, tomato and onion', 'Peixe no forno com batata, tomate e cebola', 'm', 45, 0, 1, 'pt',
    [('hake', 170), ('potato', 200), ('tomato', 100), ('onion', 60), ('oil', 10)], S(
    ('Heat the oven to 200 °C. Slice the potatoes thin and bake them with half the oil and salt 20 minutes.', 'Aquece o forno a 200 °C. Corta as batatas às rodelas finas e assa com metade do azeite e sal 20 minutos.'),
    ('Put the salted fish on top with tomato and onion slices, garlic, the rest of the oil and a splash of white wine.', 'Põe o peixe salgado por cima com rodelas de tomate e cebola, alho, o resto do azeite e um pouco de vinho branco.'),
    ('Bake 20 more minutes.', 'Leva ao forno mais 20 minutos.'))),
  m('hummus_bowl', 'Hummus bowl with vegetables and rice', 'Taça de húmus com legumes e arroz', 'm', 10, 0, 0, 'med',
    [('hummus', 80), ('rice', 120), ('cucumber', 80), ('tomato', 80), ('carrot', 60), ('chickpeas', 80), ('oil', 5)], S(
    ('Use cooked rice (warm or cold).', 'Usa arroz cozido (quente ou frio).'),
    ('Put the hummus in the middle of a bowl and arrange the rice, chopped vegetables and chickpeas around it.', 'Põe o húmus no meio da taça e o arroz, os legumes picados e o grão à volta.'),
    ('Drizzle with the oil, lemon and paprika.', 'Rega com o azeite, limão e colorau.'))),
  m('chickpea_sandwich', 'Smashed chickpea salad sandwich', 'Sandes de salada de grão esmagado', 'm', 10, 0, 0, 'intl',
    [('chickpeas', 150), ('greek0', 40), ('celery', 30), ('wmbread', 80), ('lettuce', 30), ('tomato', 60)], S(
    ('Mash the chickpeas with a fork; mix with the yogurt, chopped celery, mustard, lemon, salt and pepper.', 'Esmaga o grão com um garfo; mistura com o iogurte, o aipo picado, mostarda, limão, sal e pimenta.'),
    ('Fill the bread with lettuce, tomato and the chickpea salad.', 'Recheia o pão com alface, tomate e a salada de grão.'))),
  m('egg_roll_bowl', 'Pork and cabbage stir-fry bowl', 'Taça salteada de porco e couve', 'm', 20, 0, 0, 'asian',
    [('pork', 140), ('cabbage', 200), ('carrot', 60), ('onion', 30), ('oil', 6)], S(
    ('Brown the finely chopped pork in the oil with garlic and ginger, 5 minutes.', 'Aloura o porco picado no azeite com alho e gengibre, 5 minutos.'),
    ('Add the shredded cabbage, carrot and onion and stir-fry 6 minutes.', 'Junta a couve, a cenoura e a cebola cortadas finas e salteia 6 minutos.'),
    ('Season with soy sauce and a little chilli.', 'Tempera com molho de soja e um pouco de piri-piri.'))),
  m('lentil_wrap', 'Spiced lentil and yogurt wrap', 'Wrap de lentilhas com especiarias e iogurte', 'm', 15, 0, 0, 'med',
    [('lentils', 140), ('tortilla', 60), ('greek0', 40), ('lettuce', 40), ('tomato', 60), ('cucumber', 50)], S(
    ('Warm the cooked lentils with cumin, paprika and salt, mashing a little.', 'Aquece as lentilhas cozidas com cominhos, colorau e sal, esmagando um pouco.'),
    ('Fill the warm tortilla with the lentils, salad and yogurt and roll.', 'Recheia a tortilha quente com as lentilhas, a salada e o iogurte e enrola.'))),
  m('cottage_bowl', 'Cottage cheese bowl with vegetables and crackers', 'Taça de requeijão com legumes e tostas', 'm', 8, 0, 0, 'intl',
    [('cottage', 200), ('tomato', 100), ('cucumber', 100), ('crackers', 30), ('sunseeds', 10)], S(
    ('Chop the tomato and cucumber.', 'Pica o tomate e o pepino.'),
    ('Put them over the cottage cheese with pepper and the seeds; have the crackers on the side.', 'Põe-nos sobre o requeijão com pimenta e as sementes; come as tostas a acompanhar.'))),
  m('omelette_spinach_feta', 'Spinach and feta omelette with toast', 'Omelete de espinafres e feta com torrada', 'b', 10, 0, 0, 'med',
    [('egg', 150), ('spinach', 60), ('feta', 30), ('wmbread', 40), ('oil', 4)], S(
    ('Wilt the spinach in the oil, pour in the beaten eggs and crumble the feta on top.', 'Salteia os espinafres no azeite, deita os ovos batidos e esfarela o feta por cima.'),
    ('Fold when set and serve with the toast.', 'Dobra quando prender e serve com a torrada.'))),
  m('toast_butter_milk', 'Buttered toast with milky coffee and fruit', 'Torrada com manteiga, galão e fruta', 'b', 5, 0, 0, 'pt',
    [('whitebread', 60), ('butter', 8), ('milk', 250), ('pear', 120)], S(
    ('Toast the bread and spread the butter.', 'Torra o pão e barra com a manteiga.'),
    ('Make a milky coffee with the hot milk; have the fruit too.', 'Faz um galão com o leite quente; come a fruta também.'))),
  m('mango_yogurt_bowl', 'Yogurt bowl with mango and oats', 'Taça de iogurte com manga e aveia', 'b', 4, 0, 1, 'intl',
    [('greek0', 200), ('mango', 120), ('oats', 25), ('chia', 8)], S(
    ('Put the yogurt in a bowl and top with the diced mango, oats and chia.', 'Põe o iogurte numa taça e cobre com manga aos cubos, aveia e chia.'),)),
  m('tofu_wrap_breakfast', 'Breakfast wrap with scrambled tofu and pepper', 'Wrap de pequeno-almoço com tofu mexido e pimento', 'b', 12, 0, 0, 'mex',
    [('tofu', 120), ('redpep', 60), ('tortilla', 60), ('avocado', 40), ('oil', 4)], S(
    ('Cook the diced pepper in the oil 3 minutes; crumble in the tofu with turmeric, cumin and salt and cook 4 minutes.', 'Cozinha o pimento aos cubos no azeite 3 minutos; esfarela o tofu com curcuma, cominhos e sal e cozinha 4 minutos.'),
    ('Fill the warm tortilla with it and the sliced avocado.', 'Recheia a tortilha quente com isso e o abacate às fatias.'))),
  m('cottage_pineapple', 'Cottage cheese with pineapple', 'Requeijão com ananás', 's', 2, 0, 0, 'intl', [('cottage', 150), ('pineapple', 100)], S(
    ('Dice the pineapple over the cottage cheese.', 'Corta o ananás aos cubos sobre o requeijão.'),)),
  m('cottage_tomato', 'Cottage cheese with tomato and pepper', 'Requeijão com tomate e pimenta', 's', 2, 0, 0, 'intl', [('cottage', 150), ('tomato', 120)], S(
    ('Slice the tomato and serve with the cottage cheese, black pepper and oregano.', 'Corta o tomate e serve com o requeijão, pimenta preta e orégãos.'),)),
  m('mozz_crackers', 'Mozzarella with wholegrain crackers', 'Mozzarella com tostas integrais', 's', 2, 0, 0, 'med', [('mozz', 40), ('crackers', 25), ('tomato', 60)], S(
    ('Slice the mozzarella and tomato and put them on the crackers.', 'Corta a mozzarella e o tomate e põe-nos sobre as tostas.'),)),
  m('roasted_chickpeas', 'Crunchy roasted chickpeas', 'Grão assado estaladiço', 's', 30, 0, 0, 'med', [('chickpeas', 100), ('oil', 4)], S(
    ('Dry the chickpeas well, toss with the oil, paprika and salt.', 'Seca bem o grão e envolve no azeite, colorau e sal.'),
    ('Roast at 200 °C for 25–30 minutes, shaking once, until crunchy. They keep a few days in a jar.', 'Assa a 200 °C durante 25–30 minutos, abanando uma vez, até estalar. Guardam-se uns dias num frasco.'))),
  m('apple_pb', 'Apple slices with peanut butter', 'Maçã às fatias com manteiga de amendoim', 's', 2, 0, 0, 'intl', [('apple', 150), ('pb', 15)], S(
    ('Slice the apple and dip it in the peanut butter.', 'Corta a maçã às fatias e molha na manteiga de amendoim.'),)),
  m('pear_walnuts', 'Pear and walnuts', 'Pera e nozes', 's', 1, 0, 0, 'intl', [('pear', 150), ('walnuts', 15)], S(
    ('Have the pear with the walnuts.', 'Come a pera com as nozes.'),)),
  m('greek_chia_berries', 'Greek yogurt with chia and berries', 'Iogurte grego com chia e frutos vermelhos', 's', 2, 0, 1, 'intl', [('greek0', 170), ('chia', 8), ('blueb', 60)], S(
    ('Stir the chia into the yogurt and top with the berries.', 'Mistura a chia no iogurte e cobre com os frutos vermelhos.'),)),
  m('peanuts_snack', 'A handful of peanuts and a tangerine', 'Um punhado de amendoins e uma tangerina', 's', 1, 0, 0, 'intl', [('peanuts', 25), ('tangerine', 100)], S(
    ('Have the peanuts (unsalted is best) with the tangerine.', 'Come os amendoins (de preferência sem sal) com a tangerina.'),)),
  m('ricecake_cottage', 'Rice cakes with cottage cheese and tomato', 'Bolachas de arroz com requeijão e tomate', 's', 2, 0, 0, 'intl', [('ricecakes', 20), ('cottage', 80), ('tomato', 60)], S(
    ('Spread the cottage cheese on the rice cakes and top with tomato slices.', 'Barra o requeijão nas bolachas de arroz e cobre com rodelas de tomate.'),)),
  m('banana_pb', 'Banana with peanut butter', 'Banana com manteiga de amendoim', 's', 1, 0, 0, 'intl', [('banana', 120), ('pb', 15)], S(
    ('Slice the banana and top with the peanut butter.', 'Corta a banana e põe a manteiga de amendoim por cima.'),)),
  m('ham_cheese_rolls_keto', 'Ham and cheese roll-ups', 'Rolinhos de fiambre e queijo', 's', 2, 0, 0, 'intl', [('turkeyham', 50), ('slicedch', 25), ('cucumber', 60)], S(
    ('Lay a slice of cheese and a cucumber stick on each slice of ham and roll it up.', 'Põe uma fatia de queijo e um palito de pepino em cada fatia de fiambre e enrola.'),)),
  m('egg_tomato_snack', 'Boiled egg with cherry tomatoes', 'Ovo cozido com tomate cereja', 's', 10, 0, 0, 'intl', [('boiledegg', 50), ('tomato', 100)], S(
    ('Boil the egg 9 minutes, peel, and have it with the tomatoes, salt and pepper.', 'Coze o ovo 9 minutos, descasca e come com o tomate, sal e pimenta.'),)),
  m('green_smoothie', 'Spinach, banana and kiwi smoothie', 'Batido de espinafres, banana e kiwi', 's', 5, 0, 0, 'intl', [('spinach', 40), ('banana', 80), ('kiwi', 75), ('yogurt', 125)], S(
    ('Blend everything with a few ice cubes until smooth.', 'Tritura tudo com uns cubos de gelo até ficar cremoso.'),)),
  m('mango_yogurt_snack', 'Mango with plain yogurt', 'Manga com iogurte natural', 's', 2, 0, 1, 'intl', [('mango', 100), ('yogurt', 125)], S(
    ('Dice the mango over the yogurt.', 'Corta a manga aos cubos sobre o iogurte.'),)),
  m('figs_cheese', 'Figs with fresh cheese', 'Figos com queijo fresco', 's', 2, 0, 1, 'pt', [('figs', 100), ('freshch', 50)], S(
    ('Halve the figs and have them with the fresh cheese.', 'Corta os figos ao meio e come com o queijo fresco.'),)),
]

# Swaps: when you don't like an ingredient, the plan uses the first of these you do like (same role in the dish);
# DROP: small extras that are just left out when you don't like them and nothing fits.
SWAPS = {
  'broccoli': ['gbeans', 'zucchini', 'cauli', 'asparagus', 'peas', 'carrot'], 'gbeans': ['broccoli', 'zucchini', 'asparagus', 'peas'],
  'zucchini': ['eggplant', 'broccoli', 'gbeans', 'mush', 'redpep'], 'eggplant': ['zucchini', 'mush', 'redpep'], 'cauli': ['broccoli', 'zucchini', 'cabbage'],
  'asparagus': ['gbeans', 'broccoli', 'zucchini'], 'bsprouts': ['broccoli', 'gbeans', 'cabbage'], 'peas': ['gbeans', 'corn', 'edamame', 'carrot'],
  'corn': ['peas', 'redpep', 'carrot'], 'carrot': ['pumpkin', 'zucchini', 'redpep', 'peas'], 'pumpkin': ['carrot', 'sweetpot', 'zucchini'],
  'mush': ['zucchini', 'eggplant', 'redpep', 'spinach'], 'redpep': ['greenpep', 'zucchini', 'carrot', 'tomato'], 'greenpep': ['redpep', 'zucchini'],
  'spinach': ['kale', 'cabbage', 'lettuce', 'gbeans'], 'kale': ['cabbage', 'spinach', 'turnipgr'], 'cabbage': ['kale', 'spinach', 'turnipgr', 'lettuce'],
  'turnipgr': ['kale', 'spinach', 'broccoli', 'cabbage'], 'lettuce': ['spinach', 'cabbage', 'cucumber'], 'cucumber': ['lettuce', 'tomato', 'redpep', 'carrot'],
  'tomato': ['redpep', 'cucumber', 'carrot'], 'beet': ['carrot', 'tomato'], 'celery': ['carrot', 'onion'],
  'potato': ['sweetpot', 'bakedpot', 'rice', 'pasta'], 'bakedpot': ['potato', 'sweetpot'], 'sweetpot': ['potato', 'pumpkin', 'bakedpot'],
  'rice': ['brownrice', 'quinoa', 'couscous', 'pasta', 'potato'], 'brownrice': ['rice', 'quinoa'], 'quinoa': ['couscous', 'rice', 'brownrice'],
  'couscous': ['quinoa', 'rice', 'pasta'], 'pasta': ['wwpasta', 'rice'], 'wwpasta': ['pasta', 'rice'], 'tortilla': ['wmbread', 'roll'],
  'wmbread': ['whitebread', 'roll', 'tortilla'], 'roll': ['wmbread', 'whitebread', 'tortilla'], 'bagel': ['wmbread', 'roll'], 'oats': ['granola'],
  'chicken': ['turkey', 'thigh', 'pork', 'tofu'], 'thigh': ['chicken', 'turkey', 'pork'], 'turkey': ['chicken', 'pork', 'tofu'],
  'pork': ['chicken', 'turkey', 'porkchop'], 'porkchop': ['pork', 'chicken'], 'steak': ['pork', 'chicken', 'lamb'], 'lamb': ['steak', 'pork', 'chicken'],
  'leanbeef': ['mince', 'turkey', 'chicken', 'lentils'], 'mince': ['leanbeef', 'turkey'], 'sausage': ['chicken', 'pork'], 'chorizo': ['bacon', 'ham'],
  'bacon': ['ham', 'turkeyham'], 'ham': ['turkeyham', 'bacon'], 'turkeyham': ['ham'],
  'salmon': ['mackerel', 'hake', 'freshcod', 'chicken'], 'mackerel': ['sardines', 'salmon', 'hake'], 'sardines': ['mackerel', 'tuna'],
  'tuna': ['sardines', 'chicken', 'boiledegg'], 'hake': ['freshcod', 'salmon', 'chicken'], 'freshcod': ['hake', 'salmon'], 'saltcod': ['freshcod', 'hake'],
  'shrimp': ['squid', 'chicken', 'tofu'], 'octopus': ['squid', 'shrimp', 'chicken'], 'squid': ['shrimp', 'octopus', 'chicken'],
  'tofu': ['chickpeas', 'chicken', 'egg'], 'chickpeas': ['whitebeans', 'lentils', 'redbeans'], 'lentils': ['chickpeas', 'blackbeans', 'redbeans'],
  'redbeans': ['blackbeans', 'whitebeans', 'chickpeas'], 'blackbeans': ['redbeans', 'whitebeans', 'lentils'], 'whitebeans': ['chickpeas', 'redbeans'],
  'edamame': ['peas', 'chickpeas'], 'hummus': ['creamch', 'avocado'],
  'egg': ['tofu'], 'boiledegg': ['tuna', 'chickpeas'], 'mozz': ['freshch', 'cheddar', 'feta'], 'feta': ['freshch', 'mozz'], 'cheddar': ['slicedch', 'mozz'],
  'slicedch': ['cheddar', 'freshch'], 'freshch': ['cottage', 'mozz'], 'parm': ['cheddar'], 'cottage': ['greek0', 'freshch'], 'greek0': ['yogurt', 'greek'],
  'greek': ['greek0', 'yogurt'], 'yogurt': ['greek0', 'soydrink'], 'milk': ['soydrink', 'wholemilk'], 'soydrink': ['milk'], 'creamch': ['freshch', 'hummus'],
  'banana': ['apple', 'pear', 'mango'], 'apple': ['pear', 'banana', 'orange'], 'pear': ['apple', 'peach'], 'orange': ['tangerine', 'apple', 'kiwi'],
  'strawb': ['rasp', 'blueb', 'kiwi'], 'blueb': ['rasp', 'strawb'], 'rasp': ['strawb', 'blueb'], 'kiwi': ['orange', 'strawb'], 'mango': ['peach', 'banana'],
  'avocado': ['hummus', 'feta'], 'walnuts': ['almonds', 'cashews'], 'almonds': ['walnuts', 'cashews'], 'cashews': ['almonds', 'walnuts'],
  'pb': ['almonds'], 'butter': ['oil'],
}
DROP = ['onion', 'garlic', 'celery', 'lemon', 'honey', 'chia', 'flax', 'sunseeds', 'walnuts', 'almonds', 'cashews', 'pistachios', 'parm', 'corn',
        'raisins', 'oil', 'butter', 'mayo', 'cream', 'greek0', 'feta', 'chorizo', 'bacon', 'peas', 'spinach', 'lettuce', 'cucumber', 'tomato']

# How each food is written in meal names and steps (en | pt; alternatives with /), so swaps and left-out foods change the text too.
WORDS = {
  'apple': ('apples/apple', 'maçãs/maçã'), 'banana': ('bananas/banana', 'bananas/banana'), 'orange': ('oranges/orange', 'laranjas/laranja'),
  'pear': ('pears/pear', 'peras/pera'), 'grapes': ('grapes', 'uvas'), 'strawb': ('strawberries', 'morangos'), 'blueb': ('blueberries/berries', 'mirtilos/frutos vermelhos'),
  'rasp': ('raspberries', 'framboesas'), 'melon': ('melon', 'melão'), 'pineapple': ('pineapple', 'ananás'), 'mango': ('mango', 'manga'),
  'kiwi': ('kiwis/kiwi', 'kiwis/kiwi'), 'peach': ('peach', 'pêssego'), 'avocado': ('avocado', 'abacate'), 'lemon': ('lemon juice/lemon zest/lemon/lime', 'sumo de limão/raspa de limão/limão/lima'),
  'figs': ('figs', 'figos'), 'dates': ('dates', 'tâmaras'), 'tangerine': ('tangerine', 'tangerina'),
  'broccoli': ('broccoli', 'brócolos'), 'carrot': ('carrots/carrot', 'cenouras/cenoura'), 'tomato': ('cherry tomatoes/tomatoes/tomato', 'tomate cereja/tomates/tomate'),
  'lettuce': ('lettuce leaves/lettuce', 'alface'), 'spinach': ('spinach leaves/spinach', 'folhas de espinafre/espinafres'), 'cucumber': ('cucumber', 'pepino'),
  'onion': ('onions/onion', 'cebolas/cebola'), 'redpep': ('peppers/pepper', 'pimentos/pimento'), 'greenpep': ('peppers/pepper', 'pimentos/pimento'),
  'potato': ('potatoes/potato', 'batatas/batata'), 'bakedpot': ('potatoes/potato', 'batatas/batata'), 'sweetpot': ('sweet potato', 'batata-doce'),
  'cauli': ('cauliflower', 'couve-flor'), 'cabbage': ('cabbage', 'couve'), 'kale': ('kale', 'couve'), 'zucchini': ('courgettes/courgette', 'curgetes/curgete'),
  'mush': ('mushrooms', 'cogumelos'), 'gbeans': ('green beans', 'feijão-verde'), 'peas': ('peas', 'ervilhas'), 'corn': ('corn', 'milho'),
  'garlic': ('garlic clove/garlic', 'dente de alho/alho'), 'pumpkin': ('pumpkin', 'abóbora'), 'eggplant': ('aubergine', 'beringela'),
  'asparagus': ('asparagus', 'espargos'), 'bsprouts': ('sprouts', 'couves-de-bruxelas/couves'), 'beet': ('beetroot', 'beterraba'), 'celery': ('celery', 'aipo'),
  'turnipgr': ('greens', 'grelos'),
  'chickpeas': ('chickpeas/chickpea', 'grão'), 'lentils': ('lentils/lentil', 'lentilhas'), 'redbeans': ('beans', 'feijão'), 'blackbeans': ('black beans/beans', 'feijão preto/feijão'),
  'whitebeans': ('white beans/beans', 'feijão branco/feijão'), 'tofu': ('tofu', 'tofu'), 'soydrink': ('soy drink', 'bebida de soja'), 'hummus': ('hummus', 'húmus'),
  'peanuts': ('peanuts', 'amendoins'), 'pb': ('peanut butter', 'manteiga de amendoim'), 'edamame': ('edamame', 'edamame'),
  'rice': ('rice', 'arroz'), 'brownrice': ('brown rice/rice', 'arroz integral/arroz'), 'pasta': ('noodles/pasta/spaghetti', 'massinha/massa/esparguete'),
  'wwpasta': ('pasta', 'massa'), 'wmbread': ('toast/bread', 'torrada/pão'), 'whitebread': ('toast/bread', 'torrada/pão'), 'roll': ('roll', 'pão'),
  'oats': ('oats', 'aveia'), 'quinoa': ('quinoa', 'quinoa'), 'couscous': ('couscous', 'cuscuz'), 'tortilla': ('tortillas/tortilla/flatbread', 'tortilhas/tortilha'),
  'granola': ('granola', 'granola'), 'bagel': ('bagel', 'bagel'), 'ricecakes': ('rice cakes', 'bolachas de arroz'), 'crackers': ('crackers', 'tostas'),
  'popcorn': ('popcorn/corn', 'pipocas'),
  'milk': ('milky coffee/milk', 'galão/leite'), 'wholemilk': ('milk', 'leite'), 'yogurt': ('yogurt', 'iogurte'), 'greek0': ('Greek yogurt/yogurt', 'iogurte grego/iogurte'),
  'greek': ('Greek yogurt/yogurt', 'iogurte grego/iogurte'), 'cheddar': ('cheese', 'queijo'), 'mozz': ('mozzarella', 'mozzarella'), 'parm': ('parmesan', 'parmesão'),
  'cottage': ('cottage cheese', 'requeijão'), 'feta': ('feta', 'feta'), 'creamch': ('cream cheese', 'queijo creme'), 'freshch': ('fresh cheese/cheese', 'queijo fresco/queijo'),
  'slicedch': ('cheese', 'queijo'), 'butter': ('butter', 'manteiga'), 'cream': ('cream', 'natas'),
  'egg': ('eggs/egg', 'ovos/ovo'), 'boiledegg': ('eggs/egg', 'ovos/ovo'),
  'chicken': ('chicken', 'frango'), 'thigh': ('chicken thighs/thighs/chicken', 'coxas de frango/coxas/frango'), 'turkey': ('turkey', 'peru'),
  'leanbeef': ('beef', 'carne'), 'mince': ('beef', 'carne'), 'steak': ('steak/beef', 'bife/carne'), 'pork': ('pork', 'porco/febras/lombo'),
  'porkchop': ('chop/pork', 'costeleta/porco'), 'ham': ('ham', 'presunto/fiambre'), 'bacon': ('bacon', 'bacon'), 'sausage': ('sausages', 'salsichas'),
  'chorizo': ('chorizo', 'chouriço'), 'lamb': ('lamb', 'borrego'), 'turkeyham': ('ham', 'fiambre'),
  'salmon': ('salmon', 'salmão'), 'tuna': ('tuna', 'atum'), 'freshcod': ('cod', 'bacalhau'), 'saltcod': ('cod', 'bacalhau'), 'sardines': ('sardines/sardine', 'sardinhas/sardinha'),
  'mackerel': ('mackerel', 'cavala'), 'hake': ('hake/fish', 'pescada/peixe'), 'shrimp': ('shrimp', 'camarão'), 'octopus': ('octopus', 'polvo'), 'squid': ('squid', 'lulas'),
  'almonds': ('almonds', 'amêndoas'), 'walnuts': ('walnuts', 'nozes'), 'cashews': ('cashews', 'cajus'), 'pistachios': ('pistachios', 'pistácios'),
  'chia': ('chia seeds/chia', 'sementes de chia/chia'), 'flax': ('flax', 'linhaça'), 'sunseeds': ('seeds', 'sementes'),
  'oil': ('olive oil/oil', 'azeite'), 'mayo': ('mayonnaise', 'maionese'), 'honey': ('honey', 'mel'), 'darkchoc': ('dark chocolate/chocolate', 'chocolate negro/chocolate'),
  'whey': ('protein powder/protein', 'proteína em pó/proteína'),
}

if __name__ == '__main__':
    root = pathlib.Path(__file__).parent.parent
    foods = {f['id'] for f in json.load(open(root / 'app/src/main/assets/foods.json', encoding='utf-8'))}
    for x in MEALS:
        for fid, _ in x['items']: assert fid in foods, (x['id'], fid)
        assert x['steps'] and all(len(s) == 2 and s[0] and s[1] for s in x['steps']), x['id']
    assert len({x['id'] for x in MEALS}) == len(MEALS)
    for k, v in SWAPS.items():
        assert k in F and all(x in F for x in v), k
    assert all(k in F for k in DROP)
    (root / 'app/src/main/assets/swaps.json').write_text(json.dumps(dict(swaps={F[k]: [F[x] for x in v] for k, v in SWAPS.items()},
        drop=[F[k] for k in DROP], words={F[k]: [v[0].split('/'), v[1].split('/')] for k, v in WORDS.items()}), ensure_ascii=False, separators=(',', ':')), encoding='utf-8')
    (root / 'app/src/main/assets/meals.json').write_text(json.dumps(MEALS, ensure_ascii=False, separators=(',', ':')), encoding='utf-8')
    print(len(MEALS), 'meals', {s: sum(x['slot'] == s for x in MEALS) for s in 'bms'})
