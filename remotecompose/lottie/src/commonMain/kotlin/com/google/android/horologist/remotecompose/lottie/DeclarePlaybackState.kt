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

@file:Suppress(
  "RestrictedApi", // remote-creation-core, RemoteCanvas, RemoteComposeCreationState,
  // RemoteDrawScope.remoteCanvas, RemoteDrawScope.remoteComposeCreationState,
  // RemoteFloat.getFloatIdForCreationState
  "INVISIBLE_REFERENCE",
  "INVISIBLE_MEMBER", // RemoteCanvas.recordRenderingOp
)

package com.google.android.horologist.remotecompose.lottie

import androidx.compose.remote.creation.compose.layout.RemoteCanvas
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.state.RemoteFloat
import androidx.compose.runtime.Composable
import com.google.android.horologist.remotecompose.lottie.renderer.properties.floatId

/** Declare named playback inputs before an effect's private draw-content stream references them. */
@Composable
@RemoteComposable
internal fun DeclarePlaybackState(frame: RemoteFloat) {
  RemoteCanvas(modifier = RemoteModifier) {
    val canvas = remoteCanvas
    canvas.recordRenderingOp {
      canvas.document.beginGlobal()
      frame.floatId(remoteComposeCreationState)
      canvas.document.endGlobal()
    }
  }
}
