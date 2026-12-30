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

package com.google.android.horologist.remotecompose.lottie.renderer.layers

import com.google.android.horologist.remotecompose.lottie.format.graphicelement.GraphicElement
import com.google.android.horologist.remotecompose.lottie.format.graphicelement.geometry.Path
import com.google.android.horologist.remotecompose.lottie.format.graphicelement.geometry.Rectangle
import com.google.android.horologist.remotecompose.lottie.format.graphicelement.grouping.Group
import com.google.android.horologist.remotecompose.lottie.format.graphicelement.grouping.Transform
import com.google.android.horologist.remotecompose.lottie.format.graphicelement.styles.Fill
import com.google.android.horologist.remotecompose.lottie.format.layer.BlendMode
import com.google.android.horologist.remotecompose.lottie.format.layer.Layer
import com.google.android.horologist.remotecompose.lottie.format.layer.MatteMode
import com.google.android.horologist.remotecompose.lottie.format.layer.ShapeLayer
import com.google.android.horologist.remotecompose.lottie.format.properties.BaseScalarProperty
import com.google.android.horologist.remotecompose.lottie.format.properties.StaticBezierProperty
import com.google.android.horologist.remotecompose.lottie.format.properties.StaticPositionProperty
import com.google.android.horologist.remotecompose.lottie.format.properties.StaticScalarProperty
import com.google.android.horologist.remotecompose.lottie.format.properties.StaticVectorProperty

/** A rectangle in Lottie coordinates. */
internal data class LottieRect(
  val left: Float,
  val top: Float,
  val right: Float,
  val bottom: Float,
)

/** The [rect] that a matte lets through, in the coordinates that [transforms] lead to. */
internal class MatteRectClip(val rect: LottieRect, val transforms: List<Transform>)

private fun BaseScalarProperty?.isConstant(expected: Float): Boolean =
  this == null ||
    (this is StaticScalarProperty && slotId == null && value.constantValueOrNull == expected)

/**
 * Whether a clip can go through this transform and back: rectangles stay rectangles, and no scale
 * reaches zero, which has no inverse.
 */
private fun Transform.keepsRectangles(): Boolean {
  val factors =
    (scale as? StaticVectorProperty)?.takeIf { it.slotId == null }?.value ?: return false
  return effectiveRotation.isConstant(0f) &&
    skew.isConstant(0f) &&
    factors.size >= 2 &&
    factors.take(2).all { (it.constantValueOrNull ?: 0f) != 0f }
}

/**
 * The clip that does the same as this matte, or null if none does. That takes an alpha matte of one
 * opaque, unrotated rectangle, shown for at least as long as [target].
 */
internal fun MatteContext.asRectClip(target: Layer): MatteRectClip? {
  val layer = matteLayer as? ShapeLayer ?: return null
  if (matteMode != MatteMode.Alpha || layer.masksProperties.isNotEmpty()) return null
  if (layer.blendMode != null && layer.blendMode != BlendMode.Normal) return null
  if (layer.startFrame.constantValue > target.startFrame.constantValue) return null
  if (layer.endFrame.constantValue < target.endFrame.constantValue) return null

  // Either [shape, fill], or one group of [shape, fill, transform].
  val group = layer.shapes.singleOrNull() as? Group
  val elements = group?.shapes ?: layer.shapes
  if ((elements + listOfNotNull(group)).any { it.isMaybeHidden() }) return null
  if (elements.size != if (group == null) 2 else 3) return null
  val (shape, fill) = elements
  val groupTransform = elements.getOrNull(2)
  if (fill !is Fill || (groupTransform != null && groupTransform !is Transform)) return null

  val ownTransforms = listOfNotNull(layer.transform, groupTransform as? Transform)
  val opaque = fill.opacity.isConstant(100f) && ownTransforms.all { it.opacity.isConstant(100f) }
  if (!opaque) return null
  val transforms = matteTransforms + ownTransforms
  if (!transforms.all { it.keepsRectangles() }) return null
  val rect =
    when (shape) {
      is Rectangle -> shape.staticRect()
      is Path -> shape.staticRect()
      else -> null
    } ?: return null
  return MatteRectClip(rect, transforms)
}

private fun GraphicElement.isMaybeHidden(): Boolean =
  hidden?.let { it.constantValueOrNull != false } ?: false

private fun Rectangle.staticRect(): LottieRect? {
  val center = (position as? StaticPositionProperty)?.takeIf { it.slotId == null } ?: return null
  val extent = (size as? StaticVectorProperty)?.takeIf { it.slotId == null } ?: return null
  if (!cornerRadius.isConstant(0f) || extent.value.size < 2) return null
  val x = center.value.x.constantValueOrNull ?: return null
  val y = center.value.y.constantValueOrNull ?: return null
  val halfWidth = (extent.value[0].constantValueOrNull ?: return null) / 2f
  val halfHeight = (extent.value[1].constantValueOrNull ?: return null) / 2f
  return LottieRect(x - halfWidth, y - halfHeight, x + halfWidth, y + halfHeight)
}

/** The path's bounds, if it is four straight sides that are level and upright in turn. */
private fun Path.staticRect(): LottieRect? {
  val bezier = (shape as? StaticBezierProperty)?.takeIf { it.slotId == null }?.value ?: return null
  if (bezier.vertices.size != 4) return null
  val curved =
    (bezier.inTangents + bezier.outTangents).any {
      it.x.constantValueOrNull != 0f || it.y.constantValueOrNull != 0f
    }
  if (curved) return null
  val xs = bezier.vertices.map { it.x.constantValueOrNull ?: return null }
  val ys = bezier.vertices.map { it.y.constantValueOrNull ?: return null }
  val levelFirst = ys[0] == ys[1] && xs[1] == xs[2] && ys[2] == ys[3] && xs[3] == xs[0]
  val uprightFirst = xs[0] == xs[1] && ys[1] == ys[2] && xs[2] == xs[3] && ys[3] == ys[0]
  if (!levelFirst && !uprightFirst) return null
  return LottieRect(xs.min(), ys.min(), xs.max(), ys.max())
}
