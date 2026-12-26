package com.cavylife

import androidx.compose.runtime.mutableIntStateOf

/** A new random seed each time the app comes to the front: tips change on every open. */
val tipSeed = mutableIntStateOf(kotlin.random.Random.nextInt())

fun newTips() { tipSeed.intValue = kotlin.random.Random.nextInt() }

/** The tip shown out of [size], fixed until the app is opened again. */
fun pickTip(size: Int) = Math.floorMod(tipSeed.intValue, size)
