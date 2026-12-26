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

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.compose.LocalSavedStateRegistryOwner
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.google.android.horologist.tiles.composable.ServiceComposableBitmapRenderer
import com.google.common.truth.Truth.assertThat
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.WearOSLargeRound)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ServiceComposableBitmapRendererTest {

  private class TestLifecycleOwner(initialState: Lifecycle.State) : LifecycleOwner {
    val lifecycleRegistry = LifecycleRegistry(this).apply { currentState = initialState }

    override val lifecycle: Lifecycle
      get() = lifecycleRegistry
  }

  private val application: Application
    get() = ApplicationProvider.getApplicationContext()

  private fun renderOnMainLooper(
    renderer: ServiceComposableBitmapRenderer,
    canvasSize: DpSize,
    config: ImageBitmapConfig? = ImageBitmapConfig.Rgb565,
    composableContent: @Composable () -> Unit,
  ): ImageBitmap? {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    try {
      val deferred = scope.async {
        renderer.renderComposableToBitmap(
          canvasSize = canvasSize,
          config = config,
          composableContent = composableContent,
        )
      }
      val mainLooper = shadowOf(Looper.getMainLooper())
      mainLooper.idle()
      if (!deferred.isCompleted) {
        mainLooper.idleFor(Duration.ofMillis(100))
      }
      check(deferred.isCompleted) { "renderComposableToBitmap did not complete on main looper" }
      return runBlocking { deferred.await() }
    } finally {
      scope.cancel()
    }
  }

  @Test
  fun rendersWithStartedLifecycleOwner() {
    val lifecycleOwner = TestLifecycleOwner(Lifecycle.State.STARTED)
    val renderer = ServiceComposableBitmapRenderer(application, lifecycleOwner)

    val bitmap =
      renderOnMainLooper(
        renderer = renderer,
        canvasSize = DpSize(120.dp, 80.dp),
        config = ImageBitmapConfig.Argb8888,
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) { drawCircle(Color.Red) }
      }

    assertThat(bitmap).isNotNull()
    val androidBitmap = bitmap!!.asAndroidBitmap()
    assertThat(androidBitmap.config).isEqualTo(Bitmap.Config.ARGB_8888)
    // WearOSLargeRound has density 2.0 (320dpi)
    assertThat(androidBitmap.width).isEqualTo(240)
    assertThat(androidBitmap.height).isEqualTo(160)
    assertThat(androidBitmap.getPixel(120, 80)).isEqualTo(AndroidColor.RED)
    assertThat(androidBitmap.getPixel(0, 0)).isEqualTo(AndroidColor.TRANSPARENT)
  }

  @Test
  fun rendersWithResumedLifecycleOwnerAndSavedState() {
    val lifecycleOwner = TestLifecycleOwner(Lifecycle.State.RESUMED)
    val renderer = ServiceComposableBitmapRenderer(application, lifecycleOwner)

    var capturedLifecycleOwner: LifecycleOwner? = null
    var capturedOwner: SavedStateRegistryOwner? = null
    var capturedStateDuringComposition: Lifecycle.State? = null
    var capturedRememberedValue: String? = null
    var restoredStateChecked = false
    var capturedRestoredState: Bundle? = Bundle()

    val bitmap =
      renderOnMainLooper(
        renderer = renderer,
        canvasSize = DpSize(50.dp, 50.dp),
        config = ImageBitmapConfig.Rgb565,
      ) {
        capturedLifecycleOwner = LocalLifecycleOwner.current
        val savedStateRegistryOwner = LocalSavedStateRegistryOwner.current
        capturedOwner = savedStateRegistryOwner
        capturedStateDuringComposition =
          savedStateRegistryOwner.lifecycle.currentStateAsState().value
        capturedRestoredState =
          savedStateRegistryOwner.savedStateRegistry.consumeRestoredStateForKey("test_key")
        restoredStateChecked = true
        capturedRememberedValue = rememberSaveable { "saved_value" }

        Canvas(modifier = Modifier.fillMaxSize()) { drawRect(Color.Blue) }
      }

    assertThat(bitmap).isNotNull()
    val androidBitmap = bitmap!!.asAndroidBitmap()
    assertThat(androidBitmap.config).isEqualTo(Bitmap.Config.RGB_565)
    assertThat(androidBitmap.width).isEqualTo(100)
    assertThat(androidBitmap.height).isEqualTo(100)
    assertThat(androidBitmap.getPixel(50, 50)).isEqualTo(AndroidColor.BLUE)

    assertThat(capturedLifecycleOwner).isSameInstanceAs(lifecycleOwner)
    assertThat(restoredStateChecked).isTrue()
    assertThat(capturedRestoredState).isNull()
    assertThat(capturedRememberedValue).isEqualTo("saved_value")
    assertThat(capturedStateDuringComposition).isEqualTo(Lifecycle.State.RESUMED)
    assertThat(capturedOwner).isNotNull()
    assertThat(capturedOwner!!.lifecycle.currentState).isEqualTo(Lifecycle.State.DESTROYED)
  }

  @Test
  fun repeatedCallsDoNotLeakLifecycleObservers() {
    val lifecycleOwner = TestLifecycleOwner(Lifecycle.State.STARTED)
    val renderer = ServiceComposableBitmapRenderer(application, lifecycleOwner)

    assertThat(lifecycleOwner.lifecycleRegistry.observerCount).isEqualTo(0)

    repeat(3) {
      val bitmap =
        renderOnMainLooper(renderer = renderer, canvasSize = DpSize(50.dp, 50.dp)) {
          Canvas(modifier = Modifier.fillMaxSize()) { drawRect(Color.Green) }
        }
      assertThat(bitmap).isNotNull()
    }

    assertThat(lifecycleOwner.lifecycleRegistry.observerCount).isEqualTo(0)
  }

  @Test
  fun cancellationWhileAwaitingAttachCleansUp() {
    val lifecycleOwner = TestLifecycleOwner(Lifecycle.State.STARTED)
    val renderer = ServiceComposableBitmapRenderer(application, lifecycleOwner)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    try {
      val deferred = scope.async {
        renderer.renderComposableToBitmap(canvasSize = DpSize(50.dp, 50.dp)) {
          Canvas(modifier = Modifier.fillMaxSize()) { drawRect(Color.Red) }
        }
      }

      assertThat(deferred.isActive).isTrue()
      deferred.cancel()
      shadowOf(Looper.getMainLooper()).idle()
      shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))

      assertThat(deferred.isCancelled).isTrue()
      assertThat(lifecycleOwner.lifecycleRegistry.observerCount).isEqualTo(0)
    } finally {
      scope.cancel()
    }
  }
}
