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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.remote.creation.compose.capture.rememberRemoteDocument
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.background
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.state.RemoteColor
import androidx.compose.remote.creation.compose.state.rememberNamedRemoteFloat
import androidx.compose.remote.creation.compose.state.rf
import androidx.compose.remote.player.compose.ExperimentalRemotePlayerApi
import androidx.compose.remote.player.compose.RemoteComposePlayerFlags
import androidx.compose.remote.player.compose.embedded.RcPlayer
import androidx.compose.remote.player.compose.embedded.rememberRcPlayerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ee.schimke.composeai.preview.AnimatedPreview

@OptIn(ExperimentalRemotePlayerApi::class)
@Composable
internal fun RemoteCounterPreviewHost(
  widthDp: Int,
  heightDp: Int,
  staticTimeSec: Float? = null,
  cycleDurationMs: Int = 3200,
  content: @RemoteComposable @Composable () -> Unit,
) {
  RemoteComposePlayerFlags.isEmbeddedPlayerEnabled = true
  val timeSec =
    if (staticTimeSec != null) {
      staticTimeSec
    } else {
      val anim = remember(cycleDurationMs) { Animatable(0f) }
      LaunchedEffect(anim, cycleDurationMs) {
        anim.animateTo(
          targetValue = cycleDurationMs / 1000f,
          animationSpec = tween(durationMillis = cycleDurationMs, easing = LinearEasing),
        )
      }
      anim.value
    }

  val doc = rememberRemoteDocument { content() }
  Box(modifier = Modifier.size(widthDp.dp, heightDp.dp).background(Color.Black)) {
    doc.value?.let { document ->
      val playerState = rememberRcPlayerState(document)
      val timeState = playerState.floatState("preview_time_sec")
      timeState.value = timeSec
      SideEffect { timeState.value = timeSec }
      RcPlayer(state = playerState, modifier = Modifier.size(widthDp.dp, heightDp.dp))
    }
  }
}

// ============================================================================
// 1. Keyframe Previews (3,238 -> 4,238 -> Mid-Roll -> 6,450)
// ============================================================================

@Preview(
  name = "Step 1 - Initial 3,238",
  group = "1-Keyframes",
  showBackground = true,
  backgroundColor = 0xFF000000,
  widthDp = 232,
  heightDp = 96,
)
@Composable
fun StepsCounterInitial3238Preview() {
  RemoteCounterPreviewHost(widthDp = 232, heightDp = 96, staticTimeSec = 0.0f) {
    RemoteBox(
      modifier = RemoteModifier.fillMaxSize().background(RemoteColor.Black),
      contentAlignment = RemoteAlignment.Center,
    ) {
      RemoteStepsPillCard(
        fromSteps = 3238f.rf,
        toSteps = 4238f.rf,
        progress = 0.0f.rf,
        style = CounterAnimationStyle.STAGGERED_CASCADE,
      )
    }
  }
}

@Preview(
  name = "Step 2 - After +1000 (4,238)",
  group = "1-Keyframes",
  showBackground = true,
  backgroundColor = 0xFF000000,
  widthDp = 232,
  heightDp = 96,
)
@Composable
fun StepsCounter4238Preview() {
  RemoteCounterPreviewHost(widthDp = 232, heightDp = 96, staticTimeSec = 0.0f) {
    RemoteBox(
      modifier = RemoteModifier.fillMaxSize().background(RemoteColor.Black),
      contentAlignment = RemoteAlignment.Center,
    ) {
      RemoteStepsPillCard(
        fromSteps = 4238f.rf,
        toSteps = 6450f.rf,
        progress = 0.0f.rf,
        style = CounterAnimationStyle.STAGGERED_CASCADE,
      )
    }
  }
}

@Preview(
  name = "Step 3 - Mid-Roll Wave (4,238 to 6,450)",
  group = "1-Keyframes",
  showBackground = true,
  backgroundColor = 0xFF000000,
  widthDp = 232,
  heightDp = 96,
)
@Composable
fun StepsCounterMidRollWavePreview() {
  RemoteCounterPreviewHost(widthDp = 232, heightDp = 96, staticTimeSec = 0.0f) {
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

@Preview(
  name = "Step 4 - Settled (6,450)",
  group = "1-Keyframes",
  showBackground = true,
  backgroundColor = 0xFF000000,
  widthDp = 232,
  heightDp = 96,
)
@Composable
fun StepsCounterSettled6450Preview() {
  RemoteCounterPreviewHost(widthDp = 232, heightDp = 96, staticTimeSec = 0.0f) {
    RemoteBox(
      modifier = RemoteModifier.fillMaxSize().background(RemoteColor.Black),
      contentAlignment = RemoteAlignment.Center,
    ) {
      RemoteStepsPillCard(
        fromSteps = 4238f.rf,
        toSteps = 6450f.rf,
        progress = 1.0f.rf,
        style = CounterAnimationStyle.STAGGERED_CASCADE,
      )
    }
  }
}

// ============================================================================
// 2. Animated Previews (@AnimatedPreview) for Each Animation Style
// ============================================================================

@Preview(
  name = "Animated Style 1 - Directional Sync",
  group = "2-Animated-Styles",
  showBackground = true,
  backgroundColor = 0xFF000000,
  widthDp = 232,
  heightDp = 96,
)
@AnimatedPreview(durationMs = 3200, frameIntervalMs = 100, showCurves = false)
@Composable
fun AnimatedStyle1DirectionalSyncPreview() {
  RemoteCounterPreviewHost(widthDp = 232, heightDp = 96, cycleDurationMs = 3200) {
    val t = rememberNamedRemoteFloat("preview_time_sec", 0f.rf)
    val (fromSteps, toSteps, progress) = computeTimelineTransition(t, stageDurationSec = 1.6f)
    RemoteBox(
      modifier = RemoteModifier.fillMaxSize().background(RemoteColor.Black),
      contentAlignment = RemoteAlignment.Center,
    ) {
      RemoteStepsPillCard(
        fromSteps = fromSteps,
        toSteps = toSteps,
        progress = progress,
        style = CounterAnimationStyle.DIRECTIONAL_SYNCHRONIZED,
        subtitleOverride = "Steps • 1. Dir Sync",
      )
    }
  }
}

@Preview(
  name = "Animated Style 2 - Quickest Per-Digit",
  group = "2-Animated-Styles",
  showBackground = true,
  backgroundColor = 0xFF000000,
  widthDp = 232,
  heightDp = 96,
)
@AnimatedPreview(durationMs = 3200, frameIntervalMs = 100, showCurves = false)
@Composable
fun AnimatedStyle2ShortestPathPreview() {
  RemoteCounterPreviewHost(widthDp = 232, heightDp = 96, cycleDurationMs = 3200) {
    val t = rememberNamedRemoteFloat("preview_time_sec", 0f.rf)
    val (fromSteps, toSteps, progress) = computeTimelineTransition(t, stageDurationSec = 0.8f)
    RemoteBox(
      modifier = RemoteModifier.fillMaxSize().background(RemoteColor.Black),
      contentAlignment = RemoteAlignment.Center,
    ) {
      RemoteStepsPillCard(
        fromSteps = fromSteps,
        toSteps = toSteps,
        progress = progress,
        style = CounterAnimationStyle.SHORTEST_PATH,
        subtitleOverride = "Steps • 2. Quickest",
      )
    }
  }
}

@Preview(
  name = "Animated Style 3 - Staggered Cascade",
  group = "2-Animated-Styles",
  showBackground = true,
  backgroundColor = 0xFF000000,
  widthDp = 232,
  heightDp = 96,
)
@AnimatedPreview(durationMs = 3200, frameIntervalMs = 100, showCurves = false)
@Composable
fun AnimatedStyle3StaggeredCascadePreview() {
  RemoteCounterPreviewHost(widthDp = 232, heightDp = 96, cycleDurationMs = 3200) {
    val t = rememberNamedRemoteFloat("preview_time_sec", 0f.rf)
    val (fromSteps, toSteps, progress) = computeTimelineTransition(t, stageDurationSec = 1.6f)
    RemoteBox(
      modifier = RemoteModifier.fillMaxSize().background(RemoteColor.Black),
      contentAlignment = RemoteAlignment.Center,
    ) {
      RemoteStepsPillCard(
        fromSteps = fromSteps,
        toSteps = toSteps,
        progress = progress,
        style = CounterAnimationStyle.STAGGERED_CASCADE,
        subtitleOverride = "Steps • 3. Cascade",
      )
    }
  }
}

@Preview(
  name = "Animated Style 4 - Carry Odometer",
  group = "2-Animated-Styles",
  showBackground = true,
  backgroundColor = 0xFF000000,
  widthDp = 232,
  heightDp = 96,
)
@AnimatedPreview(durationMs = 3200, frameIntervalMs = 100, showCurves = false)
@Composable
fun AnimatedStyle4CarryOdometerPreview() {
  RemoteCounterPreviewHost(widthDp = 232, heightDp = 96, cycleDurationMs = 3200) {
    val t = rememberNamedRemoteFloat("preview_time_sec", 0f.rf)
    val (fromSteps, toSteps, progress) = computeTimelineTransition(t, stageDurationSec = 1.6f)
    RemoteBox(
      modifier = RemoteModifier.fillMaxSize().background(RemoteColor.Black),
      contentAlignment = RemoteAlignment.Center,
    ) {
      RemoteStepsPillCard(
        fromSteps = fromSteps,
        toSteps = toSteps,
        progress = progress,
        style = CounterAnimationStyle.CARRY_ODOMETER,
        subtitleOverride = "Steps • 4. Odometer",
      )
    }
  }
}

@Preview(
  name = "All 4 Animation Styles Comparison",
  group = "3-Comparison",
  showBackground = true,
  backgroundColor = 0xFF0D140A,
  widthDp = 260,
  heightDp = 236,
)
@AnimatedPreview(durationMs = 3200, frameIntervalMs = 100, showCurves = false)
@Composable
fun AnimatedAllStylesComparisonPreview() {
  RemoteCounterPreviewHost(widthDp = 260, heightDp = 236, cycleDurationMs = 3200) {
    val t = rememberNamedRemoteFloat("preview_time_sec", 0f.rf)
    val (fromSteps, toSteps, progress) = computeTimelineTransition(t, stageDurationSec = 1.6f)
    RemoteAnimatedCounterComparisonDemo(
      fromSteps = fromSteps,
      toSteps = toSteps,
      progressOverride = progress,
    )
  }
}

// ============================================================================
// 4. Interactive Numeric Counter Label Next to RAND() Button
// ============================================================================

@Preview(
  name = "Randomize Button + Counter (Directional Sync)",
  group = "4-Randomize-Button",
  showBackground = true,
  backgroundColor = 0xFF000000,
  widthDp = 252,
  heightDp = 96,
)
@AnimatedPreview(durationMs = 3200, frameIntervalMs = 100, showCurves = false)
@Composable
fun AnimatedRandomizeCounterDirectionalPreview() {
  RemoteCounterPreviewHost(widthDp = 252, heightDp = 96, cycleDurationMs = 3200) {
    val t = rememberNamedRemoteFloat("preview_time_sec", 0f.rf)
    val (fromSteps, toSteps, progress) = computeTimelineTransition(t, stageDurationSec = 1.6f)
    RemoteBox(
      modifier = RemoteModifier.fillMaxSize().background(RemoteColor.Black),
      contentAlignment = RemoteAlignment.Center,
    ) {
      RemoteRandomizeCounterCard(
        style = CounterAnimationStyle.DIRECTIONAL_SYNCHRONIZED,
        fallbackFromSteps = fromSteps,
        fallbackToSteps = toSteps,
        fallbackProgress = progress,
      )
    }
  }
}

@Preview(
  name = "Randomize Button + Counter (Shortest Path)",
  group = "4-Randomize-Button",
  showBackground = true,
  backgroundColor = 0xFF000000,
  widthDp = 252,
  heightDp = 96,
)
@AnimatedPreview(durationMs = 3200, frameIntervalMs = 100, showCurves = false)
@Composable
fun AnimatedRandomizeCounterShortestPathPreview() {
  RemoteCounterPreviewHost(widthDp = 252, heightDp = 96, cycleDurationMs = 3200) {
    val t = rememberNamedRemoteFloat("preview_time_sec", 0f.rf)
    val (fromSteps, toSteps, progress) = computeTimelineTransition(t, stageDurationSec = 0.8f)
    RemoteBox(
      modifier = RemoteModifier.fillMaxSize().background(RemoteColor.Black),
      contentAlignment = RemoteAlignment.Center,
    ) {
      RemoteRandomizeCounterCard(
        style = CounterAnimationStyle.SHORTEST_PATH,
        fallbackFromSteps = fromSteps,
        fallbackToSteps = toSteps,
        fallbackProgress = progress,
      )
    }
  }
}

@Preview(
  name = "Randomize Button + Counter (Staggered Cascade)",
  group = "4-Randomize-Button",
  showBackground = true,
  backgroundColor = 0xFF000000,
  widthDp = 252,
  heightDp = 96,
)
@AnimatedPreview(durationMs = 3200, frameIntervalMs = 100, showCurves = false)
@Composable
fun AnimatedRandomizeCounterCascadePreview() {
  RemoteCounterPreviewHost(widthDp = 252, heightDp = 96, cycleDurationMs = 3200) {
    val t = rememberNamedRemoteFloat("preview_time_sec", 0f.rf)
    val (fromSteps, toSteps, progress) = computeTimelineTransition(t, stageDurationSec = 1.6f)
    RemoteBox(
      modifier = RemoteModifier.fillMaxSize().background(RemoteColor.Black),
      contentAlignment = RemoteAlignment.Center,
    ) {
      RemoteRandomizeCounterCard(
        style = CounterAnimationStyle.STAGGERED_CASCADE,
        fallbackFromSteps = fromSteps,
        fallbackToSteps = toSteps,
        fallbackProgress = progress,
      )
    }
  }
}
