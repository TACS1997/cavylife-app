package com.cavylife

/** Equipment a place can have, one tick each (more specific than the database's 12 types). Order = order on screen. */
val GEAR = listOf(
    "body", "dumbbells", "barbell", "rack", "bench", "ez_bar", "kettlebells", "bands", "pullup_bar", "dip_bars",
    "cable", "lat_pulldown", "row_machine", "chest_press", "shoulder_press", "pec_deck", "leg_press", "hack_squat",
    "leg_curl", "leg_extension", "hip_machine", "calf_machine", "smith", "glute_machine", "other_machines",
    "med_ball", "exercise_ball", "foam_roll", "treadmill", "bike", "rower", "elliptical", "stairs", "other",
    // 1.3
    "plate_loaded", "landmine", "belt_squat", "assisted_machine", "rotary_torso", "preacher", "ghd", "reverse_hyper", "back_ext", "seated_calf",
    "cable_rope", "cable_vbar", "cable_handle", "ankle_strap",
    "trx", "sliders", "ab_wheel", "sandbag", "battle_ropes", "plyo_box", "sled",
)

/** Places saved before 1.3 get the new, more specific gear that what they had already covered, so no exercise disappears. */
fun addGear13(eq: Set<String>): Set<String> {
    val add = mutableSetOf<String>()
    if ("cable" in eq) add += listOf("cable_rope", "cable_vbar", "cable_handle", "ankle_strap")
    if ("other" in eq) add += listOf("trx", "sliders", "ab_wheel", "sandbag", "battle_ropes", "plyo_box", "sled", "back_ext")
    if ("other_machines" in eq) add += listOf("plate_loaded", "belt_squat", "assisted_machine", "rotary_torso", "ghd", "reverse_hyper")
    if ("bench" in eq) add += "preacher"
    if ("calf_machine" in eq) add += "seated_calf"
    if ("barbell" in eq) add += "landmine"
    return eq + add
}

/** Places saved by 0.6 used database equipment names: turn them into gear ids. */
fun migrateGear(old: Set<String>): Set<String> {
    if (old.all { it in GEAR }) return old
    val m = mapOf(
        "body only" to listOf("body", "pullup_bar", "dip_bars"), "dumbbell" to listOf("dumbbells", "bench"),
        "barbell" to listOf("barbell", "rack", "bench"), "e-z curl bar" to listOf("ez_bar"), "kettlebells" to listOf("kettlebells"),
        "cable" to listOf("cable", "lat_pulldown"), "bands" to listOf("bands"), "medicine ball" to listOf("med_ball"),
        "exercise ball" to listOf("exercise_ball"), "foam roll" to listOf("foam_roll"), "other" to listOf("other"),
        "machine" to listOf("row_machine", "chest_press", "shoulder_press", "pec_deck", "leg_press", "hack_squat", "leg_curl",
            "leg_extension", "hip_machine", "calf_machine", "smith", "glute_machine", "other_machines", "treadmill", "bike", "rower", "elliptical", "stairs"),
    )
    return old.flatMap { m[it] ?: listOf(it) }.filter { it in GEAR }.toSet() + "body"
}

/** What an exercise needs: every group must have at least one of its items at the place. */
fun gearFor(e: Ex): List<Set<String>> {
    e.needs?.let { return it }
    val n = e.name.lowercase()
    fun has(vararg w: String) = w.any { it in n }
    val g = mutableListOf<Set<String>>()
    fun need(vararg s: String) { g += s.toSet() }
    when (e.equipment) {
        "body only" -> {
            if (has("pull-up", "pullup", "pull up", "chin-up", "chin up", "chins", "muscle up", "hanging")) need("pullup_bar")
            else if (has("dip") && !has("bench dip")) need("dip_bars")
            if (has("bench") && !has("bench sprint")) need("bench")
        }
        "dumbbell" -> need("dumbbells")
        "barbell" -> {
            need("barbell")
            if (has("squat") && !has("box squat", "squat to a bench")) need("rack", "smith")
        }
        "e-z curl bar" -> need("ez_bar")
        "kettlebells" -> need("kettlebells")
        "bands" -> need("bands")
        "medicine ball" -> need("med_ball")
        "exercise ball" -> need("exercise_ball")
        "foam roll" -> need("foam_roll")
        "cable" -> when {
            has("pulldown") -> need("lat_pulldown", "cable")
            has("seated cable row", "seated one-arm cable") -> need("row_machine", "cable")
            else -> need("cable")
        }
        "machine" -> need(when {
            has("treadmill") -> "treadmill"; has("bicycling", "recumbent") -> "bike"; has("rowing, stationary") -> "rower"
            has("elliptical") -> "elliptical"; has("stairmaster", "step mill") -> "stairs"; has("smith") -> "smith"
            has("leg press") -> "leg_press"; has("hack squat") -> "hack_squat"; has("leg curl") -> "leg_curl"
            has("leg extension") -> "leg_extension"; has("abductor", "adductor") -> "hip_machine"; has("calf") -> "calf_machine"
            has("butterfly", "machine flyes") -> "pec_deck"; has("chest press", "bench press") -> "chest_press"
            has("shoulder press", "military") -> "shoulder_press"; has("row") -> "row_machine"; has("dip") -> "dip_bars"
            else -> "other_machines"
        })
        else -> need("other")
    }
    // Free weights on a bench (a preacher curl needs the preacher bench instead).
    if (e.equipment in setOf("dumbbell", "barbell", "e-z curl bar") && has("bench", "incline", "decline", "lying", "seated") && !has("preacher") &&
        !has("bench sprint", "lying against")) need("bench")
    textNeeds(e).forEach { if (it !in g) g += it }
    // 1.3: more specific gear. "Instead of" replaces a catch-all need (other / other machines); attachments come on top of the cable.
    fun instead(gear: String) { g.removeAll { it == setOf("other") || it == setOf("other_machines") || it == setOf("bench") }; need(gear) }
    when {
        has("preacher") -> { g.removeAll { it == setOf("other_machines") }; need("preacher") }
        has("suspended", "with straps", "trx") -> instead("trx")
        has("slide", "slider", "glider") -> instead("sliders")
        has("ab roller", "ab wheel") -> instead("ab_wheel")
        has("sandbag") -> instead("sandbag")
        has("battling rope", "battle rope") -> instead("battle_ropes")
        has("box jump", "box skip", "box shuffle", "high box") -> instead("plyo_box")
        has("sled", "prowler") && !has("sledgehammer") -> instead("sled")
        has("glute ham") && e.equipment == "machine" -> instead("ghd")
        has("reverse hyperextension") -> instead("reverse_hyper")
        has("hyperextensions (back") -> instead("back_ext")
        has("landmine", "t-bar row with handle") -> need("landmine")
        e.equipment == "cable" && has("rope", "face pull") -> need("cable_rope")
        e.equipment == "cable" && has("v-bar") -> need("cable_vbar")
        e.equipment == "cable" && has("one-arm", "one arm", "single-arm", "single arm") -> need("cable_handle")
        e.equipment == "cable" && has("kickback", "ankle") -> need("ankle_strap")
    }
    // Lever (plate-loaded) machines and the seated calf raise work on either kind of machine.
    if (e.equipment == "machine" && has("leverage", "lever ")) g.replaceAll { if (it.size == 1 && it.first() != "plate_loaded") it + "plate_loaded" else it }
    if (e.equipment == "machine" && has("seated calf")) g.replaceAll { if (it == setOf("calf_machine")) it + "seated_calf" else it }
    return g
}

/**
 * Gear the steps say to use, which the name does not show: lying on a bench, lifting the bar from a rack, hanging from a
 * pull-up bar… Sentences that only offer it as one option ("a box or a bench", "a belt, rope or band", "if you…") are skipped.
 */
fun textNeeds(e: Ex): List<Set<String>> {
    val n = e.name.lowercase()
    val out = mutableListOf<Set<String>>()
    fun need(vararg s: String) { if (s.toSet() !in out) out += s.toSet() }
    if ("band" in n && "it band" !in n) need("bands")
    val machine = e.equipment == "machine" && "smith" !in n
    val optional = Regex("""\b(if you|alternatively|can also|could also|can be|such as|like (a|that)|or other|either standing|or the floor|tip:|best performed .* easier|instead)\b|^tip""")
    for (raw in e.instructions.flatMap { it.split(Regex("""(?<=[.!?])\s+""")) }) {
        val s = raw.lowercase()
        if (optional.containsMatchIn(s)) continue
        // A bench to lie, sit or lean on (a box, step or platform does as well when the steps offer one).
        val bench = s.replace(Regex("""(preacher|hyperextension|leg raise) bench|bench of a|bench press|bench sprint"""), "")
        if (!machine && "preacher" !in n && Regex("""\bbench""").containsMatchIn(bench) &&
            !Regex("""\b(ground|floor)\b[^.]{0,25}\bor\b""").containsMatchIn(bench)) {
            if (Regex("""\b(box|boxes|step|platform|chair)\b[^.]{0,25}\bor\b|\bor\b[^.]{0,25}\b(box|boxes|step|platform|chair)\b""").containsMatchIn(bench))
                need("bench", "plyo_box") else need("bench")
        }
        // A rack holding the bar (the Smith machine has its own; "racked on the shoulders" is a lifting position).
        if (!machine && "smith" !in n && Regex("""(from|out of|off|in|into|inside|on|onto|to) (the |a )?(power |squat )?rack\b|\bunrack|j-hooks|(middle|base|top) of the rack""").containsMatchIn(s.replace("away from the rack", "")))
            if (e.equipment == "barbell") need("rack") else need("rack", "smith")
        if (Regex("""\b(a|the|low|high) (box|boxes)\b|\bboxes\b""").containsMatchIn(s) && e.equipment != "machine") need("plyo_box", "bench")
        if (Regex("""pull-?up bar|chin[- ]up bar""").containsMatchIn(s)) need("pullup_bar")
        if ("parallel bars" in s) need("dip_bars")
        if (Regex("""exercise ball|stability ball|swiss ball""").containsMatchIn(s) && e.equipment != "exercise ball") need("exercise_ball")
    }
    // Steps that offer a box or a bench elsewhere: either does for the whole exercise.
    if (setOf("bench", "plyo_box") in out) out.remove(setOf("bench"))
    return out
}

fun gearOk(e: Ex, place: Set<String>) = gearFor(e).all { grp -> grp.any { it in place } }

private fun m(id: String, name: String, primary: String, secondary: List<String>, eq: String, gear: String, force: String, mech: String, steps: List<String>) =
    Ex("cl_$id", name, force, "beginner", mech, eq, listOf(primary), secondary, steps, "strength", emptyList(), listOf(setOf(gear)))

/** A walk or run outside, to put in any workout (no gear needed). */
val OUTDOOR_CARDIO = listOf(
    Ex("cl_outdoor_walk", "Walking, Outdoor", null, "beginner", null, "body only", listOf("quadriceps"), listOf("calves", "glutes", "hamstrings"),
        listOf("Walk at a brisk pace: you can talk, but not sing.", "Stand tall, swing your arms and land on your heels, rolling to the toes."), "cardio", emptyList(), emptyList()),
    Ex("cl_outdoor_run", "Running, Outdoor", null, "beginner", null, "body only", listOf("quadriceps"), listOf("calves", "glutes", "hamstrings"),
        listOf("Start with a few minutes of easy jogging.", "Run at a pace you could keep for the whole time; short steps, relaxed shoulders.", "Slow to a walk for the last minutes."), "cardio", emptyList(), emptyList()),
)

/** Common gym machines and cable moves missing from free-exercise-db (no photos: the cavy shows the move). */
val BUILTIN_EXERCISES = listOf(
    m("assisted_pullup", "Assisted Pull-Up Machine", "lats", listOf("biceps", "middle back"), "machine", "assisted_machine", "pull", "compound",
        listOf("Kneel or stand on the pad and pick a counterweight.", "Grip the handles a bit wider than your shoulders.", "Pull your chest up towards the handles, then lower slowly.")),
    m("assisted_dip", "Assisted Dip Machine", "triceps", listOf("chest", "shoulders"), "machine", "assisted_machine", "push", "compound",
        listOf("Kneel on the pad and hold the dip handles.", "Bend your elbows to lower your body until upper arms are level.", "Push back up without locking the elbows hard.")),
    m("hip_thrust_machine", "Hip Thrust Machine", "glutes", listOf("hamstrings"), "machine", "glute_machine", "push", "compound",
        listOf("Sit with your upper back on the pad and the belt over your hips.", "Drive through your heels and lift the hips until your body is straight.", "Squeeze the glutes at the top, then lower with control.")),
    m("glute_kickback_machine", "Glute Kickback Machine", "glutes", listOf("hamstrings"), "machine", "glute_machine", "push", "isolation",
        listOf("Lean on the chest pad and put one foot on the platform.", "Push the leg back and up by squeezing the glute.", "Return slowly; finish all reps, then switch legs.")),
    m("lateral_raise_machine", "Lateral Raise Machine", "shoulders", emptyList(), "machine", "other_machines", "push", "isolation",
        listOf("Sit with your arms against the pads.", "Raise your arms out to the sides up to shoulder height.", "Lower slowly.")),
    m("torso_rotation", "Torso Rotation Machine", "abdominals", emptyList(), "machine", "rotary_torso", "pull", "isolation",
        listOf("Sit and hold the handles, chest against the pad.", "Turn your torso to one side using your waist, not your arms.", "Return slowly; do both sides.")),
    m("belt_squat", "Belt Squat", "quadriceps", listOf("glutes", "hamstrings"), "machine", "belt_squat", "push", "compound",
        listOf("Attach the belt around your hips and stand on the platform.", "Squat down keeping your chest up.", "Stand back up by pushing through your feet.")),
    m("pendulum_squat", "Pendulum Squat", "quadriceps", listOf("glutes"), "machine", "hack_squat", "push", "compound",
        listOf("Stand with your back on the pad and shoulders under the pads.", "Bend the knees and lower as deep as comfortable.", "Push back up through the whole foot.")),
    m("pullover_machine", "Pullover Machine", "lats", listOf("chest"), "machine", "other_machines", "pull", "isolation",
        listOf("Sit with your elbows on the pads behind your head.", "Pull the elbows down towards your waist.", "Let them go back up slowly.")),
    m("back_extension_machine", "Back Extension Machine", "lower back", listOf("glutes", "hamstrings"), "machine", "back_ext", "pull", "isolation",
        listOf("Sit with the pad on your upper back.", "Lean back by extending your spine and hips.", "Return forward slowly.")),
    m("chest_supported_row", "Chest-Supported Row Machine", "middle back", listOf("lats", "biceps"), "machine", "row_machine", "pull", "compound",
        listOf("Rest your chest on the pad and grab the handles.", "Pull the handles to your sides, squeezing the shoulder blades.", "Stretch forward slowly.")),
    m("seated_row_machine", "Seated Row Machine", "middle back", listOf("lats", "biceps"), "machine", "row_machine", "pull", "compound",
        listOf("Sit tall with feet on the platform and grab the handles.", "Row the handles to your belly, elbows close.", "Return with straight arms, keeping your back tall.")),
    m("lat_pulldown_machine", "Lat Pulldown Machine", "lats", listOf("biceps", "middle back"), "machine", "lat_pulldown", "pull", "compound",
        listOf("Sit with your thighs under the pads and grab the bar wide.", "Pull the bar to your upper chest, leaning back a little.", "Let it rise slowly until your arms are straight.")),
    m("chest_press_machine", "Chest Press Machine", "chest", listOf("triceps", "shoulders"), "machine", "chest_press", "push", "compound",
        listOf("Sit with the handles at chest height.", "Push the handles forward until your arms are almost straight.", "Bring them back slowly.")),
    m("pec_deck", "Pec Deck Fly", "chest", listOf("shoulders"), "machine", "pec_deck", "push", "isolation",
        listOf("Sit with your back flat and arms on the pads or handles.", "Bring your arms together in front of your chest.", "Open them slowly to a stretch.")),
    m("rear_delt_machine", "Rear Delt Fly Machine", "shoulders", listOf("middle back"), "machine", "pec_deck", "pull", "isolation",
        listOf("Sit facing the pad and hold the handles in front of you.", "Open your arms back in a wide arc.", "Return slowly.")),
    m("captains_chair", "Captain's Chair Knee Raise", "abdominals", emptyList(), "body only", "dip_bars", "pull", "isolation",
        listOf("Rest your forearms on the pads, back against the pad.", "Raise your knees towards your chest.", "Lower slowly without swinging.")),
    m("cable_lateral_raise", "Standing Cable Lateral Raise", "shoulders", emptyList(), "cable", "cable", "push", "isolation",
        listOf("Stand side-on to a low pulley and hold the handle with the far hand.", "Raise the arm out to the side to shoulder height.", "Lower slowly; switch sides.")),
    m("cable_kickback", "Cable Triceps Kickback", "triceps", emptyList(), "cable", "cable", "push", "isolation",
        listOf("Hinge forward holding a low pulley handle, elbow at your side.", "Straighten your arm back.", "Bend it back slowly; switch sides.")),
    m("cable_glute_kickback", "Cable Glute Kickback", "glutes", listOf("hamstrings"), "cable", "cable", "push", "isolation",
        listOf("Attach an ankle strap to a low pulley.", "Kick the leg back by squeezing the glute, body still.", "Return slowly; switch legs.")),
    m("cable_fly_low_high", "Low-to-High Cable Fly", "chest", listOf("shoulders"), "cable", "cable", "push", "isolation",
        listOf("Stand between two low pulleys holding the handles.", "Sweep the hands up and together to chest height.", "Lower slowly.")),
    m("cable_squat", "Cable Goblet Squat", "quadriceps", listOf("glutes"), "cable", "cable", "push", "compound",
        listOf("Hold a rope from a low pulley at your chest.", "Squat down keeping the chest up.", "Stand back up.")),
    m("cable_pullthrough_rdl", "Cable Romanian Deadlift", "hamstrings", listOf("glutes", "lower back"), "cable", "cable", "pull", "compound",
        listOf("Hold a bar from a low pulley, feet hip-width.", "Push the hips back with soft knees, back flat.", "Stand tall squeezing the glutes.")),
    m("leg_press_calf", "Leg Press Calf Raise", "calves", emptyList(), "machine", "leg_press", "push", "isolation",
        listOf("Sit in the leg press with the balls of your feet on the platform edge.", "Push the platform with your toes.", "Lower your heels slowly for a stretch.")),
    m("march", "Marching / Jumping Jacks", "quadriceps", listOf("calves"), "body only", "body", "push", "compound",
        listOf("March on the spot, lifting the knees, or do easy jumping jacks.", "Swing your arms and breathe easily.", "Go faster as you warm up.")).copy(category = "cardio"),
)

val BUILTIN_PT = mapOf(
    "cl_outdoor_walk" to "Caminhada, ao ar livre", "cl_outdoor_run" to "Corrida, ao ar livre",
    "cl_assisted_pullup" to "Máquina de elevações assistidas", "cl_assisted_dip" to "Máquina de fundos assistidos",
    "cl_hip_thrust_machine" to "Máquina de hip thrust", "cl_glute_kickback_machine" to "Máquina de coice de glúteo",
    "cl_lateral_raise_machine" to "Máquina de elevação lateral", "cl_torso_rotation" to "Máquina de rotação do tronco",
    "cl_belt_squat" to "Agachamento com cinto", "cl_pendulum_squat" to "Agachamento pêndulo", "cl_pullover_machine" to "Máquina de pullover",
    "cl_back_extension_machine" to "Máquina de extensão lombar", "cl_chest_supported_row" to "Remada com apoio no peito",
    "cl_seated_row_machine" to "Máquina de remada sentado", "cl_lat_pulldown_machine" to "Máquina de puxada",
    "cl_chest_press_machine" to "Máquina de press de peito", "cl_pec_deck" to "Peck deck (aberturas)",
    "cl_rear_delt_machine" to "Máquina de deltoide posterior", "cl_captains_chair" to "Elevação de joelhos na cadeira romana",
    "cl_cable_lateral_raise" to "Elevação lateral de pé na polia", "cl_cable_kickback" to "Coice de tríceps na polia",
    "cl_cable_glute_kickback" to "Coice de glúteo na polia", "cl_cable_fly_low_high" to "Aberturas na polia de baixo para cima",
    "cl_cable_squat" to "Agachamento goblet na polia", "cl_cable_pullthrough_rdl" to "Peso morto romeno na polia",
    "cl_leg_press_calf" to "Gémeos na prensa", "cl_march" to "Marcha / polichinelos",
)

/** The user's own exercises as database entries. */
fun OwnEx.toEx() = Ex(id, name, if (kind == "isolation") "pull" else "push", "beginner", if (kind == "timed") null else kind,
    if (gear == "body") "body only" else "other", listOf(primary), secondary, steps.lines().filter { it.isNotBlank() },
    "strength", photo?.let { listOf("own:$it") } ?: emptyList(), listOf(setOf(gear)), timedOwn = kind == "timed")
