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

package com.google.android.horologist.tiles

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.platform.ComposeViewContext
import androidx.compose.ui.platform.ExperimentalComposeViewContextApi
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.ui.unit.DpSize
import androidx.test.core.app.ActivityScenario
import com.google.android.horologist.tiles.composable.ComposableBitmapRenderer
import com.google.android.horologist.tiles.composable.renderComposableToBitmap

class RobolectricComposableBitmapRenderer : ComposableBitmapRenderer {
  @OptIn(ExperimentalComposeViewContextApi::class)
  override suspend fun renderComposableToBitmap(
    canvasSize: DpSize,
    config: ImageBitmapConfig?,
    composableContent: @Composable () -> Unit,
  ): ImageBitmap {
    val scenario = ActivityScenario.launch(ComponentActivity::class.java)

    return scenario.use {
      lateinit var bitmap: ImageBitmap
      scenario.onActivity { activity ->
        val contentView = activity.findViewById<View>(android.R.id.content)
        val recomposer =
          contentView.createLifecycleAwareWindowRecomposer(lifecycle = activity.lifecycle)
        try {
          val composeViewContext =
            ComposeViewContext(
              view = contentView,
              compositionContext = recomposer,
              lifecycleOwner = activity,
              savedStateRegistryOwner = activity,
              viewModelStoreOwner = activity,
            )
          bitmap =
            renderComposableToBitmap(
              context = activity,
              composeViewContext = composeViewContext,
              canvasSize = canvasSize,
              config = config,
              composableContent = composableContent,
            )
        } finally {
          recomposer.cancel()
        }
      }
      bitmap
    }
  }
}
