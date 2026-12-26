/*
 * Copyright 2025 The Android Open Source Project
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

package com.google.android.horologist.tiles.composable

import android.app.Application
import android.app.Presentation
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.SurfaceTexture
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ComposeViewContext
import androidx.compose.ui.platform.ExperimentalComposeViewContextApi
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** A renderer that renders a composable to a bitmap. */
public interface ComposableBitmapRenderer {

  public suspend fun renderComposableToBitmap(
    canvasSize: DpSize,
    config: ImageBitmapConfig? = ImageBitmapConfig.Rgb565,
    composableContent: @Composable () -> Unit,
  ): ImageBitmap?
}

/**
 * Use a virtual display and [ComposeViewContext] to compose an unattached [ComposeView] and draw it
 * directly into a [Bitmap]. A virtual display is still required because [ComposeViewContext]
 * requires a reference [View] that is attached to a window.
 */
public class ServiceComposableBitmapRenderer(
  private val application: Application,
  private val lifecycleOwner: LifecycleOwner = ProcessLifecycleOwner.get(),
) : ComposableBitmapRenderer {

  @OptIn(ExperimentalComposeViewContextApi::class)
  override suspend fun renderComposableToBitmap(
    canvasSize: DpSize,
    config: ImageBitmapConfig?,
    composableContent: @Composable () -> Unit,
  ): ImageBitmap? {
    return useVirtualDisplay { display ->
      val presentation = Presentation(application, display)
      try {
        presentation.show()
        val decorView = presentation.window?.decorView ?: return@useVirtualDisplay null
        decorView.awaitAttached()

        val recomposer =
          decorView.createLifecycleAwareWindowRecomposer(lifecycle = lifecycleOwner.lifecycle)
        try {
          val savedStateRegistryOwner = EmptySavedStateRegistryOwner()
          try {
            savedStateRegistryOwner.resume()
            val composeViewContext =
              ComposeViewContext(
                view = decorView,
                compositionContext = recomposer,
                lifecycleOwner = lifecycleOwner,
                savedStateRegistryOwner = savedStateRegistryOwner,
              )

            renderComposableToBitmap(
              context = presentation.context,
              composeViewContext = composeViewContext,
              canvasSize = canvasSize,
              config = config,
              composableContent = composableContent,
            )
          } finally {
            savedStateRegistryOwner.destroy()
          }
        } finally {
          recomposer.cancel()
        }
      } finally {
        presentation.dismiss()
      }
    }
  }

  private suspend fun <T> useVirtualDisplay(callback: suspend (display: Display) -> T): T? {
    val texture = SurfaceTexture(false)
    val surface = Surface(texture)

    try {
      val outerContext = application.resources.displayMetrics
      val virtualDisplay =
        application
          .getSystemService(DisplayManager::class.java)
          .createVirtualDisplay(
            "virtualDisplay",
            outerContext.widthPixels,
            outerContext.heightPixels,
            outerContext.densityDpi,
            surface,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
          ) ?: return null

      try {
        return withContext(Dispatchers.Main.immediate) { callback(virtualDisplay.display) }
      } finally {
        virtualDisplay.release()
      }
    } finally {
      surface.release()
      texture.release()
    }
  }

  private suspend fun View.awaitAttached() {
    if (isAttachedToWindow) return
    suspendCancellableCoroutine { continuation ->
      val resumeRunnable = Runnable {
        if (continuation.isActive) {
          continuation.resume(Unit)
        }
      }
      val listener =
        object : View.OnAttachStateChangeListener {
          override fun onViewAttachedToWindow(v: View) {
            v.removeOnAttachStateChangeListener(this)
            v.post(resumeRunnable)
          }

          override fun onViewDetachedFromWindow(v: View) = Unit
        }
      addOnAttachStateChangeListener(listener)
      continuation.invokeOnCancellation {
        removeOnAttachStateChangeListener(listener)
        removeCallbacks(resumeRunnable)
      }
      if (isAttachedToWindow) {
        removeOnAttachStateChangeListener(listener)
        if (continuation.isActive) {
          continuation.resume(Unit)
        }
      }
    }
  }

  private class EmptySavedStateRegistryOwner : SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val controller = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
      get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
      get() = controller.savedStateRegistry

    fun resume() {
      controller.performRestore(null)
      lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
      if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.CREATED)) {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
      }
    }
  }
}

@OptIn(ExperimentalComposeViewContextApi::class)
internal fun renderComposableToBitmap(
  context: Context,
  composeViewContext: ComposeViewContext,
  canvasSize: DpSize,
  config: ImageBitmapConfig? = ImageBitmapConfig.Rgb565,
  composableContent: @Composable () -> Unit,
): ImageBitmap {
  val density = Density(context)
  val intSize = with(density) { canvasSize.toSize().roundedToIntSize() }
  require(intSize.width > 0 && intSize.height > 0) { "pixel size must not have zero dimension" }

  val composeView = ComposeView(context)
  try {
    composeView.setContent(composableContent)
    composeView.createComposition(composeViewContext)

    val widthSpec = View.MeasureSpec.makeMeasureSpec(intSize.width, View.MeasureSpec.EXACTLY)
    val heightSpec = View.MeasureSpec.makeMeasureSpec(intSize.height, View.MeasureSpec.EXACTLY)
    composeView.measure(widthSpec, heightSpec)
    composeView.layout(0, 0, intSize.width, intSize.height)

    val bitmap = Bitmap.createBitmap(intSize.width, intSize.height, Bitmap.Config.ARGB_8888)
    composeView.draw(Canvas(bitmap))

    val imageBitmap = bitmap.asImageBitmap()
    return if (config != null && config != ImageBitmapConfig.Argb8888) {
      imageBitmap.convert(config)
    } else {
      imageBitmap
    }
  } finally {
    composeView.disposeComposition()
  }
}

private fun Size.roundedToIntSize(): IntSize = IntSize(width.toInt(), height.toInt())

internal fun ImageBitmapConfig.toBitmapConfig(): Bitmap.Config {
  return if (this == ImageBitmapConfig.Argb8888) {
    Bitmap.Config.ARGB_8888
  } else if (this == ImageBitmapConfig.Alpha8) {
    Bitmap.Config.ALPHA_8
  } else if (this == ImageBitmapConfig.Rgb565) {
    Bitmap.Config.RGB_565
  } else if (this == ImageBitmapConfig.F16) {
    Bitmap.Config.RGBA_F16
  } else if (this == ImageBitmapConfig.Gpu) {
    Bitmap.Config.HARDWARE
  } else {
    Bitmap.Config.ARGB_8888
  }
}

internal fun ImageBitmap.convert(config: ImageBitmapConfig): ImageBitmap {
  return this.asAndroidBitmap().copy(config.toBitmapConfig(), false).asImageBitmap()
}
