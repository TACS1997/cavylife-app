package com.cavylife

import androidx.compose.animation.core.LinearEasing
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * The animated cavy. With [tappable], a tap on the snout makes it squish and say how it feels;
 * too many pokes in a row and it gets angry for a few seconds.
 */
/** The app's own cavy, small and still: where an emoji would go (the hamster emoji looks like a rat on some phones). */
@Composable
fun MiniCavy(size: androidx.compose.ui.unit.Dp) {
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx() }
    val bmp = remember(px) { cavyBitmap(cavyLook(App.store.state.value, System.currentTimeMillis(), java.time.ZoneId.systemDefault()).copy(scene = false), px).asImageBitmap() }
    androidx.compose.foundation.Image(bmp, null, Modifier.size(size))
}

/** Once a day the morning stretch; a mealtime wheek at most every 2 hours (for the whole app, not per screen). */
private object CavyMemory { var morning: java.time.LocalDate? = null; var wheek = 0L }

@Composable
fun CavyView(look: CavyLook, modifier: Modifier = Modifier, tappable: Boolean = false, name: String = "", bubble: Boolean = true, alive: Boolean = tappable,
             force: Boolean = false, still: Boolean = false, onLongPress: (() -> Unit)? = null) {
    // Serious mode: no cavy, except where the cavy itself is the point (wardrobe, maker: [force]).
    if (LocalSerious.current && !force) return
    // [still]: one frame, no breathing loop (grids of many cavies, e.g. the wardrobe, lag when each redraws 60 times a second).
    val t = if (still) 0.3f else rememberInfiniteTransition(label = "cavy").animateFloat(
        0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart), label = "t",
    ).value
    var pokes by remember { mutableStateOf(listOf<Long>()) }
    var angryUntil by remember { mutableLongStateOf(0L) }
    var bubbleUntil by remember { mutableLongStateOf(0L) }
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var say by remember { mutableStateOf<Int?>(null) } // a line the cavy says instead of its feeling
    var ignoreUntil by remember { mutableLongStateOf(0L) } // poked far too much: back turned, taps do nothing
    var puffUntil by remember { mutableLongStateOf(0L) }
    var nibbleUntil by remember { mutableLongStateOf(0L) }
    val vctx = androidx.compose.ui.platform.LocalContext.current
    fun speak(res: Int, ms: Long = 3_500) { val now = System.currentTimeMillis(); say = res; bubbleUntil = now + ms; tick = now }
    val squish = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(angryUntil, bubbleUntil, puffUntil, nibbleUntil) { // clear the bubble / anger when their time is up
        while (System.currentTimeMillis() < maxOf(angryUntil, bubbleUntil, puffUntil, nibbleUntil)) { delay(250); tick = System.currentTimeMillis() }
        tick = System.currentTimeMillis()
        if (tick >= bubbleUntil) say = null
    }
    val shown = look.copy(angry = look.angry || tick < angryUntil || tick < puffUntil, puffed = tick < puffUntil, body = true) // in the app the cavy has its little body
    val puff by androidx.compose.animation.core.animateFloatAsState(if (shown.puffed) 1.15f else 1f, label = "puff")
    val feel = feeling(shown)
    // 3D moves (only the main, "alive" cavy): head turns, spin hops, leaning in; munching food while eating.
    val moves = alive && "moves" in look.fx
    val yaw = remember { Animatable(0f) }
    val hop = remember { Animatable(0f) }
    val spin = remember { Animatable(0f) }
    val lean = remember { Animatable(0f) }
    suspend fun spinHop() = kotlinx.coroutines.coroutineScope {
        launch { hop.animateTo(1f, tween(320, easing = androidx.compose.animation.core.LinearOutSlowInEasing)); hop.animateTo(0f, tween(300, easing = androidx.compose.animation.core.FastOutLinearInEasing)) }
        spin.snapTo(0f); spin.animateTo(360f, tween(620)); spin.snapTo(0f)
        squish.snapTo(0.9f); squish.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 500f))
    }
    suspend fun headTurn() {
        val dir = if (kotlin.random.Random.nextBoolean()) 1f else -1f
        yaw.animateTo(dir, tween(450)); delay(600); yaw.animateTo(-0.7f * dir, tween(600)); delay(450); yaw.animateTo(0f, tween(400))
    }
    val facing = remember { Animatable(1f) }
    suspend fun turnAround() { facing.animateTo(-facing.targetValue, tween(650)) } // with the little body: faces the other way
    suspend fun leanIn() { lean.animateTo(1f, tween(500)); delay(900); lean.animateTo(0f, tween(550)) }
    // Guinea pig things: popcorning (happy little jumps), grooming, sniffing about, flopping flat, nibbling, stretching.
    suspend fun popcorn() {
        repeat(3) { i -> kotlinx.coroutines.coroutineScope {
            launch { hop.animateTo(0.7f, tween(150)); hop.animateTo(0f, tween(170)) }
            yaw.animateTo(if (i % 2 == 0) 0.6f else -0.6f, tween(150))
        } }
        yaw.animateTo(0f, tween(200))
    }
    suspend fun groom() { lean.animateTo(0.5f, tween(400)); repeat(6) { yaw.animateTo(if (it % 2 == 0) 0.2f else -0.2f, tween(140)) }; yaw.animateTo(0f, tween(150)); lean.animateTo(0f, tween(400)) }
    suspend fun sniff() { lean.animateTo(0.35f, tween(300)); repeat(8) { yaw.animateTo(if (it % 2 == 0) 0.1f else -0.1f, tween(90)) }; yaw.animateTo(0f, tween(120)); lean.animateTo(0f, tween(350)) }
    suspend fun flop() { squish.animateTo(0.82f, tween(500)); delay(3_000); squish.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 300f)) }
    suspend fun stretch() { squish.animateTo(1.12f, tween(700)); delay(500); squish.animateTo(1f, tween(500)) }
    fun nibble(ms: Long = 5_000) { nibbleUntil = System.currentTimeMillis() + ms; tick = System.currentTimeMillis() }
    LaunchedEffect(moves, feel) {
        if (!moves) return@LaunchedEffect
        if (feel == Feeling.TROPHY) spinHop() // a record: celebrate right away
        val now0 = System.currentTimeMillis(); val h = java.time.LocalTime.now().hour; val today = java.time.LocalDate.now()
        if (morningHour(h) && CavyMemory.morning != today) { CavyMemory.morning = today; speak(R.string.cavy_morning); stretch() }
        else if (mealHour(h) && App.store.state.value.activeFast == null && now0 - CavyMemory.wheek > 2 * 3_600_000L) {
            CavyMemory.wheek = now0; Sounds.cavy(vctx, Sounds.Cavy.WHEEK); speak(R.string.cavy_wheek); popcorn()
        }
        while (true) {
            delay(kotlin.random.Random.nextLong(7_000, 14_000))
            if (System.currentTimeMillis() < ignoreUntil) continue // sulking
            val r = kotlin.random.Random.nextFloat()
            if (feel == Feeling.SLEEPY) { if (r < 0.3f) flop(); continue } // asleep: now and then flat out
            if (feel == Feeling.EATING) { headTurn(); continue } // busy munching
            if (r < 0.15f) { turnAround(); continue }
            when (feel) {
                Feeling.GLOWING, Feeling.TROPHY, Feeling.RELAXED -> when {
                    r < 0.3f -> popcorn(); r < 0.42f -> spinHop(); r < 0.56f -> groom(); r < 0.68f -> flop(); r < 0.8f -> nibble(); else -> sniff()
                }
                Feeling.STRONG -> if (r < 0.5f) leanIn() else spinHop()
                Feeling.HUNGRY, Feeling.PEEKISH, Feeling.THIRSTY -> if (r < 0.5f) sniff() else if (r < 0.8f) headTurn() else leanIn()
                else -> headTurn()
            }
        }
    }
    // Reacts to what you log: drinks with you, munches on a meal, flexes after a workout, popcorns when a fast reaches its goal.
    if (moves) LaunchedEffect(Unit) {
        var prev = App.store.state.value
        fun goals(st: AppState) = st.fasts.count { it.end != null && it.end - it.start >= it.goalMin * 60_000L }
        App.store.state.collect { st ->
            when {
                goals(st) > goals(prev) -> { speak(R.string.cavy_dance); Sounds.cavy(vctx, Sounds.Cavy.WHEEK); popcorn(); popcorn() }
                st.workouts.count { it.end != null } > prev.workouts.count { it.end != null } -> { speak(R.string.cavy_flex); spinHop() }
                st.meals.sumOf { it.foods.size + 1 } > prev.meals.sumOf { it.foods.size + 1 } -> { speak(R.string.cavy_nom); nibble(6_000) }
                st.drinks.size > prev.drinks.size -> { speak(R.string.cavy_glug); Sounds.cavy(vctx, Sounds.Cavy.PURR); leanIn() }
            }
            prev = st
        }
    }
    LaunchedEffect(ignoreUntil) { // the sulk is over: turns back round
        if (ignoreUntil == 0L) return@LaunchedEffect
        delay(ignoreUntil - System.currentTimeMillis())
        facing.animateTo(1f, tween(650)); speak(R.string.cavy_calm)
    }
    // Tilt with the phone: the cavy turns a little against the phone's movement, then settles back.
    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }
    if (alive && "tilt" in look.fx) {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
            val sm = ctx.getSystemService(android.hardware.SensorManager::class.java)
            val acc = sm?.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
            var bx = Float.NaN; var bz = 0f
            val l = object : android.hardware.SensorEventListener {
                override fun onSensorChanged(e: android.hardware.SensorEvent) {
                    val x = e.values[0] / 9.81f; val z = e.values[2] / 9.81f
                    if (bx.isNaN()) { bx = x; bz = z }
                    bx += (x - bx) * 0.03f; bz += (z - bz) * 0.03f // slowly follows how the phone is held
                    tiltX = ((x - bx) * 2.2f).coerceIn(-1f, 1f); tiltY = ((z - bz) * 2.2f).coerceIn(-1f, 1f)
                }
                override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
            }
            if (acc != null) sm.registerListener(l, acc, android.hardware.SensorManager.SENSOR_DELAY_UI)
            onPauseOrDispose { sm?.unregisterListener(l); tiltX = 0f; tiltY = 0f }
        }
    }
    val nibbling = tick < nibbleUntil
    val eating = moves && (feel == Feeling.EATING || nibbling)
    Box(modifier.aspectRatio(1f)) {
        Canvas(Modifier.fillMaxSize().graphicsLayer {
            scaleX = (2f - squish.value) * (1f + 0.1f * lean.value) * puff; scaleY = squish.value * (1f + 0.1f * lean.value) * puff
            transformOrigin = TransformOrigin(0.5f, 1f)
            rotationY = spin.value - 9f * tiltX
            rotationX = -12f * lean.value + 7f * tiltY
            cameraDistance = 10f * density
        }
            .then(if (!tappable) Modifier else Modifier.pointerInput(Unit) {
                detectTapGestures(onLongPress = { onLongPress?.invoke() }) { pos ->
                    val sz = min(size.width, size.height).toFloat()
                    // Only the snout counts (nose and cheeks area).
                    if (hypot(pos.x / sz - 0.5f, pos.y / sz - 0.64f) > 0.22f) return@detectTapGestures
                    val now = System.currentTimeMillis()
                    if (now < ignoreUntil) return@detectTapGestures // back turned: not listening
                    pokes = (pokes + now).filter { now - it <= 60_000 }
                    if (alive) App.store.update { it.copy(settings = it.settings.copy(pokes = it.settings.pokes + 1)) } // fun badge
                    when (pokeLevel(pokes)) {
                        0 -> { say = null; bubbleUntil = now + 3_500 }
                        1 -> { speak(R.string.cavy_annoyed); scope.launch { headTurn() } }
                        2 -> { angryUntil = now + 6_000; say = null; bubbleUntil = now + 3_500; Sounds.cavy(vctx, Sounds.Cavy.CHATTER) }
                        3 -> { angryUntil = now + 6_000; puffUntil = now + 6_000; speak(R.string.cavy_puff); Sounds.cavy(vctx, Sounds.Cavy.CHATTER) }
                        else -> {
                            ignoreUntil = now + 20_000; angryUntil = 0; puffUntil = 0; pokes = emptyList()
                            speak(R.string.cavy_ignore, 20_000); scope.launch { facing.animateTo(-1f, tween(650)) }
                        }
                    }
                    tick = now
                    scope.launch { squish.snapTo(0.88f); squish.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 500f)) }
                }
            })) {
            val s = min(size.width, size.height)
            val pose = Pose(yaw.value - 0.5f * tiltX, hop.value, if (eating) t else -1f, if (nibbling) 1 else foodAt(System.currentTimeMillis()), facing.value)
            drawIntoCanvas { drawCavy(it.nativeCanvas, s, shown, t, pose) }
        }
        if (bubble && (tick < bubbleUntil || shown.angry)) {
            Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, -40)) {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 4.dp) {
                    Text(stringResource(say ?: feelingText(feeling(shown)), name.ifBlank { "Bolota" }), Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

fun feelingText(f: Feeling) = when (f) {
    Feeling.ANGRY -> R.string.feel_angry; Feeling.TROPHY -> R.string.feel_trophy; Feeling.THIRSTY -> R.string.feel_thirsty; Feeling.EATING -> R.string.feel_eating
    Feeling.RELAXED -> R.string.feel_relaxed; Feeling.PEEKISH -> R.string.feel_peekish; Feeling.HUNGRY -> R.string.feel_hungry
    Feeling.STRONG -> R.string.feel_strong; Feeling.GLOWING -> R.string.feel_glowing; Feeling.SLEEPY -> R.string.feel_sleepy
}

/** Every look side by side, to check the drawings on the phone. */
@Composable
fun CavyPreview() {
    FlowRow(
        Modifier.verticalScroll(rememberScrollState()).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (m in Mood.entries) CavyView(CavyLook(m, false, 0f, Fur.GINGER), Modifier.size(110.dp))
        CavyView(CavyLook(Mood.CALM, true, 0f, Fur.GINGER), Modifier.size(110.dp))
        CavyView(CavyLook(Mood.CALM, false, 0f, Fur.GINGER, angry = true), Modifier.size(110.dp))
        for (fur in Fur.entries) CavyView(CavyLook(Mood.CALM, true, 0f, fur), Modifier.size(110.dp))
        for (ch in listOf(0.3f, 0.6f, 1f)) CavyView(CavyLook(Mood.CALM, false, ch, Fur.TRICOLOUR), Modifier.size(110.dp))
        for (fur in Fur.entries) for (mood in Mood.entries) CavyView(CavyLook(mood, false, 0f, fur), Modifier.size(110.dp))
        for (sh in 0..4) CavyView(CavyLook(Mood.CALM, false, 0f, Fur.GINGER, shape = sh), Modifier.size(110.dp))
    }
}

/** Every mood the cavy can show, drawn with your cavy's fur and outfit, with when and why it appears. */
@Composable
fun MoodsDialog(onDismiss: () -> Unit) {
    val s = App.store.state.value
    val base = cavyLook(s, System.currentTimeMillis(), java.time.ZoneId.systemDefault())
        .copy(mood = Mood.CALM, thirsty = false, cheeks = 0f, angry = false, headband = false, trophy = false, scene = false, sleepy = false)
    val rows = listOf(
        base to R.string.mood_relaxed, base.copy(mood = Mood.PEEKISH) to R.string.mood_peekish,
        base.copy(mood = Mood.RUMBLING) to R.string.mood_hungry, base.copy(mood = Mood.DETERMINED) to R.string.mood_strong,
        base.copy(mood = Mood.GLOWING) to R.string.mood_glowing, base.copy(cheeks = 1f) to R.string.mood_eating,
        base.copy(thirsty = true) to R.string.mood_thirsty, base.copy(headband = true) to R.string.mood_workout,
        base.copy(trophy = true) to R.string.mood_trophy, base.copy(angry = true) to R.string.mood_angry, base.copy(sleepy = true) to R.string.mood_sleepy,
    )
    androidx.compose.ui.window.Dialog(onDismiss, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            androidx.compose.foundation.layout.Column {
                androidx.compose.foundation.layout.Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) {
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back))
                    }
                    Text(stringResource(R.string.moods), style = MaterialTheme.typography.titleLarge)
                }
                androidx.compose.foundation.lazy.LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(rows.size) { i ->
                        val (look, text) = rows[i]
                        androidx.compose.material3.Card {
                            androidx.compose.foundation.layout.Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                CavyView(look, Modifier.size(96.dp), bubble = false)
                                androidx.compose.foundation.layout.Column(Modifier.padding(start = 10.dp)) {
                                    Text(stringResource(feelingText(feeling(look)), s.profile?.cavyName?.ifBlank { null } ?: "Bolota"),
                                        style = MaterialTheme.typography.titleSmall)
                                    Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
