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

package com.google.android.horologist.remotecompose.composables

import androidx.compose.ui.test.junit4.v2.createComposeRule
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

  @Test
  fun stepsCounterKeyframePreviewsRender() {
    composeRule.setContent { StepsCounterMidRollWavePreview() }
    composeRule.waitForIdle()
  }

  @Test
  fun comparisonDemoPreviewRenders() {
    composeRule.setContent { AnimatedAllStylesComparisonPreview() }
    composeRule.waitForIdle()
  }

  @Test
  fun randomizeCounterPreviewRenders() {
    composeRule.setContent { AnimatedRandomizeCounterDirectionalPreview() }
    composeRule.waitForIdle()
  }
}
