package com.cavylife

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource

// ---------------- Body figure ----------------
// An anatomy outline (front and back) with each muscle as its own shape, in a 100 × 150 box. The shapes were drawn as
// smooth curves through hand-placed points (left and right mirrored); "obliques" are painted with the abdominals.

private const val OUTLINE = "M54.0,17.0C55.4,17.7 53.2,19.9 54.5,21.0C55.8,22.1 59.6,22.8 62.0,23.5C64.4,24.2 67.2,24.1 69.0,25.0C70.8,25.9 72.0,27.5 73.0,29.0C74.0,30.5 74.4,32.2 74.8,34.0C75.2,35.8 75.0,37.8 75.3,40.0C75.5,42.2 75.9,44.7 76.3,47.0C76.7,49.3 77.5,51.7 77.8,54.0C78.1,56.3 78.0,59.2 78.3,61.0C78.6,62.8 79.2,63.5 79.5,65.0C79.8,66.5 80.3,68.5 80.0,70.0C79.7,71.5 78.3,73.8 77.5,74.0C76.7,74.2 75.5,72.7 75.0,71.0C74.5,69.3 74.8,66.5 74.3,64.0C73.8,61.5 72.8,58.5 72.2,56.0C71.6,53.5 71.2,51.3 70.6,49.0C70.0,46.7 69.3,43.9 68.6,42.0C67.9,40.1 66.8,37.2 66.3,37.5C65.8,37.8 66.3,41.2 65.8,44.0C65.3,46.8 63.6,51.0 63.5,54.0C63.4,57.0 64.8,59.5 65.3,62.0C65.8,64.5 66.2,66.0 66.3,69.0C66.4,72.0 66.2,76.2 65.8,80.0C65.4,83.8 64.4,88.7 63.8,92.0C63.2,95.3 62.4,97.0 62.3,100.0C62.2,103.0 63.4,106.3 63.3,110.0C63.2,113.7 62.5,117.8 61.8,122.0C61.0,126.2 59.0,132.0 58.8,135.0C58.5,138.0 60.4,138.6 60.3,140.0C60.2,141.4 59.5,143.0 58.3,143.5C57.1,144.0 54.2,144.2 53.2,143.0C52.2,141.8 52.6,139.2 52.6,136.0C52.6,132.8 53.2,128.3 53.2,124.0C53.2,119.7 52.8,114.0 52.7,110.0C52.6,106.0 52.8,103.7 52.7,100.0C52.6,96.3 52.7,92.3 52.2,88.0C51.8,83.7 50.7,74.0 50.0,74.0C49.3,74.0 48.2,83.7 47.8,88.0C47.3,92.3 47.4,96.3 47.3,100.0C47.2,103.7 47.4,106.0 47.3,110.0C47.2,114.0 46.8,119.7 46.8,124.0C46.8,128.3 47.4,132.8 47.4,136.0C47.4,139.2 47.8,141.8 46.8,143.0C45.8,144.2 42.9,144.0 41.7,143.5C40.5,143.0 39.8,141.4 39.7,140.0C39.6,138.6 41.5,138.0 41.2,135.0C41.0,132.0 39.0,126.2 38.2,122.0C37.5,117.8 36.8,113.7 36.7,110.0C36.6,106.3 37.8,103.0 37.7,100.0C37.6,97.0 36.8,95.3 36.2,92.0C35.6,88.7 34.6,83.8 34.2,80.0C33.8,76.2 33.6,72.0 33.7,69.0C33.8,66.0 34.2,64.5 34.7,62.0C35.2,59.5 36.6,57.0 36.5,54.0C36.4,51.0 34.7,46.8 34.2,44.0C33.7,41.2 34.2,37.8 33.7,37.5C33.2,37.2 32.1,40.1 31.4,42.0C30.7,43.9 30.0,46.7 29.4,49.0C28.8,51.3 28.4,53.5 27.8,56.0C27.2,58.5 26.2,61.5 25.7,64.0C25.2,66.5 25.5,69.3 25.0,71.0C24.5,72.7 23.3,74.2 22.5,74.0C21.7,73.8 20.3,71.5 20.0,70.0C19.7,68.5 20.2,66.5 20.5,65.0C20.8,63.5 21.4,62.8 21.7,61.0C22.0,59.2 21.9,56.3 22.2,54.0C22.5,51.7 23.3,49.3 23.7,47.0C24.1,44.7 24.5,42.2 24.7,40.0C25.0,37.8 24.8,35.8 25.2,34.0C25.6,32.2 26.0,30.5 27.0,29.0C28.0,27.5 29.2,25.9 31.0,25.0C32.8,24.1 35.6,24.2 38.0,23.5C40.4,22.8 44.2,22.1 45.5,21.0C46.8,19.9 44.6,17.7 46.0,17.0C47.4,16.3 52.6,16.3 54.0,17.0Z"

private val FRONT_SHAPES = listOf(
    "chest" to "M51.2,27.5C52.3,25.6 55.9,25.8 58.0,25.8C60.1,25.8 62.5,26.6 64.0,27.5C65.5,28.4 66.9,29.9 67.3,31.5C67.7,33.0 67.4,35.4 66.3,36.8C65.2,38.2 62.5,39.3 60.5,39.8C58.5,40.3 55.5,40.0 54.0,39.6C52.5,39.2 51.7,39.5 51.2,37.5C50.7,35.5 50.1,29.4 51.2,27.5Z",
    "chest" to "M48.8,37.5C48.3,39.5 47.5,39.2 46.0,39.6C44.5,40.0 41.5,40.3 39.5,39.8C37.5,39.3 34.8,38.2 33.7,36.8C32.6,35.4 32.3,33.0 32.7,31.5C33.1,29.9 34.5,28.4 36.0,27.5C37.5,26.6 39.9,25.8 42.0,25.8C44.1,25.8 47.7,25.6 48.8,27.5C49.9,29.4 49.3,35.5 48.8,37.5Z",
    "shoulders" to "M63.0,24.6C63.7,24.1 67.2,24.8 69.0,25.6C70.8,26.4 72.7,28.0 73.6,29.6C74.5,31.2 74.8,34.0 74.3,35.5C73.8,37.0 71.8,38.6 70.6,38.3C69.4,38.0 68.4,35.1 67.4,33.5C66.4,31.9 65.3,29.9 64.6,28.4C63.9,26.9 62.3,25.1 63.0,24.6Z",
    "shoulders" to "M35.4,28.4C34.7,29.9 33.6,31.9 32.6,33.5C31.6,35.1 30.6,38.0 29.4,38.3C28.3,38.6 26.2,37.0 25.7,35.5C25.2,34.0 25.5,31.2 26.4,29.6C27.3,28.0 29.2,26.4 31.0,25.6C32.8,24.8 36.3,24.1 37.0,24.6C37.7,25.1 36.1,26.9 35.4,28.4Z",
    "biceps" to "M67.4,38.8C68.0,37.8 70.4,37.2 71.4,37.8C72.4,38.4 73.2,41.0 73.4,42.6C73.6,44.2 73.1,46.7 72.6,47.6C72.1,48.5 71.0,48.7 70.2,48.0C69.4,47.3 68.5,45.1 68.0,43.6C67.5,42.1 66.8,39.8 67.4,38.8Z",
    "biceps" to "M32.0,43.6C31.5,45.1 30.6,47.3 29.8,48.0C29.0,48.7 27.9,48.5 27.4,47.6C26.9,46.7 26.4,44.2 26.6,42.6C26.8,41.0 27.6,38.4 28.6,37.8C29.6,37.2 32.0,37.8 32.6,38.8C33.2,39.8 32.5,42.1 32.0,43.6Z",
    "forearms" to "M71.2,49.6C71.7,48.5 74.7,48.1 75.8,49.2C76.9,50.3 77.5,53.9 77.8,56.0C78.1,58.1 78.1,60.9 77.6,62.0C77.1,63.1 75.6,63.4 74.8,62.4C74.0,61.4 73.2,58.1 72.6,56.0C72.0,53.9 70.7,50.7 71.2,49.6Z",
    "forearms" to "M27.4,56.0C26.8,58.1 26.0,61.4 25.2,62.4C24.4,63.4 22.9,63.1 22.4,62.0C21.9,60.9 21.9,58.1 22.2,56.0C22.5,53.9 23.1,50.3 24.2,49.2C25.3,48.1 28.3,48.5 28.8,49.6C29.3,50.7 28.0,53.9 27.4,56.0Z",
    "abdominals" to "M51.2,41.4C52.3,37.6 56.4,39.9 57.6,41.0C58.8,42.1 58.4,45.5 58.4,48.0C58.4,50.5 58.2,53.6 57.8,56.0C57.4,58.4 56.9,61.2 55.8,62.5C54.7,63.8 52.0,67.0 51.2,63.5C50.4,60.0 50.1,45.1 51.2,41.4Z",
    "abdominals" to "M48.8,63.5C48.0,67.0 45.3,63.8 44.2,62.5C43.1,61.2 42.6,58.4 42.2,56.0C41.8,53.6 41.6,50.5 41.6,48.0C41.6,45.5 41.2,42.1 42.4,41.0C43.6,39.9 47.7,37.6 48.8,41.4C49.9,45.1 49.6,60.0 48.8,63.5Z",
    "abdominals" to "M59.6,41.6C60.4,40.2 64.0,39.5 64.8,40.6C65.6,41.7 64.7,45.4 64.2,48.0C63.7,50.6 62.8,54.9 62.0,56.5C61.2,58.1 59.7,58.8 59.4,57.5C59.1,56.2 60.0,51.6 60.0,49.0C60.0,46.4 58.8,43.0 59.6,41.6Z",
    "abdominals" to "M40.0,49.0C40.0,51.6 40.9,56.2 40.6,57.5C40.3,58.8 38.8,58.1 38.0,56.5C37.2,54.9 36.3,50.6 35.8,48.0C35.3,45.4 34.4,41.7 35.2,40.6C36.0,39.5 39.6,40.2 40.4,41.6C41.2,43.0 40.0,46.4 40.0,49.0Z",
    "abductors" to "M62.6,60.0C62.9,59.1 64.9,61.3 65.4,63.0C65.9,64.7 66.1,69.1 65.8,70.0C65.5,70.9 63.9,70.1 63.4,68.4C62.9,66.7 62.3,60.9 62.6,60.0Z",
    "abductors" to "M36.6,68.4C36.1,70.1 34.5,70.9 34.2,70.0C33.9,69.1 34.1,64.7 34.6,63.0C35.1,61.3 37.1,59.1 37.4,60.0C37.7,60.9 37.1,66.7 36.6,68.4Z",
    "quadriceps" to "M55.4,70.5C56.8,68.6 60.4,67.2 62.0,67.5C63.6,67.8 64.5,69.8 65.0,72.0C65.5,74.2 65.3,77.7 65.0,81.0C64.7,84.3 64.1,89.1 63.4,92.0C62.7,94.9 62.2,97.3 61.0,98.4C59.8,99.5 57.5,100.2 56.4,98.6C55.3,97.0 54.8,92.3 54.4,89.0C54.0,85.7 53.6,82.1 53.8,79.0C54.0,75.9 54.0,72.4 55.4,70.5Z",
    "quadriceps" to "M46.2,79.0C46.4,82.1 46.0,85.7 45.6,89.0C45.2,92.3 44.7,97.0 43.6,98.6C42.5,100.2 40.2,99.5 39.0,98.4C37.8,97.3 37.3,94.9 36.6,92.0C35.9,89.1 35.3,84.3 35.0,81.0C34.7,77.7 34.5,74.2 35.0,72.0C35.5,69.8 36.4,67.8 38.0,67.5C39.6,67.2 43.2,68.6 44.6,70.5C46.0,72.4 46.0,75.9 46.2,79.0Z",
    "adductors" to "M51.6,72.5C52.0,70.8 54.1,70.2 54.4,71.5C54.7,72.8 53.8,77.2 53.6,80.0C53.4,82.8 53.5,87.7 53.2,88.0C52.9,88.3 52.3,84.6 52.0,82.0C51.7,79.4 51.2,74.2 51.6,72.5Z",
    "adductors" to "M48.0,82.0C47.7,84.6 47.1,88.3 46.8,88.0C46.5,87.7 46.6,82.8 46.4,80.0C46.2,77.2 45.3,72.8 45.6,71.5C45.9,70.2 48.0,70.8 48.4,72.5C48.8,74.2 48.3,79.4 48.0,82.0Z",
    "calves" to "M57.8,104.0C58.7,102.9 61.6,103.0 62.4,104.5C63.2,106.0 63.1,110.0 62.8,113.0C62.5,116.0 61.4,121.2 60.6,122.5C59.8,123.8 58.4,122.4 57.8,120.5C57.2,118.6 57.2,113.8 57.2,111.0C57.2,108.2 56.9,105.1 57.8,104.0Z",
    "calves" to "M42.8,111.0C42.8,113.8 42.8,118.6 42.2,120.5C41.6,122.4 40.2,123.8 39.4,122.5C38.6,121.2 37.5,116.0 37.2,113.0C36.9,110.0 36.8,106.0 37.6,104.5C38.4,103.0 41.3,102.9 42.2,104.0C43.1,105.1 42.8,108.2 42.8,111.0Z",
    "neck" to "M46.6,18.0C47.9,17.3 52.1,17.3 53.4,18.0C54.7,18.7 55.5,21.7 54.2,22.4C52.9,23.1 47.1,23.1 45.8,22.4C44.5,21.7 45.3,18.7 46.6,18.0Z",
)

private val BACK_SHAPES = listOf(
    "traps" to "M50.0,16.5C51.5,16.5 52.4,19.1 54.6,20.4C56.8,21.7 62.5,22.8 63.0,24.2C63.5,25.6 59.4,26.3 57.8,28.6C56.2,30.9 54.7,35.6 53.4,38.0C52.1,40.4 51.1,43.0 50.0,43.0C48.9,43.0 47.9,40.4 46.6,38.0C45.3,35.6 43.8,30.9 42.2,28.6C40.6,26.3 36.5,25.6 37.0,24.2C37.5,22.8 43.2,21.7 45.4,20.4C47.6,19.1 48.5,16.5 50.0,16.5Z",
    "shoulders" to "M64.0,25.2C64.5,24.5 67.8,25.1 69.4,26.0C71.0,26.9 73.0,28.9 73.8,30.6C74.6,32.3 74.9,35.2 74.2,36.0C73.5,36.8 71.1,36.5 69.8,35.6C68.5,34.7 67.4,32.1 66.4,30.4C65.4,28.7 63.5,25.9 64.0,25.2Z",
    "shoulders" to "M33.6,30.4C32.6,32.1 31.5,34.7 30.2,35.6C28.9,36.5 26.5,36.8 25.8,36.0C25.1,35.2 25.4,32.3 26.2,30.6C27.0,28.9 29.0,26.9 30.6,26.0C32.2,25.1 35.5,24.5 36.0,25.2C36.5,25.9 34.6,28.7 33.6,30.4Z",
    "triceps" to "M67.6,37.6C68.5,36.6 72.6,36.0 73.8,36.8C75.0,37.6 74.9,40.6 74.8,42.4C74.7,44.2 74.2,46.5 73.4,47.4C72.6,48.3 71.0,48.8 70.2,48.0C69.4,47.2 68.8,44.3 68.4,42.6C68.0,40.9 66.7,38.6 67.6,37.6Z",
    "triceps" to "M31.6,42.6C31.2,44.3 30.6,47.2 29.8,48.0C29.0,48.8 27.4,48.3 26.6,47.4C25.8,46.5 25.3,44.2 25.2,42.4C25.1,40.6 25.0,37.6 26.2,36.8C27.4,36.0 31.5,36.6 32.4,37.6C33.3,38.6 32.0,40.9 31.6,42.6Z",
    "forearms" to "M71.2,49.6C71.7,48.5 74.7,48.1 75.8,49.2C76.9,50.3 77.5,53.9 77.8,56.0C78.1,58.1 78.1,60.9 77.6,62.0C77.1,63.1 75.6,63.4 74.8,62.4C74.0,61.4 73.2,58.1 72.6,56.0C72.0,53.9 70.7,50.7 71.2,49.6Z",
    "forearms" to "M27.4,56.0C26.8,58.1 26.0,61.4 25.2,62.4C24.4,63.4 22.9,63.1 22.4,62.0C21.9,60.9 21.9,58.1 22.2,56.0C22.5,53.9 23.1,50.3 24.2,49.2C25.3,48.1 28.3,48.5 28.8,49.6C29.3,50.7 28.0,53.9 27.4,56.0Z",
    "middle back" to "M51.2,29.0C52.1,26.2 55.4,27.4 56.4,28.6C57.4,29.8 57.1,33.8 57.0,36.4C56.9,39.0 56.6,42.9 55.6,44.4C54.6,45.9 51.9,48.0 51.2,45.4C50.5,42.8 50.3,31.8 51.2,29.0Z",
    "middle back" to "M48.8,45.4C48.1,48.0 45.4,45.9 44.4,44.4C43.4,42.9 43.1,39.0 43.0,36.4C42.9,33.8 42.6,29.8 43.6,28.6C44.6,27.4 47.9,26.2 48.8,29.0C49.7,31.8 49.5,42.8 48.8,45.4Z",
    "lats" to "M58.0,31.4C59.3,31.2 64.4,35.1 65.6,37.4C66.8,39.7 65.8,42.7 65.2,45.4C64.6,48.1 63.5,51.6 62.2,53.4C60.9,55.2 58.3,57.7 57.4,56.4C56.5,55.1 56.7,48.6 56.8,45.6C56.9,42.6 57.8,40.8 58.0,38.4C58.2,36.0 56.7,31.6 58.0,31.4Z",
    "lats" to "M42.0,38.4C42.2,40.8 43.1,42.6 43.2,45.6C43.3,48.6 43.5,55.1 42.6,56.4C41.7,57.7 39.1,55.2 37.8,53.4C36.5,51.6 35.4,48.1 34.8,45.4C34.2,42.7 33.2,39.7 34.4,37.4C35.6,35.1 40.7,31.2 42.0,31.4C43.3,31.6 41.8,36.0 42.0,38.4Z",
    "lower back" to "M51.2,47.4C51.9,45.0 54.7,46.0 55.6,47.4C56.5,48.8 56.7,53.7 56.6,56.0C56.5,58.3 56.1,60.3 55.2,61.2C54.3,62.1 51.9,63.9 51.2,61.6C50.5,59.3 50.5,49.8 51.2,47.4Z",
    "lower back" to "M48.8,61.6C48.1,63.9 45.7,62.1 44.8,61.2C43.9,60.3 43.5,58.3 43.4,56.0C43.3,53.7 43.5,48.8 44.4,47.4C45.3,46.0 48.1,45.0 48.8,47.4C49.5,49.8 49.5,59.3 48.8,61.6Z",
    "glutes" to "M51.2,63.6C52.3,61.7 55.8,61.3 58.0,61.4C60.2,61.5 63.3,62.3 64.6,64.0C65.9,65.7 66.3,69.5 65.8,71.6C65.3,73.7 63.4,75.6 61.4,76.4C59.4,77.2 55.7,77.2 54.0,76.6C52.3,76.0 51.7,75.2 51.2,73.0C50.7,70.8 50.1,65.5 51.2,63.6Z",
    "glutes" to "M48.8,73.0C48.3,75.2 47.7,76.0 46.0,76.6C44.3,77.2 40.6,77.2 38.6,76.4C36.6,75.6 34.7,73.7 34.2,71.6C33.7,69.5 34.1,65.7 35.4,64.0C36.7,62.3 39.8,61.5 42.0,61.4C44.2,61.3 47.7,61.7 48.8,63.6C49.9,65.5 49.3,70.8 48.8,73.0Z",
    "hamstrings" to "M53.4,78.6C55.1,77.3 61.5,76.1 63.2,77.4C64.9,78.7 63.9,83.1 63.6,86.4C63.3,89.7 62.6,95.0 61.6,97.0C60.6,99.0 58.6,99.2 57.4,98.4C56.2,97.6 55.1,94.6 54.4,92.4C53.7,90.2 53.4,87.3 53.2,85.0C53.0,82.7 51.7,79.9 53.4,78.6Z",
    "hamstrings" to "M46.8,85.0C46.6,87.3 46.3,90.2 45.6,92.4C44.9,94.6 43.8,97.6 42.6,98.4C41.4,99.2 39.4,99.0 38.4,97.0C37.4,95.0 36.7,89.7 36.4,86.4C36.1,83.1 35.1,78.7 36.8,77.4C38.5,76.1 44.9,77.3 46.6,78.6C48.3,79.9 47.0,82.7 46.8,85.0Z",
    "calves" to "M53.6,103.4C55.0,102.0 60.0,101.8 61.6,103.0C63.2,104.2 63.2,107.3 63.2,110.4C63.2,113.5 62.4,119.2 61.6,121.4C60.8,123.6 59.4,123.5 58.2,123.4C57.0,123.3 55.4,122.6 54.6,120.6C53.8,118.6 53.4,114.3 53.2,111.4C53.0,108.5 52.2,104.8 53.6,103.4Z",
    "calves" to "M46.8,111.4C46.6,114.3 46.2,118.6 45.4,120.6C44.6,122.6 43.0,123.3 41.8,123.4C40.6,123.5 39.2,123.6 38.4,121.4C37.6,119.2 36.8,113.5 36.8,110.4C36.8,107.3 36.8,104.2 38.4,103.0C40.0,101.8 45.0,102.0 46.4,103.4C47.8,104.8 47.0,108.5 46.8,111.4Z",
)

private class Shape(val muscle: String, val path: Path, val hit: android.graphics.Region)

private fun parse(d: String) = PathParser().parsePathString(d).toPath()

/** Shapes with a hit area (at 4× so a tap lands on the right muscle). */
private fun build(list: List<Pair<String, String>>) = list.map { (m, d) ->
    val p = parse(d)
    val big = android.graphics.Path(p.asAndroidPath()).apply { transform(android.graphics.Matrix().apply { setScale(4f, 4f) }) }
    Shape(m, p, android.graphics.Region().apply { setPath(big, android.graphics.Region(0, 0, 400, 600)) })
}

private val outlinePath by lazy { parse(OUTLINE) }
private val front by lazy { build(FRONT_SHAPES) }
private val back by lazy { build(BACK_SHAPES) }

/** The muscle under a tap at [x], [y] (in the 100 × 150 box), if any. */
private fun muscleAt(isBack: Boolean, x: Float, y: Float) =
    (if (isBack) back else front).firstOrNull { it.hit.contains((x * 4).toInt(), (y * 4).toInt()) }?.muscle

/** The figure: body in [skin] with a [line] outline, every muscle drawn (unpainted ones a shade darker). */
private fun DrawScope.figure(isBack: Boolean, skin: Color, line: Color, idle: Color, colorFor: (String) -> Color?, picked: String?) {
    val k = size.width / 100f
    scale(k, k, Offset.Zero) {
        drawPath(outlinePath, skin)
        drawPath(outlinePath, line, style = Stroke(0.6f))
        drawOval(skin, Offset(43.2f, 1.3f), androidx.compose.ui.geometry.Size(13.6f, 16.4f))
        drawOval(line, Offset(43.2f, 1.3f), androidx.compose.ui.geometry.Size(13.6f, 16.4f), style = Stroke(0.6f))
        for (sh in if (isBack) back else front) {
            val c = colorFor(sh.muscle)?.let { if (picked == null || picked == sh.muscle) it else it.copy(alpha = it.alpha * 0.55f) } ?: idle
            drawPath(sh.path, c)
            drawPath(sh.path, line.copy(alpha = 0.35f), style = Stroke(0.35f))
        }
    }
}

@Composable
private fun idleColor() = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 1f).let { androidx.compose.ui.graphics.lerp(it, MaterialTheme.colorScheme.outline, 0.25f) }

/** Front and back figures with names above; [colorFor] paints a muscle (null = not painted). Tapping a muscle calls [onPick]. */
@Composable
fun BodyMap(colorFor: (String) -> Color?, picked: String?, onPick: (String?) -> Unit) {
    val skin = MaterialTheme.colorScheme.surfaceContainerHigh
    val line = MaterialTheme.colorScheme.outline
    val idle = idleColor()
    val labels = listOf(stringResource(R.string.front), stringResource(R.string.body_back))
    Row(Modifier.fillMaxWidth()) {
        for ((side, isBack) in listOf(false, true).withIndex()) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(labels[side], style = MaterialTheme.typography.titleSmall)
            Canvas(Modifier.fillMaxWidth(0.95f).aspectRatio(1f / 1.5f).pointerInput(isBack) {
                detectTapGestures { o -> val u = size.width / 100f; onPick(muscleAt(isBack, o.x / u, o.y / u)) }
            }) { figure(isBack, skin, line, idle, colorFor, picked) }
        }
    }
}

/** A small figure with [muscles] lit, showing the side (front/back) where most of them are. */
@Composable
fun MiniBody(muscles: Set<String>, modifier: Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val skin = MaterialTheme.colorScheme.surfaceContainerHigh
    val line = MaterialTheme.colorScheme.outline
    val idle = idleColor()
    val isBack = BACK_SHAPES.count { it.first in muscles } > FRONT_SHAPES.count { it.first in muscles }
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxHeight().aspectRatio(1f / 1.5f)) { figure(isBack, skin, line, idle, { if (it in muscles) color else null }, null) }
    }
}
