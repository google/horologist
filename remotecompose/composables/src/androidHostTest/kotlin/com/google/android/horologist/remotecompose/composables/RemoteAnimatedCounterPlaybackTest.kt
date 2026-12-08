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

@file:Suppress("RestrictedApi")

package com.google.android.horologist.remotecompose.composables

import androidx.compose.foundation.layout.size
import androidx.compose.remote.creation.compose.capture.rememberRemoteDocument
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.background
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.state.RemoteColor
import androidx.compose.remote.creation.compose.state.rf
import androidx.compose.remote.player.compose.RemoteComposePlayerFlags
import androidx.compose.remote.player.compose.embedded.RcPlayer
import androidx.compose.remote.player.compose.embedded.rememberRcPlayerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class RemoteAnimatedCounterPlaybackTest {
  @get:Rule val composeRule = createComposeRule()

  @Composable
  private fun RenderHost(
    widthDp: Int,
    heightDp: Int,
    content: @RemoteComposable @Composable () -> Unit,
  ) {
    RemoteComposePlayerFlags.isEmbeddedPlayerEnabled = true
    val doc = rememberRemoteDocument { content() }
    doc.value?.let { document ->
      val playerState = rememberRcPlayerState(document)
      RcPlayer(state = playerState, modifier = Modifier.size(widthDp.dp, heightDp.dp))
    }
  }

  @Test
  fun stepsCounterMidRollRenders() {
    composeRule.setContent {
      RenderHost(widthDp = 232, heightDp = 96) {
        RemoteBox(
          modifier = RemoteModifier.fillMaxSize().background(RemoteColor.Black),
          contentAlignment = RemoteAlignment.Center,
        ) {
          RemoteStepsPillCard(
            fromSteps = 4238f.rf,
            toSteps = 6450f.rf,
            progress = 0.44f.rf,
            style = CounterAnimationStyle.STAGGERED_CASCADE,
          )
        }
      }
    }
    composeRule.waitForIdle()
  }

  @Test
  fun comparisonDemoRenders() {
    composeRule.setContent {
      RenderHost(widthDp = 260, heightDp = 236) { RemoteAnimatedCounterComparisonDemo() }
    }
    composeRule.waitForIdle()
  }

  @Test
  fun randomizeCounterRenders() {
    composeRule.setContent {
      RenderHost(widthDp = 252, heightDp = 96) {
        RemoteRandomizeCounterCard(style = CounterAnimationStyle.DIRECTIONAL_SYNCHRONIZED)
      }
    }
    composeRule.waitForIdle()
  }
}
