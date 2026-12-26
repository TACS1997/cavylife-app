package com.cavylife

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

// ---- How Shopping looks: a picture for each product and a colour for each section ----

private val AISLE_EMOJI = listOf("🍎", "🥦", "🍞", "🥩", "🐟", "🥚", "🥛", "🥫", "🥜", "🧈", "🧂", "🍫", "🍕", "🥤", "🍼", "🧴", "💊", "🧽", "🧻", "🐾", "🏠", "🛒")
fun aisleEmoji(a: String) = AISLE_EMOJI.getOrElse(AISLES.indexOf(a)) { "🛒" }

/** Words (no accents, both languages) -> picture. The first word of the name that has one decides: "pão de leite" is bread. */
private val PICTURES: Map<String, String> = listOf(
    "🍌" to "banana", "🍎" to "maca apple", "🍐" to "pera pear", "🍊" to "laranja tangerina clementina orange mandarin", "🍋" to "limao lima lemon lime", "🍉" to "melancia watermelon", "🍈" to "melao meloa melon",
    "🍇" to "uva grape", "🍓" to "morango strawberry", "🫐" to "mirtilo blueberry", "🍒" to "cereja cherry", "🍑" to "pessego nectarina alperce ameixa peach apricot plum", "🥭" to "manga mango papaia", "🍍" to "ananas abacaxi pineapple", "🥝" to "kiwi", "🥥" to "coco coconut", "🥑" to "abacate avocado",
    "🥦" to "brocolo broccoli couve-flor cauliflower", "🥕" to "cenoura carrot", "🍅" to "tomate tomato", "🥔" to "batata potato", "🧅" to "cebola onion", "🧄" to "alho garlic", "🥒" to "pepino curgete cucumber courgette zucchini", "🥬" to "alface couve espinafre repolho lettuce cabbage spinach rucula agriao", "🌽" to "milho corn", "🍆" to "beringela eggplant aubergine", "🌶️" to "malagueta piripiri chili", "🫑" to "pimento", "🍄" to "cogumelo mushroom", "🎃" to "abobora pumpkin", "🍠" to "batata-doce",
    "🍞" to "pao bread tosta toast broa", "🥐" to "croissant", "🥖" to "baguete baguette", "🍚" to "arroz rice", "🍝" to "massa esparguete pasta spaghetti macarrao", "🥣" to "cereais aveia granola muesli cereal oat papa", "🌯" to "tortilha wrap tortilla",
    "🍗" to "frango peru chicken turkey galinha", "🥩" to "bife vaca novilho vitela beef steak", "🥓" to "bacon presunto fiambre ham", "🌭" to "salsicha chourico linguica sausage", "🍔" to "hamburguer burger", "🐟" to "peixe salmao pescada dourada robalo bacalhau atum sardinha fish salmon tuna cod sardine", "🦐" to "camarao gambas shrimp prawn", "🐙" to "polvo lula octopus squid",
    "🥚" to "ovo egg", "🥛" to "leite milk", "🧀" to "queijo cheese requeijao", "🍶" to "iogurte yogurt yoghurt kefir", "🧈" to "manteiga margarina butter", "🫒" to "azeite azeitona olive", "🍯" to "mel honey", "🧂" to "sal salt", "🥜" to "amendoim noz amendoa caju avela peanut nut almond walnut", "🫘" to "feijao grao lentilha bean chickpea lentil",
    "🍫" to "chocolate cacau", "🍪" to "bolacha biscoito cookie biscuit", "🍬" to "goma rebucado caramelo gummy candy", "🍰" to "bolo cake", "🍦" to "gelado sorvete", "🍩" to "donut", "🍕" to "pizza", "🍿" to "pipoca popcorn", "🍟" to "fritas crisps chips", "🍲" to "sopa soup",
    "☕" to "cafe coffee", "🍵" to "cha tea", "💧" to "agua water", "🍷" to "vinho wine", "🍺" to "cerveja beer", "🧃" to "sumo juice nectar", "🍾" to "espumante champanhe",
    "🧻" to "higienico toilet guardanapo", "🪥" to "dentes toothpaste toothbrush dentifrico", "🧼" to "sabonete sabao soap", "🪒" to "gilete lamina razor", "🧺" to "roupa laundry amaciador", "🗑️" to "lixo bin", "💡" to "lampada bulb", "🔋" to "pilha battery", "🕯️" to "vela candle", "🐶" to "cao dog", "🐱" to "gato cat",
).flatMap { (e, w) -> w.split(' ').map { singular(it) to e } }.toMap()

/** Older phones do not have the newest pictures: they would show an empty box. */
private val paint = android.graphics.Paint()
private val known = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
private fun drawn(e: String) = known.getOrPut(e) { paint.hasGlyph(e) }

internal fun pictureOf(name: String): String? = norm(name).split(Regex("[^\\p{L}-]+")).firstNotNullOfOrNull { PICTURES[singular(it)] }
fun productEmoji(name: String, aisle: String): String = pictureOf(name)?.takeIf(::drawn) ?: aisleEmoji(aisle)

private fun hue(a: String) = Color(when (a) {
    "fruit" -> 0xFFFFC940; "veg", "legume" -> 0xFF7CC36A; "grain", "nuts" -> 0xFFD9A35B; "meat" -> 0xFFE8786B; "fish", "dairy", "clean" -> 0xFF7DB8E8
    "egg", "fat", "spice" -> 0xFFF2B84B; "sweet", "fast" -> 0xFFF0937C; "drink" -> 0xFFB98AD0; "baby", "hygiene", "pharm" -> 0xFF6FC7BC; else -> 0xFFB5A998
})

/** The section's colour, soft enough for the normal text on top, in light and dark. */
@Composable
fun aisleTint(a: String): Color = MaterialTheme.colorScheme.surfaceContainerHighest.let { lerp(it, hue(a), if (it.luminance() < 0.5f) 0.25f else 0.38f) }
