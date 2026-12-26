# Everyday shop items for the Shopping page that have no nutrition here (tools/build_foods.py writes them to assets/shop.json).
# One aisle per block; "Português | English". Foods already in foods.json / recipes_pt.py are not repeated.
ITEMS = {
'fruit': '''Clementinas | Clementines
Dióspiros | Persimmons
Romã | Pomegranate
Papaia | Papaya
Maracujá | Passion fruit
Lima | Limes
Toranja | Grapefruit
Nectarinas | Nectarines
Alperces | Apricots
Amoras | Blackberries
Marmelos | Quinces
Nêsperas | Loquats
Anona | Custard apple
Coco | Coconut
Meloa | Cantaloupe melon
Framboesas congeladas | Frozen raspberries
Frutos vermelhos congelados | Frozen berries
Pêssego em calda | Peaches in syrup
Ananás em calda | Pineapple in syrup
Puré de fruta em saqueta | Fruit purée pouch
Ameixas secas | Prunes
Alperces secos | Dried apricots
Figos secos | Dried figs
Arandos secos | Dried cranberries''',
'veg': '''Batatas | Potatoes
Batata nova | New potatoes
Cebola roxa | Red onions
Alho-francês | Leeks
Nabos | Turnips
Nabiças | Turnip leaves
Couve lombarda | Savoy cabbage
Couve roxa | Red cabbage
Couve coração | Pointed cabbage
Couve portuguesa | Portuguese cabbage
Agrião | Watercress
Rúcula | Rocket
Canónigos | Lamb's lettuce
Salada embalada | Bagged salad
Tomate cherry | Cherry tomatoes
Rabanetes | Radishes
Gengibre | Ginger
Salsa | Parsley
Coentros | Coriander
Hortelã | Mint
Manjericão | Basil
Cebolinho | Chives
Funcho | Fennel
Alcachofras | Artichokes
Rebentos de soja | Bean sprouts
Legumes para sopa | Soup vegetables
Legumes congelados | Frozen vegetables
Espinafres congelados | Frozen spinach
Brócolos congelados | Frozen broccoli
Batatas fritas congeladas | Frozen chips
Milho em lata | Canned sweetcorn
Cogumelos em lata | Canned mushrooms
Tomate pelado em lata | Canned peeled tomatoes
Tomate triturado | Crushed tomatoes
Polpa de tomate | Tomato pulp
Concentrado de tomate | Tomato paste
Puré de batata instantâneo | Instant mash''',
'meat': '''Frango inteiro | Whole chicken
Asas de frango | Chicken wings
Pernas de frango | Chicken legs
Espetadas de frango | Chicken skewers
Bifes de peru | Turkey steaks
Perna de peru | Turkey leg
Carne picada de porco | Minced pork
Carne picada mista | Mixed minced meat
Carne para estufar | Stewing beef
Carne para cozer | Boiling beef
Bifes de novilho | Beef steaks
Picanha | Rump cap (picanha)
Entrecosto | Pork ribs
Entremeada | Pork belly
Febras de porco | Pork cutlets
Secretos de porco preto | Iberian pork secretos
Bifanas | Pork bifana steaks
Leitão | Suckling pig
Coelho | Rabbit
Pato | Duck
Cabrito | Kid goat
Iscas | Liver
Hambúrgueres frescos | Fresh burgers
Almôndegas | Meatballs
Salsichas frescas | Fresh sausages
Salsichas em lata | Canned frankfurters
Linguiça | Linguiça sausage
Paio | Paio sausage
Farinheira | Farinheira sausage
Salame | Salami
Salpicão | Salpicão sausage
Mortadela | Mortadella
Toucinho | Fatback
Presunto fatiado | Sliced cured ham
Peito de frango fatiado | Sliced chicken breast
Bacon em cubos | Bacon cubes
Paté de fígado | Liver pâté''',
'fish': '''Bacalhau seco | Dried salt cod
Bacalhau desfiado | Shredded cod
Dourada | Sea bream
Robalo | Sea bass
Carapaus | Horse mackerel
Sardinhas frescas | Fresh sardines
Truta | Trout
Linguado | Sole
Peixe-espada preto | Black scabbardfish
Peixe-espada branco | Silver scabbardfish
Tamboril | Monkfish
Corvina | Meagre
Raia | Skate
Maruca | Ling
Medalhões de pescada | Hake medallions
Filetes de peixe | Fish fillets
Choco | Cuttlefish
Amêijoas | Clams
Mexilhões | Mussels
Berbigão | Cockles
Sapateira | Brown crab
Gambas | King prawns
Miolo de camarão | Peeled prawns
Delícias do mar | Crab sticks
Douradinhos | Fish fingers
Sardinhas em tomate | Sardines in tomato
Filetes de cavala em lata | Canned mackerel fillets
Filetes de anchova | Anchovy fillets
Paté de atum | Tuna spread
Paté de sardinha | Sardine spread
Mistura para paelha | Seafood mix''',
'egg': '''Ovos (dúzia) | Eggs (dozen)
Ovos (meia dúzia) | Eggs (half dozen)
Ovos biológicos | Organic eggs
Ovos de codorniz | Quail eggs''',
'dairy': '''Leite sem lactose | Lactose-free milk
Leite achocolatado | Chocolate milk
Leite em pó | Powdered milk
Leite do dia | Fresh milk
Iogurtes de aromas | Flavoured yoghurts
Iogurtes com pedaços | Fruit yoghurts
Iogurtes líquidos | Drinking yoghurts
Iogurtes de proteína | Protein yoghurts
Iogurte skyr | Skyr
Kefir | Kefir
Bifidus | Bifidus yoghurt
Queijo ralado | Grated cheese
Queijo fatiado | Sliced cheese
Queijo da Serra | Serra da Estrela cheese
Queijo de Azeitão | Azeitão cheese
Queijo da Ilha | São Jorge cheese
Queijo de cabra | Goat cheese
Queijo de ovelha | Sheep cheese
Queijo brie | Brie
Queijo camembert | Camembert
Queijo gouda | Gouda
Queijo emmental | Emmental
Queijo mascarpone | Mascarpone
Queijo fundido em triângulos | Cheese triangles
Requeijão | Requeijão (ricotta-style)
Manteiga sem sal | Unsalted butter
Natas para bater | Whipping cream
Natas de soja | Soya cream
Leite evaporado | Evaporated milk''',
'legume': '''Grão em lata | Canned chickpeas
Feijão em lata | Canned beans
Feijão-frade | Black-eyed beans
Feijão manteiga | Butter beans
Feijão seco | Dried beans
Favas | Broad beans
Ervilhas congeladas | Frozen peas
Seitan | Seitan
Tempeh | Tempeh
Soja texturizada | Textured soya
Hambúrgueres vegetais | Veggie burgers''',
'grain': '''Pão de forma | Sliced bread
Pão de Mafra | Mafra bread
Pão alentejano | Alentejo bread
Pão de centeio | Rye bread
Pão de sementes | Seeded bread
Pão de alho | Garlic bread
Pão ralado | Breadcrumbs
Pão de hambúrguer | Burger buns
Pão de cachorro | Hot dog buns
Pão pita | Pita bread
Pão sem glúten | Gluten-free bread
Baguete | Baguette
Papo-secos | Bread rolls
Bolo do caco | Bolo do caco
Tostas | Toasts
Gressinos | Breadsticks
Esparguete | Spaghetti
Macarrão | Macaroni
Penne | Penne
Espirais | Fusilli
Cotovelinhos | Elbow pasta
Aletria (massa) | Vermicelli
Massa para lasanha | Lasagne sheets
Massa para sopa | Soup pasta
Noodles | Noodles
Gnocchi | Gnocchi
Massa fresca recheada | Fresh filled pasta
Arroz agulha | Long grain rice
Arroz carolino | Carolino rice
Arroz basmati | Basmati rice
Arroz vaporizado | Parboiled rice
Arroz para risotto | Risotto rice
Cereais de pequeno-almoço | Breakfast cereal
Cereais de chocolate | Chocolate cereal
Muesli | Muesli
Papas de aveia | Porridge
Farinha de trigo | Wheat flour
Farinha com fermento | Self-raising flour
Farinha de milho | Corn flour
Farinha sem glúten | Gluten-free flour
Amido de milho (Maizena) | Cornflour (starch)
Fécula de batata | Potato starch
Farinha de mandioca | Cassava flour
Sêmola | Semolina
Massa folhada | Puff pastry
Massa quebrada | Shortcrust pastry
Massa de pizza | Pizza dough''',
'nuts': '''Avelãs | Hazelnuts
Pinhões | Pine nuts
Nozes-pecã | Pecans
Castanha-do-pará | Brazil nuts
Macadâmias | Macadamia nuts
Mistura de frutos secos | Mixed nuts
Sementes de abóbora | Pumpkin seeds
Sementes de sésamo | Sesame seeds
Coco ralado | Desiccated coconut
Farinha de amêndoa | Ground almonds
Pevides | Salted pumpkin seeds
Castanhas | Chestnuts''',
'fat': '''Azeite virgem extra | Extra virgin olive oil
Óleo de coco | Coconut oil
Óleo de milho | Corn oil
Óleo para fritar | Frying oil
Banha | Lard
Creme vegetal | Vegetable spread
Spray de cozinha | Cooking spray''',
'spice': '''Sal fino | Fine salt
Sal grosso | Coarse salt
Flor de sal | Sea salt flakes
Pimenta preta | Black pepper
Pimenta branca | White pepper
Colorau / pimentão-doce | Paprika
Massa de pimentão | Red pepper paste
Piri-piri | Piri-piri
Caril | Curry powder
Açafrão-das-índias (curcuma) | Turmeric
Açafrão | Saffron
Cominhos | Cumin
Canela em pó | Ground cinnamon
Paus de canela | Cinnamon sticks
Noz-moscada | Nutmeg
Cravinho | Cloves
Orégãos | Oregano
Tomilho | Thyme
Alecrim | Rosemary
Louro | Bay leaves
Ervas aromáticas secas | Dried herbs
Alho em pó | Garlic powder
Alho picado em frasco | Minced garlic in a jar
Caldos em cubo | Stock cubes
Caldo líquido | Liquid stock
Tempero para carne | Meat seasoning
Tempero para frango | Chicken seasoning
Vinagre de vinho | Wine vinegar
Vinagre balsâmico | Balsamic vinegar
Vinagre de sidra | Cider vinegar
Molho de soja | Soy sauce
Molho inglês | Worcestershire sauce
Molho barbecue | Barbecue sauce
Molho de tomate para massa | Pasta sauce
Molho pesto | Pesto
Molho bechamel | Béchamel sauce
Molho de alho | Garlic sauce
Molho cocktail | Cocktail sauce
Molho agridoce | Sweet and sour sauce
Molho para salada | Salad dressing
Leite de coco | Coconut milk
Fermento em pó | Baking powder
Fermento de padeiro | Baker's yeast
Bicarbonato de sódio alimentar | Baking soda
Gelatina em folhas | Gelatine leaves
Essência de baunilha | Vanilla extract
Corante alimentar | Food colouring
Alcaparras | Capers
Pickles | Pickles
Azeitonas recheadas | Stuffed olives''',
'sweet': '''Rebuçados de fruta | Fruit boiled sweets
Rebuçados de mentol | Menthol sweets
Rebuçados de mel | Honey sweets
Rebuçados Dr. Bayard | Dr. Bayard cough sweets
Rebuçados sem açúcar | Sugar-free sweets
Rebuçados de leite | Milk caramels
Rebuçados da Régua | Régua boiled sweets
Rebuçados de ovo | Egg sweets (Portalegre)
Chupa-chupas | Lollipops
Pastilhas elásticas | Chewing gum
Pastilhas de mentol | Mints
Gomas de ursinhos | Gummy bears
Gomas ácidas | Sour gummies
Gomas de cola | Cola bottle gummies
Gomas de tijolo | Sour bricks
Gomas em tiras | Sour belts
Gomas sem gelatina | Gelatine-free gummies
Gomas a peso | Pick and mix sweets
Alcaçuz | Liquorice
Peta zetas | Popping candy
Algodão doce | Candy floss
Amêndoas da Páscoa | Easter sugared almonds
Amêndoas de chocolate | Chocolate almonds
Ovos de chocolate | Chocolate eggs
Ovo com surpresa | Chocolate surprise egg
Coelho de chocolate | Chocolate bunny
Moedas de chocolate | Chocolate coins
Bombons | Chocolates (box)
Bombons de licor | Liqueur chocolates
Trufas de chocolate | Chocolate truffles
Tablete de chocolate | Chocolate bar
Tablete de chocolate com avelãs | Hazelnut chocolate bar
Tablete de chocolate sem açúcar | Sugar-free chocolate bar
Chocolate de culinária | Cooking chocolate
Pepitas de chocolate | Chocolate chips
Snack de chocolate | Chocolate snack bar
Sombrinhas de chocolate | Chocolate umbrellas
Regina de chocolate | Regina chocolate
Bolachas de chocolate | Chocolate biscuits
Bolachas recheadas | Sandwich biscuits
Bolachas digestivas | Digestive biscuits
Bolachas de manteiga | Butter biscuits
Bolachas torradas | Torrada biscuits
Bolachas belgas | Belgian biscuits
Bolachas de aveia | Oat biscuits
Bolachas de canela | Cinnamon biscuits
Bolachas de araruta | Arrowroot biscuits
Bolachas sem açúcar | Sugar-free biscuits
Línguas de gato | Langues de chat
Palitos la reine | Sponge fingers
Tubinhos de bolacha | Rolled wafers
Areias de Cascais | Areias biscuits
Broas de Natal | Christmas broas
Broas de mel | Honey broas
Biscoitos de limão | Lemon biscuits
Cavacas | Cavacas
Barquilhos | Wafer cones
Barras de cereais | Cereal bars
Barras de proteína | Protein bars
Queijadas de Sintra | Sintra queijadas
Pão de ló de Ovar | Ovar sponge cake
Bolo de mel da Madeira | Madeira honey cake
Bolo-rei escangalhado | Broken bolo-rei
Bolo mármore | Marble cake
Bolo inglês | Fruit loaf cake
Torta de laranja | Orange roll cake
Torta de Azeitão | Azeitão roll
Bolinhos embalados | Packaged mini cakes
Queques com pepitas | Chocolate chip muffins
Croissants embalados | Packaged croissants
Filipinos | Coated biscuit rings
Donuts embalados | Packaged doughnuts
Panquecas embaladas | Packaged pancakes
Panetone | Panettone
Torrão de Alicante | Hard almond nougat
Torrão de amendoim | Peanut brittle
Pinhoadas | Pine nut brittle
Doce de ovos | Egg cream (ovos moles)
Doce de abóbora | Pumpkin jam
Doce de tomate | Tomato jam
Compota de morango | Strawberry jam
Geleia | Fruit jelly spread
Goiabada | Guava paste
Doce de leite | Dulce de leche
Creme de barrar de chocolate | Chocolate spread
Mel de rosmaninho | Lavender honey
Xarope de ácer | Maple syrup
Xarope de agave | Agave syrup
Topping de chocolate | Chocolate topping
Topping de caramelo | Caramel topping
Gelatina em pó | Jelly powder
Gelatina pronta | Ready-to-eat jelly
Pudim em pó | Pudding mix
Pudim de proteína | Protein pudding
Mousse de chocolate em pó | Chocolate mousse mix
Mousse de manga | Mango mousse
Preparado para bolo | Cake mix
Preparado para panquecas | Pancake mix
Chantilly em spray | Whipped cream spray
Gelado em caixa | Ice cream tub
Gelados de pau | Ice lollies
Gelados de cone | Ice cream cones
Gelado de gelo | Freeze pops
Gelado sem açúcar | Sugar-free ice cream
Açúcar amarelo | Soft brown sugar
Açúcar mascavado | Muscovado sugar
Açúcar em pó | Icing sugar
Açúcar baunilhado | Vanilla sugar
Adoçante | Sweetener
Stevia | Stevia
Granulado de chocolate | Chocolate sprinkles
Chocolate em pó | Drinking chocolate powder
Cacau em pó | Cocoa powder
Calendário do Advento | Advent calendar''',
'drink': '''Água sem gás | Still water
Água com gás | Sparkling water
Garrafão de água | Large water bottle (5 L)
Água tónica | Tonic water
Água de coco | Coconut water
Cola sem açúcar | Sugar-free cola
Refrigerante de laranja | Orange soda
Refrigerante de limão | Lemon soda
Refrigerante de ananás | Pineapple soda
Refrigerante de maracujá | Passion fruit soda
Refrigerante de guaraná | Guaraná soda
Ginger ale | Ginger ale
Ice tea de limão | Lemon iced tea
Ice tea de pêssego | Peach iced tea
Néctar de pêssego | Peach nectar
Néctar de manga | Mango nectar
Sumo multifrutas | Mixed fruit juice
Sumo de ananás | Pineapple juice
Sumo de tomate | Tomato juice
Concentrado de sumo | Squash / cordial
Groselha | Redcurrant cordial
Bebida energética | Energy drink
Bebida isotónica | Sports drink
Kombucha | Kombucha
Bebida de aveia | Oat drink
Bebida de amêndoa | Almond drink
Bebida de arroz | Rice drink
Bebida de coco | Coconut drink
Café moído | Ground coffee
Café em grão | Coffee beans
Cápsulas de café | Coffee capsules
Café solúvel | Instant coffee
Descafeinado | Decaf coffee
Cevada solúvel | Instant barley drink
Chá preto | Black tea
Chá verde | Green tea
Chá de camomila | Chamomile tea
Chá de cidreira | Lemon balm tea
Chá de limão | Lemon tea
Tisana | Herbal tea
Cerveja sem álcool | Alcohol-free beer
Cerveja preta | Dark beer
Cerveja artesanal | Craft beer
Radler | Shandy (radler)
Sidra | Cider
Vinho rosé | Rosé wine
Vinho do Porto | Port wine
Vinho da Madeira | Madeira wine
Moscatel | Moscatel wine
Espumante | Sparkling wine
Champanhe | Champagne
Vinho para cozinhar | Cooking wine
Ginjinha | Ginjinha (cherry liqueur)
Licor Beirão | Licor Beirão
Aguardente | Aguardente
Gin | Gin
Vodka | Vodka
Rum | Rum
Whisky | Whisky
Vermute | Vermouth
Gelo | Ice''',
'fast': '''Batatas fritas onduladas | Ridged crisps
Batata palha | Potato sticks
Tiras de milho | Corn strips
Snacks de queijo | Cheese puffs
Snacks de fumado | Bacon-flavour snacks
Snacks de camarão | Prawn crackers
Snacks de lentilhas | Lentil crisps
Pipocas para micro-ondas | Microwave popcorn
Mistura de aperitivos | Party snack mix
Mini tostas | Mini toasts
Pizza congelada | Frozen pizza
Pizza fresca | Fresh pizza
Lasanha congelada | Frozen lasagne
Bacalhau com natas congelado | Frozen cod with cream
Rissóis congelados | Frozen rissoles
Croquetes congelados | Frozen croquettes
Pastéis de bacalhau congelados | Frozen cod cakes
Chamuças congeladas | Frozen samosas
Panados de frango | Breaded chicken
Cordon bleu | Cordon bleu
Refeição pronta | Ready meal
Sushi | Sushi
Sopa pronta | Ready-made soup
Sopa em pacote | Packet soup
Salada pronta | Ready-made salad
Sandes embalada | Packaged sandwich
Frango assado | Roast chicken
Guacamole | Guacamole
Molho para nachos | Nacho dip''',
'baby': '''Fraldas | Nappies
Fraldas-cueca | Nappy pants
Fraldas para piscina | Swim nappies
Toalhitas para bebé | Baby wipes
Leite de crescimento | Growing-up milk
Leite infantil | Infant formula
Papas para bebé | Baby cereal
Boiões de fruta | Fruit jars (baby)
Boiões de refeição | Meal jars (baby)
Creme para a muda da fralda | Nappy cream
Champô de bebé | Baby shampoo
Gel de banho de bebé | Baby wash
Creme de bebé | Baby cream
Óleo de bebé | Baby oil
Biberão | Baby bottle
Tetinas | Bottle teats
Chupeta | Dummy
Discos de amamentação | Nursing pads
Resguardos | Changing mats
Bolachas para bebé | Baby biscuits''',
'hygiene': '''Champô | Shampoo
Champô anticaspa | Anti-dandruff shampoo
Champô seco | Dry shampoo
Amaciador de cabelo | Conditioner
Máscara capilar | Hair mask
Gel de banho | Shower gel
Sabonete | Soap bar
Sabonete líquido | Liquid soap
Gel de higiene íntima | Intimate wash
Desodorizante roll-on | Roll-on deodorant
Desodorizante em spray | Spray deodorant
Pasta de dentes | Toothpaste
Escova de dentes | Toothbrush
Recargas de escova elétrica | Electric toothbrush heads
Fio dentário | Dental floss
Escovilhões | Interdental brushes
Elixir | Mouthwash
Creme hidratante | Body lotion
Creme de rosto | Face cream
Creme de mãos | Hand cream
Bálsamo labial | Lip balm
Protetor solar | Sunscreen
Pós-solar | After-sun
Água micelar | Micellar water
Gel de limpeza facial | Face wash
Discos de algodão | Cotton pads
Cotonetes | Cotton buds
Algodão | Cotton wool
Pensos higiénicos | Sanitary towels
Pensos diários | Panty liners
Tampões | Tampons
Copo menstrual | Menstrual cup
Cuecas para incontinência | Incontinence pants
Lâminas de barbear | Razor blades
Gilete descartável | Disposable razors
Espuma de barbear | Shaving foam
Gel de barbear | Shaving gel
Aftershave | Aftershave
Cera depilatória | Hair removal wax
Creme depilatório | Hair removal cream
Tinta para o cabelo | Hair dye
Laca | Hairspray
Gel de cabelo | Hair gel
Espuma para o cabelo | Hair mousse
Elásticos para o cabelo | Hair ties
Pente / escova de cabelo | Comb / hairbrush
Acetona | Nail polish remover
Verniz | Nail polish
Corta-unhas | Nail clippers
Lima de unhas | Nail file
Perfume | Perfume
Maquilhagem | Make-up
Esponja de banho | Bath sponge
Toalhitas húmidas | Wet wipes
Álcool-gel | Hand sanitiser''',
'pharm': '''Pensos rápidos | Plasters
Compressas | Gauze pads
Álcool etílico | Rubbing alcohol
Água oxigenada | Hydrogen peroxide
Soro fisiológico | Saline solution
Betadine | Antiseptic (povidone-iodine)
Ligaduras | Bandages
Termómetro | Thermometer
Máscaras | Face masks
Preservativos | Condoms
Lubrificante | Lubricant
Teste de gravidez | Pregnancy test
Vitaminas | Vitamins
Vitamina C | Vitamin C
Vitamina D | Vitamin D
Magnésio | Magnesium
Ómega 3 | Omega-3
Proteína em pó | Protein powder
Creatina | Creatine
Repelente de insetos | Insect repellent
Líquido para lentes | Contact lens solution
Paracetamol | Paracetamol
Ibuprofeno | Ibuprofen
Medicamentos da receita | Prescription medicines''',
'clean': '''Detergente da loiça | Washing-up liquid
Pastilhas para a máquina da loiça | Dishwasher tablets
Sal para a máquina da loiça | Dishwasher salt
Abrilhantador | Rinse aid
Detergente para a roupa | Laundry detergent
Cápsulas para a roupa | Laundry capsules
Detergente para roupa delicada | Delicates detergent
Amaciador da roupa | Fabric softener
Tira-nódoas | Stain remover
Lixívia | Bleach
Lava-tudo | All-purpose cleaner
Limpa-vidros | Glass cleaner
Desengordurante | Degreaser
Limpeza de casa de banho | Bathroom cleaner
Gel para a sanita | Toilet cleaner
Bloco para a sanita | Toilet block
Anticalcário | Limescale remover
Limpa-fornos | Oven cleaner
Limpa-móveis | Furniture polish
Limpa-chão | Floor cleaner
Desentupidor de canos | Drain unblocker
Vinagre de limpeza | Cleaning vinegar
Amoníaco | Ammonia
Desinfetante | Disinfectant
Ambientador | Air freshener
Esfregões | Scouring pads
Esponjas da loiça | Dish sponges
Palha de aço | Steel wool
Panos de microfibras | Microfibre cloths
Panos do pó | Dusters
Luvas de borracha | Rubber gloves
Vassoura | Broom
Pá do lixo | Dustpan
Esfregona | Mop
Balde | Bucket
Recargas de mopa | Mop refills
Sacos do lixo | Bin bags
Sacos de aspirador | Vacuum bags
Inseticida | Insect spray
Armadilhas para baratas | Cockroach traps
Antitraças | Moth repellent''',
'paper': '''Papel higiénico | Toilet paper
Papel higiénico húmido | Moist toilet tissue
Rolo de cozinha | Kitchen roll
Guardanapos | Napkins
Lenços de papel | Tissues
Papel de alumínio | Aluminium foil
Película aderente | Cling film
Papel vegetal | Baking paper
Sacos de congelação | Freezer bags
Sacos com fecho | Zip bags
Filtros de café | Coffee filters
Palitos | Toothpicks
Copos descartáveis | Disposable cups
Pratos descartáveis | Disposable plates
Talheres descartáveis | Disposable cutlery
Palhinhas | Straws
Toalha de papel | Paper tablecloth''',
'pet': '''Ração para cão | Dog food (dry)
Comida húmida para cão | Dog food (wet)
Snacks para cão | Dog treats
Ossos para cão | Dog chews
Sacos para dejetos | Dog waste bags
Resguardos para cão | Puppy pads
Champô para cão | Dog shampoo
Ração para gato | Cat food (dry)
Comida húmida para gato | Cat food (wet)
Snacks para gato | Cat treats
Areia para gato | Cat litter
Antiparasitário | Flea and tick treatment
Feno | Hay
Ração para porquinho-da-índia | Guinea pig pellets
Aparas para gaiola | Cage bedding
Comida para pássaros | Bird food
Comida para peixes | Fish food''',
'home': '''Lâmpadas | Light bulbs
Pilhas AA | AA batteries
Pilhas AAA | AAA batteries
Velas | Candles
Velas de aniversário | Birthday candles
Fósforos | Matches
Isqueiro | Lighter
Acendalhas | Firelighters
Carvão | Charcoal
Extensão elétrica | Extension lead
Fita-cola | Sticky tape
Cola | Glue
Canetas | Pens
Lápis | Pencils
Cadernos | Notebooks
Papel de impressora | Printer paper
Papel de embrulho | Wrapping paper
Cartão de aniversário | Birthday card
Cabides | Hangers
Molas da roupa | Clothes pegs
Caixas para alimentos | Food containers
Panos da loiça | Tea towels
Toalhas de banho | Bath towels
Lençóis | Bed sheets
Almofada | Pillow
Collants | Tights
Meias | Socks
Roupa interior | Underwear
Flores | Flowers
Plantas | Plants
Terra para vasos | Potting soil
Adubo | Fertiliser
Sementes para a horta | Garden seeds
Água destilada | Distilled water
Líquido limpa-para-brisas | Windscreen washer fluid
Pastilhas anti-humidade | Moisture absorber
Saco reutilizável | Reusable shopping bag
Revista / jornal | Magazine / newspaper''',
}
AISLES = ['fruit', 'veg', 'meat', 'fish', 'egg', 'dairy', 'legume', 'grain', 'nuts', 'fat', 'spice', 'sweet', 'drink', 'fast', 'baby', 'hygiene', 'pharm', 'clean', 'paper', 'pet', 'home']
def items():
    for a in AISLES:
        for l in ITEMS[a].splitlines():
            pt, en = (x.strip() for x in l.split('|')); yield a, pt, en
if __name__ == '__main__':
    l = list(items()); names = [x[1] for x in l]
    assert set(AISLES) == set(ITEMS) and len(set(names)) == len(names), [n for n in names if names.count(n) > 1]
    print(len(l), {a: sum(x[0] == a for x in l) for a in AISLES})
