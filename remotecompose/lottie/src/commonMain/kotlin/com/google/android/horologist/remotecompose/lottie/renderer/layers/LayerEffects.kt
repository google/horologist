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
  "RestrictedApi",
) // RemoteCanvas, RemoteDrawScope.remoteCanvas, RemoteImageBitmap.createOffscreenRemoteBitmap

package com.google.android.horologist.remotecompose.lottie.renderer.layers

import androidx.compose.remote.creation.RemoteComposeWriter
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteCanvas
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.drawWithContent
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.state.RemoteBlendMode
import androidx.compose.remote.creation.compose.state.RemoteImageBitmap
import androidx.compose.remote.creation.compose.state.RemotePaint
import androidx.compose.remote.creation.compose.state.RemotePaintingStyle
import androidx.compose.remote.creation.compose.state.abs
import androidx.compose.remote.creation.compose.state.clamp
import androidx.compose.remote.creation.compose.state.min
import androidx.compose.remote.creation.compose.state.rb
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import com.google.android.horologist.remotecompose.lottie.LocalAnimationSettings
import com.google.android.horologist.remotecompose.lottie.LottieSettings
import com.google.android.horologist.remotecompose.lottie.format.graphicelement.grouping.Transform
import com.google.android.horologist.remotecompose.lottie.format.layer.BlendMode as LottieBlendMode
import com.google.android.horologist.remotecompose.lottie.format.layer.ImageLayer
import com.google.android.horologist.remotecompose.lottie.format.layer.Layer
import com.google.android.horologist.remotecompose.lottie.format.layer.MatteMode
import com.google.android.horologist.remotecompose.lottie.format.layer.PrecompLayer
import com.google.android.horologist.remotecompose.lottie.format.layer.ShapeLayer
import com.google.android.horologist.remotecompose.lottie.format.layer.SolidColorLayer
import com.google.android.horologist.remotecompose.lottie.format.layer.TextLayer
import com.google.android.horologist.remotecompose.lottie.format.mask.MaskMode
import com.google.android.horologist.remotecompose.lottie.renderer.buildRemotePathFromBezier
import com.google.android.horologist.remotecompose.lottie.renderer.computeInverseScale
import com.google.android.horologist.remotecompose.lottie.renderer.inverseTransform
import com.google.android.horologist.remotecompose.lottie.renderer.properties.animateBezier
import com.google.android.horologist.remotecompose.lottie.renderer.properties.animateScalar
import com.google.android.horologist.remotecompose.lottie.renderer.transform

internal val LocalEffectSurface = compositionLocalOf<RemoteImageBitmap?> { null }

/**
 * Each component has a separate recorder, so carry its containing bitmap across component
 * boundaries. When drawing directly to the screen (`surface == null`), apply viewport fit-scaling
 * inside the child [RemoteCanvas] so hardware `RenderNode` clipping (`useRenderNodes = true`) clips
 * at the scaled bounds rather than clipping raw Lottie coordinates to the smaller layout box.
 */
internal fun RemoteCanvas.withContainingSurface(
  surface: RemoteImageBitmap?,
  settings: LottieSettings,
  block: () -> Unit,
) {
  if (surface == null) {
    val lottieWidth = settings.width.rf
    val lottieHeight = settings.height.rf
    val canvasWidth = drawScope.size.width
    val canvasHeight = drawScope.size.height

    val scale = min(canvasWidth / lottieWidth, canvasHeight / lottieHeight)
    val dx = (canvasWidth - lottieWidth * scale) / 2.rf
    val dy = (canvasHeight - lottieHeight * scale) / 2.rf

    save()
    translate(dx, dy)
    scale(scale, scale)
    try {
      block()
    } finally {
      restore()
    }
  } else {
    drawToOffscreenBitmap(surface) { block() }
  }
}

/** Clips the content to [rect], which is in the coordinates that [transforms] lead to. */
private fun RemoteModifier.clipToRect(
  rect: LottieRect,
  transforms: List<Transform>,
  settings: LottieSettings,
  fitToViewport: Boolean,
): RemoteModifier = drawWithContent {
  val canvas = remoteCanvas
  canvas.save()
  if (fitToViewport) {
    val lottieWidth = settings.width.rf
    val lottieHeight = settings.height.rf
    val scale = min(size.width / lottieWidth, size.height / lottieHeight)
    val invScale = computeInverseScale(scale)
    val dx = (size.width - lottieWidth * scale) / 2.rf
    val dy = (size.height - lottieHeight * scale) / 2.rf
    canvas.translate(dx, dy)
    canvas.scale(scale, scale)
    for (t in transforms) transform(t, null, settings, canvas)
    canvas.clipRect(rect.left.rf, rect.top.rf, rect.right.rf, rect.bottom.rf)
    for (t in transforms.reversed()) inverseTransform(t, settings, canvas)
    canvas.scale(invScale, invScale)
    canvas.translate(-dx, -dy)
  } else {
    for (t in transforms) transform(t, null, settings, canvas)
    canvas.clipRect(rect.left.rf, rect.top.rf, rect.right.rf, rect.bottom.rf)
    for (t in transforms.reversed()) inverseTransform(t, settings, canvas)
  }
  drawContent()
  canvas.restore()
}

private fun Layer.asVisible(): Layer =
  when (this) {
    is ShapeLayer -> copy(hidden = false.rb, matteTarget = 0)
    is SolidColorLayer -> copy(hidden = false.rb, matteTarget = 0)
    is ImageLayer -> copy(hidden = false.rb, matteTarget = 0)
    is TextLayer -> copy(hidden = false.rb, matteTarget = 0)
    is PrecompLayer -> copy(hidden = false.rb, matteTarget = 0)
    else -> this
  }

/** Applies effects to a rendered layer composite, not to its individual child paints. */
@Composable
@RemoteComposable
internal fun LayerEffects(
  layer: Layer,
  parentTransforms: Map<Int?, List<Transform>>,
  extraTransform: Transform?,
  matte: MatteContext?,
) {
  check(matte?.matteMode !in listOf(MatteMode.Luma, MatteMode.InvertedLuma)) {
    "Luminance mattes need software color-matrix compositing, which the RC alpha19 player does not support"
  }
  val settings = LocalAnimationSettings.current
  val transforms =
    listOfNotNull(extraTransform) +
      (parentTransforms[layer.index] ?: parentTransforms[null].orEmpty()) +
      listOfNotNull(layer.transform)
  val masks = layer.masksProperties.filter { it.mode != MaskMode.None && it.path != null }
  if (
    layer is PrecompLayer &&
      layer.width != null &&
      layer.height != null &&
      matte == null &&
      masks.isEmpty() &&
      (layer.blendMode == null || layer.blendMode == LottieBlendMode.Normal)
  ) {
    val containingSurface = LocalEffectSurface.current
    // Clipping alone needs no bitmap: retain vector resolution at the player's actual scale.
    RemoteBox(
      modifier =
        RemoteModifier.fillMaxSize()
          .clipToRect(
            LottieRect(0f, 0f, layer.width, layer.height),
            transforms,
            settings,
            fitToViewport = containingSurface == null,
          ),
    ) {
      Layer(layer, parentTransforms, extraTransform, effectsApplied = true)
    }
    return
  }
  val containingSurface = LocalEffectSurface.current
  // An opaque rectangular matte only cuts its target, so clip to it and skip the bitmaps. A target
  // inside another effect draws into that effect's bitmap, which a clip out here can't reach.
  if (
    containingSurface == null &&
      masks.isEmpty() &&
      (layer.blendMode == null || layer.blendMode == LottieBlendMode.Normal)
  ) {
    val clip = matte?.asRectClip(layer)
    if (clip != null) {
      RemoteBox(
        modifier =
          RemoteModifier.fillMaxSize()
            .clipToRect(clip.rect, clip.transforms, settings, fitToViewport = true),
      ) {
        Layer(layer, parentTransforms, extraTransform, effectsApplied = true)
      }
      return
    }
  }
  val width = settings.width.toInt()
  val height = settings.height.toInt()
  require(width in 1..32767 && height in 1..32767 && width.toLong() * height <= 16_777_216) {
    "Layer effects require a positive offscreen surface of at most 16 megapixels"
  }
  val target = remember(layer) { RemoteImageBitmap.createOffscreenRemoteBitmap(width, height) }
  val maskBitmap = remember(layer) { RemoteImageBitmap.createOffscreenRemoteBitmap(width, height) }
  val maskPart = remember(layer) { RemoteImageBitmap.createOffscreenRemoteBitmap(width, height) }
  val matteBitmap = remember(matte) { RemoteImageBitmap.createOffscreenRemoteBitmap(width, height) }
  val withoutMasks =
    when (layer) {
      is ShapeLayer -> layer.copy(masks = null)
      is SolidColorLayer -> layer.copy(masks = null)
      is ImageLayer -> layer.copy(masks = null)
      is TextLayer -> layer.copy(masks = null)
      is PrecompLayer -> layer.copy(masks = null)
      else -> layer
    }
  val whiteRc = 0xFFFFFFFF.toInt().rc
  val opaque = RemotePaint { color = whiteRc }
  val keepAlpha = RemotePaint {
    color = whiteRc
    blendMode = RemoteBlendMode.DstIn
  }
  val removeAlpha = RemotePaint {
    color = whiteRc
    blendMode = RemoteBlendMode.DstOut
  }
  // Offscreen bitmaps do not have recording-time platform image dimensions.
  fun RemoteCanvas.drawSurface(bitmap: RemoteImageBitmap, paint: RemotePaint) =
    drawScaledBitmap(
      bitmap,
      0f.rf,
      0f.rf,
      width.rf,
      height.rf,
      0f.rf,
      0f.rf,
      width.rf,
      height.rf,
      RemoteComposeWriter.IMAGE_SCALE_FILL_BOUNDS,
      1f.rf,
      null,
      paint,
    )
  RemoteBox(modifier = RemoteModifier.fillMaxSize()) {
    // 1. Clear offscreen buffers before children render into them
    RemoteCanvas(modifier = RemoteModifier.fillMaxSize()) {
      remoteCanvas.drawToOffscreenBitmap(target, 0) {}
      if (matte != null) {
        remoteCanvas.drawToOffscreenBitmap(matteBitmap, 0) {}
      }
    }
    // 2. Render matte layer (if present) and target layer into their respective offscreen surfaces
    if (matte != null) {
      CompositionLocalProvider(LocalEffectSurface provides matteBitmap) {
        Layer(
          matte.matteLayer.asVisible(),
          parentTransforms + (matte.matteLayer.index to matte.matteTransforms),
        )
      }
    }
    CompositionLocalProvider(LocalEffectSurface provides target) {
      Layer(withoutMasks, parentTransforms, extraTransform, effectsApplied = true)
    }
    // 3. Apply masks and matte compositing onto target, then draw target onto containing surface
    RemoteCanvas(modifier = RemoteModifier.fillMaxSize()) {
      val canvas = remoteCanvas
      if (masks.isNotEmpty()) {
        val initial =
          if (masks.first().mode in listOf(MaskMode.Subtract, MaskMode.Intersect)) -1 else 0
        canvas.drawToOffscreenBitmap(maskBitmap, initial) {}
        for (mask in masks) {
          val opacity = clamp(animateScalar(mask.opacity, settings) / 100f.rf, 0f.rf, 1f.rf)
          val expansion = animateScalar(mask.expansion, settings)
          canvas.drawToOffscreenBitmap(maskPart, if (mask.inverted) -1 else 0) {
            canvas.save()
            for (t in transforms) transform(t, null, settings, canvas)
            val path =
              canvas.buildRemotePathFromBezier(animateBezier(checkNotNull(mask.path), settings))
            val paint = if (mask.inverted) removeAlpha else opaque
            canvas.drawPath(path, paint = paint)
            canvas.drawConditionally(expansion.isGreaterThan(0f.rf)) {
              canvas.drawPath(
                path,
                paint =
                  RemotePaint {
                    color = whiteRc
                    style = RemotePaintingStyle.Stroke
                    strokeWidth = abs(expansion) * 2f.rf
                    blendMode =
                      if (mask.inverted) RemoteBlendMode.DstOut else RemoteBlendMode.SrcOver
                  },
              )
            }
            canvas.drawConditionally(expansion.isLessThan(0f.rf)) {
              canvas.drawPath(
                path,
                paint =
                  RemotePaint {
                    color = whiteRc
                    style = RemotePaintingStyle.Stroke
                    strokeWidth = abs(expansion) * 2f.rf
                    blendMode =
                      if (mask.inverted) RemoteBlendMode.SrcOver else RemoteBlendMode.DstOut
                  },
              )
            }
            canvas.restore()
            // Scale the completed (possibly inverted) mask once, including its transparent
            // area.
            canvas.drawRect(
              0f.rf,
              0f.rf,
              width.toFloat().rf,
              height.toFloat().rf,
              RemotePaint {
                color = whiteRc.copy(alpha = opacity)
                blendMode = RemoteBlendMode.DstIn
              },
            )
          }
          val mode =
            when (mask.mode) {
              MaskMode.Subtract -> RemoteBlendMode.DstOut
              MaskMode.Intersect -> RemoteBlendMode.DstIn
              MaskMode.Difference -> RemoteBlendMode.Xor
              MaskMode.Lighten -> RemoteBlendMode.Lighten
              MaskMode.Darken -> RemoteBlendMode.Darken
              else -> RemoteBlendMode.SrcOver
            }
          canvas.drawToOffscreenBitmap(maskBitmap) {
            canvas.drawSurface(
              maskPart,
              RemotePaint {
                color = whiteRc
                blendMode = mode
              },
            )
          }
        }
        canvas.drawToOffscreenBitmap(target) { canvas.drawSurface(maskBitmap, keepAlpha) }
      }
      if (matte != null) {
        val inverted = matte.matteMode in listOf(MatteMode.InvertedAlpha, MatteMode.InvertedLuma)
        canvas.drawToOffscreenBitmap(target) {
          canvas.drawSurface(matteBitmap, if (inverted) removeAlpha else keepAlpha)
        }
      }
      canvas.withContainingSurface(containingSurface, settings) {
        canvas.drawSurface(
          target,
          RemotePaint {
            color = whiteRc
            blendMode = layerBlendMode(layer.blendMode)
          },
        )
      }
    }
  }
}

private fun layerBlendMode(mode: LottieBlendMode?): RemoteBlendMode =
  when (mode) {
    null,
    LottieBlendMode.Normal -> RemoteBlendMode.SrcOver
    LottieBlendMode.Multiply -> RemoteBlendMode.Multiply
    LottieBlendMode.Screen -> RemoteBlendMode.Screen
    LottieBlendMode.Overlay -> RemoteBlendMode.Overlay
    LottieBlendMode.Darken -> RemoteBlendMode.Darken
    LottieBlendMode.Lighten -> RemoteBlendMode.Lighten
    LottieBlendMode.ColorDodge -> RemoteBlendMode.ColorDodge
    LottieBlendMode.ColorBurn -> RemoteBlendMode.ColorBurn
    LottieBlendMode.HardLight -> RemoteBlendMode.Hardlight
    LottieBlendMode.SoftLight -> RemoteBlendMode.Softlight
    LottieBlendMode.Difference -> RemoteBlendMode.Difference
    LottieBlendMode.Exclusion -> RemoteBlendMode.Exclusion
    LottieBlendMode.Hue -> RemoteBlendMode.Hue
    LottieBlendMode.Saturation -> RemoteBlendMode.Saturation
    LottieBlendMode.Color -> RemoteBlendMode.Color
    LottieBlendMode.Luminosity -> RemoteBlendMode.Luminosity
    LottieBlendMode.Add -> RemoteBlendMode.Plus
    LottieBlendMode.HardMix -> error("Hard-mix blending is not supported by the RC player")
  }
