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

package com.google.android.horologist.remotecompose.lottie

import androidx.annotation.RawRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.remote.core.RemoteClock
import androidx.compose.remote.creation.compose.capture.rememberRemoteDocument
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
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

@OptIn(ExperimentalRemotePlayerApi::class)
@Composable
internal fun LottiePreview(
  @RawRes animationResId: Int,
  modifier: Modifier = Modifier,
  slotMap: SlotMap = SlotMap.Empty,
  clock: RemoteClock = RemoteClock.SYSTEM,
  progress: Float? = null,
) {
  RemoteComposePlayerFlags.isEmbeddedPlayerEnabled = true
  val doc =
    rememberRemoteDocument(clock = clock) {
      val progressVar =
        if (progress != null) {
          rememberNamedRemoteFloat("progress", 0f.rf)
        } else {
          null
        }
      LottieAnimation(
        rawRes = animationResId,
        slotMap = slotMap,
        progress = progressVar,
        modifier = RemoteModifier.fillMaxSize(),
      )
    }
  doc.value?.let { document ->
    val playerState = rememberRcPlayerState(document)
    if (progress != null) {
      val progressState = playerState.floatState("progress")
      progressState.value = progress
      SideEffect { progressState.value = progress }
    }
    RcPlayer(state = playerState, modifier = modifier)
  }
}

@Composable
internal fun LottieAnimatedPreview(
  @RawRes animationResId: Int,
  modifier: Modifier = Modifier,
  slotMap: SlotMap = SlotMap.Empty,
  durationMillis: Int = 1000,
) {
  val progress = remember(animationResId, durationMillis) { Animatable(0f) }
  LaunchedEffect(progress) {
    progress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = durationMillis, easing = LinearEasing),
    )
  }
  LottiePreview(
    animationResId = animationResId,
    modifier = modifier,
    slotMap = slotMap,
    progress = progress.value,
  )
}
