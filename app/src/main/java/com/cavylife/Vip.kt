package com.cavylife

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import kotlin.math.sin

/** The two real cavies behind the app, as polaroids: the photo, its tilt and the caption. */
private val POLAROIDS = emptyList<Triple<String, Float, String>>()

/** The VIP party: confetti, a polaroid stack of Domino and Toffee (tap one to bring it to the front) and a thank you. */
@Composable
fun VipParty(onClose: () -> Unit) {
    var front by remember { mutableIntStateOf(0) }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF2A1B3D)) {
            Box(Modifier.fillMaxSize()) {
                Confetti()
                // Everything on one screen, no scrolling: the polaroids take whatever height is left.
                Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("🎉 ⭐ 🎉", fontSize = 30.sp)
                    Text(stringResource(R.string.vip_title), color = Color(0xFFFFD36B), fontSize = 30.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        // Photo is 0.85 wide per 1 tall, plus the frame and caption (~70 dp) and the 40 dp stagger.
                        MiniCavy(minOf(maxWidth, maxHeight) * 0.7f)
                        val w = minOf(maxWidth * 0.72f, (maxHeight - 120.dp) * 0.85f)
                        for ((i, p) in POLAROIDS.withIndex()) {
                            val (path, tilt, caption) = p
                            Polaroid(path, caption, w, Modifier.zIndex(if (i == front) 1f else 0f)
                                .padding(start = if (i == 0) 0.dp else 40.dp, end = if (i == 0) 40.dp else 0.dp, top = if (i == front) 40.dp else 0.dp, bottom = if (i == front) 0.dp else 40.dp)
                                .rotate(tilt).clickable { front = i })
                        }
                    }
                    Text(stringResource(R.string.vip_thanks), color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                    Text("👑 " + stringResource(R.string.vip_unlocked), color = Color(0xFFFFD36B), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
                    Button(onClose) { Text(stringResource(R.string.vip_yay)) }
                }
            }
        }
    }
}

@Composable
private fun Polaroid(path: String, caption: String, width: androidx.compose.ui.unit.Dp, modifier: Modifier) {
    val ctx = LocalContext.current
    val img by produceState<ImageBitmap?>(null, path) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(ctx.assets, path)) { d, info, _ ->
                    val big = maxOf(info.size.width, info.size.height)
                    if (big > 900) d.setTargetSize(info.size.width * 900 / big, info.size.height * 900 / big)
                }.asImageBitmap()
            }.getOrNull()
        }
    }
    Column(modifier.width(width).shadow(10.dp).background(Color(0xFFFFFDF7)).padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.85f).background(Color(0xFFE8E2D6))) {
            img?.let { Image(it, caption, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Text(caption, Modifier.padding(top = 8.dp), fontFamily = FontFamily.Cursive, fontSize = 22.sp, color = Color(0xFF3A3330))
    }
}

/** Falling, swaying confetti in party colours. */
@Composable
private fun Confetti() {
    val t by rememberInfiniteTransition(label = "confetti").animateFloat(0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val bits = remember { List(70) { floatArrayOf(Math.random().toFloat(), Math.random().toFloat(), 0.6f + Math.random().toFloat(), (Math.random() * 6).toFloat()) } }
    val colours = listOf(Color(0xFFFFD36B), Color(0xFFE8505B), Color(0xFF6BC5E8), Color(0xFF8EE07A), Color(0xFFF2A0B0), Color.White)
    Canvas(Modifier.fillMaxSize()) {
        for ((i, b) in bits.withIndex()) {
            val y = ((b[1] + t * b[2]) % 1f) * (size.height + 40f) - 20f
            val x = b[0] * size.width + 30f * sin((t * 6.283f * 2 + b[3]).toDouble()).toFloat()
            val w = 14f * kotlin.math.abs(sin((t * 6.283f * 3 + b[3]).toDouble()).toFloat()) + 3f // flips as it falls
            drawRect(colours[i % colours.size], androidx.compose.ui.geometry.Offset(x, y), androidx.compose.ui.geometry.Size(w, 18f))
        }
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x332A1B3D))))
    }
}
