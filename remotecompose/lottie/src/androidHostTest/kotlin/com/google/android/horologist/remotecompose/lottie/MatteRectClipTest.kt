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

package com.google.android.horologist.remotecompose.lottie

import android.content.Context
import androidx.compose.remote.core.Operation
import androidx.compose.remote.core.RemoteComposeBuffer
import androidx.compose.remote.core.operations.BitmapData
import androidx.compose.remote.core.operations.ClipRect
import androidx.compose.remote.creation.compose.capture.captureSingleRemoteDocument
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.horologist.remotecompose.lottie.format.Animation
import com.google.android.horologist.remotecompose.lottie.renderer.layers.LottieRect
import com.google.android.horologist.remotecompose.lottie.renderer.layers.MatteContext
import com.google.android.horologist.remotecompose.lottie.renderer.layers.MatteRectClip
import com.google.android.horologist.remotecompose.lottie.renderer.layers.asRectClip
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.ByteArrayInputStream
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith

/** Which mattes are drawn as a clip. How those look is in [RemainingCompositingRegressionTest]. */
@RunWith(AndroidJUnit4::class)
class MatteRectClipTest {
  @Test
  fun clipsToRectanglesAndRectangularPaths() {
    val expected = LottieRect(-10f, 0f, 30f, 60f)
    for (shape in listOf(RECTANGLE, path("[-10,0],[30,0],[30,60],[-10,60]"))) {
      assertThat(clip(shape = shape)?.rect).isEqualTo(expected)
      assertThat(clip(shape = shape, grouped = true)?.rect).isEqualTo(expected)
    }
  }

  @Test
  fun followsAMatteThatMoves() {
    val moving = """{"a":1,"k":[{"t":0,"s":[0,0],"h":1},{"t":10,"s":[9,0]}]}"""
    assertThat(clip(position = moving)?.transforms).hasSize(1)
  }

  @Test
  fun keepsBitmapsForWhatAClipCannotDo() {
    val refused =
      mapOf(
        "inverted" to clip(mode = 2),
        "see-through fill" to clip(fillOpacity = "50"),
        "see-through layer" to clip(opacity = "50"),
        "rotated" to clip(rotation = "30"),
        "scaled to nothing" to clip(scale = "[0,100]"),
        "rounded" to clip(shape = ROUNDED),
        "slanted path" to clip(shape = path("[0,0],[30,0],[40,60],[0,60]")),
        "crossed path" to clip(shape = path("[0,0],[30,60],[30,0],[0,60]")),
        "gone before its target" to clip(outPoint = 10),
        "two shapes" to clip(shape = "$RECTANGLE,$RECTANGLE"),
        "has a mask" to clip(extra = "\"masksProperties\":[{\"mode\":\"a\"}],"),
      )
    for ((why, clip) in refused) assertWithMessage(why).that(clip).isNull()
  }

  @Test
  fun recordsNoOffscreenBitmaps() {
    val clipped = record(document())
    assertThat(clipped.filterIsInstance<BitmapData>()).isEmpty()
    assertThat(clipped.filterIsInstance<ClipRect>()).hasSize(1)

    val masked = record(document(mode = 2))
    assertThat(masked.filterIsInstance<BitmapData>()).isNotEmpty()
    assertThat(masked.filterIsInstance<ClipRect>()).isEmpty()
  }

  private fun record(json: String): List<Operation> = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bytes = captureSingleRemoteDocument(context) { LottieAnimation(json) }.bytes
    ArrayList<Operation>().also {
      RemoteComposeBuffer.fromInputStream(ByteArrayInputStream(bytes)).inflateFromBuffer(it)
    }
  }

  private fun clip(
    shape: String = RECTANGLE,
    grouped: Boolean = false,
    mode: Int = 1,
    position: String = "{\"a\":0,\"k\":[0,0]}",
    rotation: String = "0",
    scale: String = "[100,100]",
    opacity: String = "100",
    fillOpacity: String = "100",
    outPoint: Int = 40,
    extra: String = "",
  ): MatteRectClip? {
    val json =
      document(
        shape,
        grouped,
        mode,
        position,
        rotation,
        scale,
        opacity,
        fillOpacity,
        outPoint,
        extra,
      )
    val (matte, target) = Animation.decodeFromString(json).layers
    return MatteContext(matte, emptyList(), target.matteMode).asRectClip(target)
  }

  private fun document(
    shape: String = RECTANGLE,
    grouped: Boolean = false,
    mode: Int = 1,
    position: String = "{\"a\":0,\"k\":[0,0]}",
    rotation: String = "0",
    scale: String = "[100,100]",
    opacity: String = "100",
    fillOpacity: String = "100",
    outPoint: Int = 40,
    extra: String = "",
  ): String {
    val fill = """{"ty":"fl","r":1,"c":{"a":0,"k":[1,1,1,1]},"o":{"a":0,"k":$fillOpacity}}"""
    val shapes =
      if (grouped) {
        """{"ty":"gr","it":[$shape,$fill,{"ty":"tr","o":{"a":0,"k":100}}]}"""
      } else {
        "$shape,$fill"
      }
    return """{"v":"5.7.4","fr":20,"ip":0,"op":40,"w":64,"h":64,"ddd":0,"assets":[],"layers":[
      {"ty":4,"ind":1,"td":1,"ip":0,"op":$outPoint,"st":0,"sr":1,$extra"ks":{"a":{"a":0,"k":[0,0]},
      "p":$position,"r":{"a":0,"k":$rotation},"s":{"a":0,"k":$scale},"o":{"a":0,"k":$opacity}},
      "shapes":[$shapes]},
      {"ty":1,"ind":2,"tt":$mode,"ip":0,"op":40,"st":0,"sr":1,"sw":64,"sh":64,"sc":"#FF0000",
      "ks":{"p":{"a":0,"k":[0,0]}}}]}"""
  }

  private fun path(vertices: String): String =
    """{"ty":"sh","ks":{"a":0,"k":{"c":true,"v":[$vertices],
      "i":[[0,0],[0,0],[0,0],[0,0]],"o":[[0,0],[0,0],[0,0],[0,0]]}}}"""

  private companion object {
    const val RECTANGLE =
      """{"ty":"rc","p":{"a":0,"k":[10,30]},"s":{"a":0,"k":[40,60]},"r":{"a":0,"k":0}}"""
    const val ROUNDED =
      """{"ty":"rc","p":{"a":0,"k":[10,30]},"s":{"a":0,"k":[40,60]},"r":{"a":0,"k":4}}"""
  }
}
