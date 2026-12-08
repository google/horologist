/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.android.horologist.tiles

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.WearOSLargeRound)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposableBitmapRendererTest {

  @Test
  fun rendersExactCanvasSizeAndContent() {
    val renderer = RobolectricComposableBitmapRenderer()

    val bitmap = runBlocking {
      renderer.renderComposableToBitmap(
        canvasSize = DpSize(120.dp, 80.dp),
        config = ImageBitmapConfig.Argb8888,
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) { drawCircle(Color.Red) }
      }
    }

    val androidBitmap = bitmap.asAndroidBitmap()
    assertThat(androidBitmap.config).isEqualTo(Bitmap.Config.ARGB_8888)
    // WearOSLargeRound has density 2.0 (320dpi)
    assertThat(androidBitmap.width).isEqualTo(240)
    assertThat(androidBitmap.height).isEqualTo(160)
    assertThat(androidBitmap.getPixel(120, 80)).isEqualTo(AndroidColor.RED)
    assertThat(androidBitmap.getPixel(0, 0)).isEqualTo(AndroidColor.TRANSPARENT)
  }

  @Test
  fun defaultsToRgb565Config() {
    val renderer = RobolectricComposableBitmapRenderer()

    val bitmap = runBlocking {
      renderer.renderComposableToBitmap(canvasSize = DpSize(50.dp, 50.dp)) {
        Canvas(modifier = Modifier.fillMaxSize()) { drawRect(Color.Blue) }
      }
    }

    val androidBitmap = bitmap.asAndroidBitmap()
    assertThat(androidBitmap.config).isEqualTo(Bitmap.Config.RGB_565)
    assertThat(androidBitmap.width).isEqualTo(100)
    assertThat(androidBitmap.height).isEqualTo(100)
    assertThat(androidBitmap.getPixel(50, 50)).isEqualTo(AndroidColor.BLUE)
  }

  @Test
  fun rejectsZeroDimension() {
    val renderer = RobolectricComposableBitmapRenderer()

    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { renderer.renderComposableToBitmap(canvasSize = DpSize(0.dp, 50.dp)) {} }
    }
  }
}
