package com.cavylife

// ---- What a food is, from its name: a drink (shown in ml), sweet, or salty ----

private val DRINK = Regex("\\b(leite|bebida|sumo|nectar|nectarissimo|refrigerante|coca|cola|cerveja|vinho|cafe|cha|agua|galao|garoto|sangria|imperial|limonada|smoothie|batido|kefir|licor|" +
    "liquido|infusao|cappuccino|latte|sidra|tisana|kombucha|cocktail|gaspacho|milk|juice|drink|beer|wine|liqueur|coffee|tea|water|cider|milkshake|shake|lemonade|gin|vodka|whisky|rum|" +
    "espumante|champanhe|sumol|fanta|sprite|pepsi|powerade|red bull)\\b")
/** Words that mean it is not a drink, even with one of the words above (milk powder, bread with milk, tuna in water...). */
private val NOT_DRINK = Regex("\\b(po|soluvel|bolachas?|biscoitos?|pao|queijos?|cheese|cream|ovos?|creme|condensado|gelados?|sorvete|pudim|pate|vinagre|vinegar|barras?|cereais|mousse|gelatina|atum|em sumo|em agua|" +
    "natas?|manteiga|sopa|iogurtes? (?!liquido)|skyr|requeijao|fiambre|frango|peru|salsichas?|molho|sauce|bolos?|tarte|panquecas?|mel|marinad\\w+|temper\\w+|cubos|capsulas?|graos?|moido|saquetas?|powder|rolls?|" +
    "sobremesa|chourico|feijao|marisco|salmao|cavala|polvo|carne|lombo|alheira|papas?|flocos|muesli|granola|caramelos?|rebucados?|gomas|levedura|whey)\\b")
/** Solid when they stand with a drink word (milk chocolate, rice with milk), but fine in "Bebida de arroz". */
private val MAYBE_NOT = Regex("\\b(chocolates?|arroz)\\b")
private val SPIRIT = Regex("\\b(licor|liqueur|gin|vodka|whisky|rum)\\b")
private val BRAND = Regex("\\s*\\([^)]*\\)$")

/** The name as it is on the packet, with the brand: the rules here were made for it, not for a translation. */
private fun Food.packet() = if (orig.isBlank()) pt.ifBlank { en } else orig + (BRAND.find(pt)?.value ?: "")

/** A drink: named like one, and not concentrated (powders and biscuits have far more kcal). */
fun liquid(f: Food): Boolean {
    val n = norm(f.packet()).replace(BRAND, "")
    if (!DRINK.containsMatchIn(n) || NOT_DRINK.containsMatchIn(n)) return false
    if (MAYBE_NOT.containsMatchIn(n) && "bebida" !in n && "drink" !in n) return false
    return f.k <= 110 || SPIRIT.containsMatchIn(n)
}

/** shortcut: 1 ml counts as 1 g (at most 5 % off for juice, milk and wine); store a density per food if that ever matters. */
fun foodUnit(f: Food?) = if (f != null && liquid(f)) "ml" else "g"

private val SALTY = Regex("\\b(chips|batatas? fritas?|batata palha|nachos?|doritos|pringles|lays|lay's|ruffles|cheetos|tremocos?|salgad[oa]s?|com sal|rissol|rissois|croquetes?|empadas?|folhados?|chamucas?|" +
    "(pastel|pasteis|bolinhos?) (/ bolinho )?de (bacalhau|chaves|massa)|pipocas?|azeitonas?|agua e sal|crackers?|snacks?|pretzels?|coxinhas?|pao de (queijo|camarao)|quiche|pickles?|amendoins cobertos|" +
    "croissant misto|tosta mista|aperitivos?|pataniscas?|bifana|prego no pao|salty|crisps|popcorn)\\b")
private val NOT_SALTY = Regex("\\b(choco|chocolates?|doces?|caramel\\w*|sem sal|baixo teor de sal|azeite|manteiga|mel|morango|maca|banana|fruta|canela|acucar|iogurte|barritas?|barras?|queijo fresco|oleo|" +
    "frutos vermelhos|baunilha|coco|gelado|atum|conserva|bife|mortadela|wrap|hummus)\\b")

/** The Sweets ([sweet]) and Salty lists of the food picker. */
fun inTaste(f: Food, sweet: Boolean): Boolean {
    if (sweet) return f.group == "sweet" && !liquid(f)
    val n = norm(f.packet()) // with the brand: "Original (Pringles)"
    return f.group !in setOf("sweet", "fruit", "dairy") && SALTY.containsMatchIn(n) && !NOT_SALTY.containsMatchIn(n) && !liquid(f)
}
