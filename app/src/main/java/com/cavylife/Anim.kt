package com.cavylife

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

/** The page change used everywhere: slide a third of the width + fade, ~300 ms. [forward] = coming from the right. */
fun slideFade(forward: Boolean, ms: Int = 300): ContentTransform {
    val d = if (forward) 1 else -1
    return (slideInHorizontally(tween(ms)) { it / 3 * d } + fadeIn(tween(ms))) togetherWith
        (slideOutHorizontally(tween(ms)) { -it / 3 * d } + fadeOut(tween(ms * 2 / 3)))
}
