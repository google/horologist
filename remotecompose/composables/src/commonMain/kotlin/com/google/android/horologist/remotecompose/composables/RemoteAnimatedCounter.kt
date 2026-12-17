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

import androidx.compose.remote.core.RemoteContext.FLOAT_CONTINUOUS_SEC
import androidx.compose.remote.core.operations.utilities.AnimatedFloatExpression
import androidx.compose.remote.creation.compose.action.combinedAction
import androidx.compose.remote.creation.compose.action.valueChangeAction
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteArrangement
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteCanvas
import androidx.compose.remote.creation.compose.layout.RemoteColumn
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.layout.RemoteCornerRadius
import androidx.compose.remote.creation.compose.layout.RemoteOffset
import androidx.compose.remote.creation.compose.layout.RemoteRow
import androidx.compose.remote.creation.compose.layout.RemoteSize
import androidx.compose.remote.creation.compose.layout.RemoteText
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.background
import androidx.compose.remote.creation.compose.modifier.border
import androidx.compose.remote.creation.compose.modifier.clickable
import androidx.compose.remote.creation.compose.modifier.clip
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.modifier.fillMaxWidth
import androidx.compose.remote.creation.compose.modifier.graphicsLayer
import androidx.compose.remote.creation.compose.modifier.height
import androidx.compose.remote.creation.compose.modifier.padding
import androidx.compose.remote.creation.compose.modifier.rippleEffect
import androidx.compose.remote.creation.compose.modifier.size
import androidx.compose.remote.creation.compose.modifier.width
import androidx.compose.remote.creation.compose.shapes.RemoteRoundedCornerShape
import androidx.compose.remote.creation.compose.state.CUBIC_OVERSHOOT
import androidx.compose.remote.creation.compose.state.CUBIC_STANDARD
import androidx.compose.remote.creation.compose.state.MutableRemoteFloat
import androidx.compose.remote.creation.compose.state.RemoteColor
import androidx.compose.remote.creation.compose.state.RemoteDp
import androidx.compose.remote.creation.compose.state.RemoteFloat
import androidx.compose.remote.creation.compose.state.RemotePaint
import androidx.compose.remote.creation.compose.state.RemotePaintingStyle
import androidx.compose.remote.creation.compose.state.RemoteStrokeCap
import androidx.compose.remote.creation.compose.state.RemoteTextUnit
import androidx.compose.remote.creation.compose.state.abs
import androidx.compose.remote.creation.compose.state.animateRemoteFloat
import androidx.compose.remote.creation.compose.state.clamp
import androidx.compose.remote.creation.compose.state.floor
import androidx.compose.remote.creation.compose.state.min
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rdp
import androidx.compose.remote.creation.compose.state.rememberNamedRemoteFloat
import androidx.compose.remote.creation.compose.state.rf
import androidx.compose.remote.creation.compose.state.rs
import androidx.compose.remote.creation.compose.state.rsp
import androidx.compose.remote.creation.compose.state.selectIfGe
import androidx.compose.remote.creation.compose.state.sin
import androidx.compose.remote.creation.compose.text.RemoteFontWeight
import androidx.compose.remote.document.TextFromFloatFlags
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlin.math.PI

/**
 * Evaluates RemoteCompose's `RAND` operator (`AnimatedFloatExpression.RAND`), producing a random
 * [RemoteFloat] in `[0f, 1f)` inside the RemoteCompose runtime.
 */
public fun rand(): RemoteFloat = RemoteFloat(AnimatedFloatExpression.RAND)

/** Generates a random [RemoteFloat] in `[from, to)` using RemoteCompose's [rand] operator. */
public fun randRange(from: RemoteFloat, to: RemoteFloat): RemoteFloat = from + rand() * (to - from)

/** Selects [ifTrue] when [condition] `>= 0f`, otherwise [ifFalse] (wrapping [selectIfGe]). */
public fun ifElse(condition: RemoteFloat, ifTrue: RemoteFloat, ifFalse: RemoteFloat): RemoteFloat =
  selectIfGe(condition, 0f.rf, ifTrue, ifFalse)

/**
 * Animation strategies for [RemoteAnimatedCounter] when transitioning from an old number to a new
 * number (e.g. `3,238` -> `4,238` -> `6,450`).
 */
public enum class CounterAnimationStyle(public val title: String, public val subtitle: String) {
  /**
   * Style 1: All changing digits roll in the direction of the overall value change (`+` upward when
   * increasing, `-` downward when decreasing), each rolling at a proportional speed so all digits
   * arrive at the exact same time.
   */
  DIRECTIONAL_SYNCHRONIZED(
    title = "1. Directional Sync",
    subtitle = "All roll in change dir, arrive together",
  ),

  /**
   * Style 2: Each digit place independently takes the shortest modular path around `0..9` (`[-5,
   * +4]`), rolling upward or downward whichever requires fewer steps, and arriving together.
   */
  SHORTEST_PATH(title = "2. Quickest Per-Digit", subtitle = "Shortest path [-5..+4] per digit"),

  /**
   * Style 3: Digits roll in the direction of change with a left-to-right staggered cascade wave
   * (thousands leads -> hundreds -> tens -> ones).
   */
  STAGGERED_CASCADE(title = "3. Staggered Cascade", subtitle = "Left-to-right wave across places"),

  /**
   * Style 4: Mechanical gear-coupled odometer where lower place-value wheels spin faster through
   * extra carry revolutions when higher places increment, locking into place together at the end.
   */
  CARRY_ODOMETER(title = "4. Carry Odometer", subtitle = "Lower places spin extra carry turns"),

  /**
   * Style 5: 3D cylindrical barrel roll with spring overshoot so digits slightly overshoot their
   * resting baseline and snap back into place.
   */
  SPRING_OVERSHOOT(title = "5. Spring Overshoot", subtitle = "Barrel roll with elastic snap"),
}

/**
 * Computes the eased local progress in `[0f, 1f]` for a specific digit column [columnIndex] (`0` =
 * most significant / thousands, `3` = least significant / ones) given an overall transition
 * progress [progress] in `[0f, 1f]` and [style].
 */
public fun computeColumnProgress(
  progress: RemoteFloat,
  columnIndex: Int,
  totalColumns: Int,
  style: CounterAnimationStyle,
): RemoteFloat {
  val clamped = clamp(progress, 0f.rf, 1f.rf)
  return when (style) {
    CounterAnimationStyle.STAGGERED_CASCADE -> {
      val staggerStep = 0.15f
      val activeWindow =
        (1f - staggerStep * (totalColumns - 1).coerceAtLeast(1)).coerceAtLeast(0.25f)
      val delay = (columnIndex * staggerStep).rf
      val localLinear = clamp((clamped - delay) / activeWindow.rf, 0f.rf, 1f.rf)
      // Smoothstep easing: 3t^2 - 2t^3
      localLinear * localLinear * (3f.rf - 2f.rf * localLinear)
    }
    CounterAnimationStyle.SPRING_OVERSHOOT -> {
      val smooth = clamped * clamped * (3f.rf - 2f.rf * clamped)
      val damping = 1f.rf - clamped
      smooth + sin(clamped * PI.toFloat().rf) * damping * 0.22f.rf
    }
    else -> {
      // Smooth cubic ease-in-out for synchronized arrival
      clamped * clamped * (3f.rf - 2f.rf * clamped)
    }
  }
}

/**
 * Computes the continuous reel position (`reelPos`) for a single digit place with [divisor]
 * (`1000`, `100`, `10`, `1`) transitioning from [fromSteps] to [toSteps] at normalized [progress]
 * in `[0, 1]`.
 */
public fun computeDigitReelPosition(
  fromSteps: RemoteFloat,
  toSteps: RemoteFloat,
  progress: RemoteFloat,
  divisor: Int,
  columnIndex: Int,
  totalColumns: Int,
  style: CounterAnimationStyle,
): RemoteFloat {
  val divRf = divisor.toFloat().rf
  val dFrom = floor(fromSteps / divRf) % 10f.rf
  val dTo = floor(toSteps / divRf) % 10f.rf

  val rawDiff = dTo - dFrom
  val forwardDelta = ((rawDiff % 10f.rf) + 10f.rf) % 10f.rf
  val backwardDelta = forwardDelta - 10f.rf

  // If dTo == dFrom, forwardDelta is 0, so backwardDelta should also be 0 when unchanged.
  val signedBackwardDelta = ifElse(forwardDelta - 0.001f.rf, backwardDelta, 0f.rf)

  // Overall direction: >= 0 rolls upward (+forwardDelta), < 0 rolls downward (signedBackwardDelta)
  val overallDelta = toSteps - fromSteps
  val directionalDelta = ifElse(overallDelta, forwardDelta, signedBackwardDelta)

  // Shortest path on the mod-10 ring in [-5, +4]: ((dTo - dFrom + 15) % 10) - 5
  val shortestDelta = (((rawDiff + 15f.rf) % 10f.rf + 10f.rf) % 10f.rf) - 5f.rf

  val deltaForStyle =
    when (style) {
      CounterAnimationStyle.DIRECTIONAL_SYNCHRONIZED,
      CounterAnimationStyle.STAGGERED_CASCADE,
      CounterAnimationStyle.SPRING_OVERSHOOT -> directionalDelta
      CounterAnimationStyle.SHORTEST_PATH -> shortestDelta
      CounterAnimationStyle.CARRY_ODOMETER -> {
        // Higher-place changes add a mechanical carry revolution (+10 or -10) to lower places
        val higherDivRf = (divisor * 10).toFloat().rf
        val higherChanged = abs(floor(toSteps / higherDivRf) - floor(fromSteps / higherDivRf))
        val carryTurns = min(higherChanged, columnIndex.coerceAtLeast(0).toFloat().rf)
        val carrySign = ifElse(overallDelta, 1f.rf, -1f.rf)
        directionalDelta + carryTurns * 10f.rf * carrySign
      }
    }

  val colProgress = computeColumnProgress(progress, columnIndex, totalColumns, style)
  return dFrom + colProgress * deltaForStyle
}

private const val SINGLE_DIGIT_FLAGS: Int =
  TextFromFloatFlags.PAD_PRE_NONE or TextFromFloatFlags.PAD_AFTER_NONE

private const val GROUPED_INTEGER_FLAGS: Int =
  TextFromFloatFlags.PAD_PRE_NONE or
    TextFromFloatFlags.PAD_AFTER_NONE or
    TextFromFloatFlags.GROUPING_BY3 or
    TextFromFloatFlags.SEPARATOR_COMMA_PERIOD

/**
 * Renders a single vertical rolling digit slot (`0..9`) for any continuous [reelPos] in `(-inf,
 * +inf)`.
 *
 * Uses a cylindrical drum projection so that as the outgoing digit scrolls toward the top (or
 * bottom) edge and the incoming digit enters from the opposite edge, both digits remain legible
 * inside the slot with smooth scale reduction and edge alpha fade.
 */
@RemoteComposable
@Composable
public fun RollingDigitSlot(
  reelPos: RemoteFloat,
  digitWidth: RemoteDp = 16.rdp,
  slotHeight: RemoteDp = 34.rdp,
  stepPitchDp: Float = 18f,
  fontSize: RemoteTextUnit = 26.rsp,
  textColor: RemoteColor = RemoteColor.White,
) {
  val floored = floor(reelPos)
  val frac = reelPos - floored

  val d0Val = floor(((floored % 10f.rf) + 10f.rf) % 10f.rf)
  val d1Val = floor((((floored + 1f.rf) % 10f.rf) + 10f.rf) % 10f.rf)

  // Cylindrical vertical offset in pixels (scaled cleanly via graphicsLayer translationY)
  val pitchPx = stepPitchDp.rf * 2.2f.rf
  val transY0 = -frac * pitchPx
  val transY1 = (1f.rf - frac) * pitchPx

  // Barrel scale: 1.0 at center (dist=0), ~0.76 at mid-roll (dist=0.5), ~0.55 at horizon (dist=1.0)
  val scale0 = 1f.rf - frac * 0.38f.rf
  val scale1 = 1f.rf - (1f.rf - frac) * 0.38f.rf

  // Smooth opacity curve: 1.0 at center, ~0.75 at mid-roll (both digits visible), 0.0 at horizon
  val alpha0 = clamp(1f.rf - frac * frac * 1.02f.rf, 0f.rf, 1f.rf)
  val alpha1 = clamp(1f.rf - (1f.rf - frac) * (1f.rf - frac) * 1.02f.rf, 0f.rf, 1f.rf)
  val color0 = textColor.copy(alpha = alpha0)
  val color1 = textColor.copy(alpha = alpha1)

  RemoteBox(
    modifier =
      RemoteModifier.width(digitWidth).height(slotHeight).clip(RemoteRoundedCornerShape(2.rdp)),
    contentAlignment = RemoteAlignment.Center,
  ) {
    RemoteBox(
      modifier =
        RemoteModifier.fillMaxSize()
          .graphicsLayer(translationY = transY0, scaleX = scale0, scaleY = scale0, alpha = alpha0),
      contentAlignment = RemoteAlignment.Center,
    ) {
      RemoteText(
        text = d0Val.toRemoteStringOptions(before = 1, after = 0, flags = SINGLE_DIGIT_FLAGS),
        color = color0,
        fontSize = fontSize,
        fontWeight = RemoteFontWeight.Bold,
      )
    }

    RemoteBox(
      modifier =
        RemoteModifier.fillMaxSize()
          .graphicsLayer(translationY = transY1, scaleX = scale1, scaleY = scale1, alpha = alpha1),
      contentAlignment = RemoteAlignment.Center,
    ) {
      RemoteText(
        text = d1Val.toRemoteStringOptions(before = 1, after = 0, flags = SINGLE_DIGIT_FLAGS),
        color = color1,
        fontSize = fontSize,
        fontWeight = RemoteFontWeight.Bold,
      )
    }
  }
}

/**
 * RemoteCompose animated number counter component (`3,238`) with a fixed number of digit places
 * (default 4 places with thousands comma separator) that animates smoothly from [fromSteps] to
 * [toSteps] according to [progress] and [style].
 */
@RemoteComposable
@Composable
public fun RemoteAnimatedCounter(
  fromSteps: RemoteFloat,
  toSteps: RemoteFloat,
  progress: RemoteFloat,
  style: CounterAnimationStyle = CounterAnimationStyle.DIRECTIONAL_SYNCHRONIZED,
  modifier: RemoteModifier = RemoteModifier,
  digitWidth: RemoteDp = 16.rdp,
  slotHeight: RemoteDp = 34.rdp,
  stepPitchDp: Float = 18f,
  fontSize: RemoteTextUnit = 26.rsp,
  textColor: RemoteColor = RemoteColor.White,
) {
  val divisors = listOf(1000, 100, 10, 1)
  RemoteRow(modifier = modifier, verticalAlignment = RemoteAlignment.CenterVertically) {
    divisors.forEachIndexed { index, divisor ->
      val reelPos =
        computeDigitReelPosition(
          fromSteps = fromSteps,
          toSteps = toSteps,
          progress = progress,
          divisor = divisor,
          columnIndex = index,
          totalColumns = divisors.size,
          style = style,
        )
      RollingDigitSlot(
        reelPos = reelPos,
        digitWidth = digitWidth,
        slotHeight = slotHeight,
        stepPitchDp = stepPitchDp,
        fontSize = fontSize,
        textColor = textColor,
      )
      // Insert stationary thousands comma after the 1000s place
      if (divisor == 1000) {
        RemoteBox(
          modifier = RemoteModifier.width(7.rdp).height(slotHeight),
          contentAlignment = RemoteAlignment.Center,
        ) {
          RemoteText(
            text = ",".rs,
            color = textColor,
            fontSize = fontSize,
            fontWeight = RemoteFontWeight.Bold,
          )
        }
      }
    }
  }
}

/**
 * Interactive RemoteCompose component placing the animated numeric text counter (`3,238`) next to a
 * **Randomize (`rand()`)** button.
 */
@RemoteComposable
@Composable
public fun RemoteRandomizeCounterCard(
  style: CounterAnimationStyle = CounterAnimationStyle.DIRECTIONAL_SYNCHRONIZED,
  initialSteps: Float = 3238f,
  fallbackFromSteps: RemoteFloat? = null,
  fallbackToSteps: RemoteFloat? = null,
  fallbackProgress: RemoteFloat? = null,
) {
  val prevSteps = remember { MutableRemoteFloat(initialSteps) }
  val currentSteps = remember { MutableRemoteFloat(initialSteps) }
  val clickTick = remember { MutableRemoteFloat(0f) }

  val randomNextValue = floor(randRange(1000f.rf, 9999f.rf))
  val onRandomizeClick =
    combinedAction(
      valueChangeAction(prevSteps, currentSteps),
      valueChangeAction(currentSteps, randomNextValue),
      valueChangeAction(clickTick, clickTick + 1f.rf),
    )

  val easingType =
    if (style == CounterAnimationStyle.SPRING_OVERSHOOT) CUBIC_OVERSHOOT else CUBIC_STANDARD
  val animatedTick = animateRemoteFloat(clickTick, duration = 0.85f, type = easingType)
  val clickProgress = clamp(1f.rf - (clickTick - animatedTick), 0f.rf, 1f.rf)

  val hasClicked = clickTick - 0.5f.rf
  val activeFrom =
    if (fallbackFromSteps != null) ifElse(hasClicked, prevSteps, fallbackFromSteps) else prevSteps
  val activeTo =
    if (fallbackToSteps != null) ifElse(hasClicked, currentSteps, fallbackToSteps) else currentSteps
  val activeProgress =
    if (fallbackProgress != null) ifElse(hasClicked, clickProgress, fallbackProgress)
    else clickProgress

  // Subtle button pulse when a new number just triggered (progress near 0.0..0.25)
  val pulseFactor = clamp(1f.rf - abs(activeProgress - 0.12f.rf) * 8f.rf, 0f.rf, 1f.rf)
  val buttonScale = 1f.rf - pulseFactor * 0.08f.rf

  val pillGreen = 0xFF386A20.toInt().rc
  val buttonBg = 0xFF8EF65C.toInt().rc
  val buttonTextDark = 0xFF132A08.toInt().rc
  val subLabelGreen = 0xFFB7DCA5.toInt().rc

  RemoteBox(
    modifier =
      RemoteModifier.width(236.rdp)
        .height(84.rdp)
        .clip(RemoteRoundedCornerShape(42.rdp))
        .background(pillGreen)
        .padding(horizontal = 14.rdp, vertical = 8.rdp),
    contentAlignment = RemoteAlignment.Center,
  ) {
    RemoteRow(
      modifier = RemoteModifier.fillMaxSize(),
      verticalAlignment = RemoteAlignment.CenterVertically,
      horizontalArrangement = RemoteArrangement.SpaceBetween,
    ) {
      RemoteColumn(
        verticalArrangement = RemoteArrangement.Center,
        horizontalAlignment = RemoteAlignment.Start,
      ) {
        RemoteText(
          text = style.title.rs,
          color = subLabelGreen,
          fontSize = 11.rsp,
          fontWeight = RemoteFontWeight.SemiBold,
        )
        RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically) {
          RemoteAnimatedCounter(
            fromSteps = activeFrom,
            toSteps = activeTo,
            progress = activeProgress,
            style = style,
            digitWidth = 15.rdp,
            slotHeight = 32.rdp,
            stepPitchDp = 17f,
            fontSize = 26.rsp,
            textColor = RemoteColor.White,
          )
        }
        RemoteText(
          text =
            "Target: ".rs +
              activeTo.toRemoteStringOptions(before = 4, after = 0, flags = GROUPED_INTEGER_FLAGS),
          color = subLabelGreen,
          fontSize = 10.rsp,
        )
      }

      RemoteBox(
        modifier =
          RemoteModifier.width(68.rdp)
            .height(46.rdp)
            .graphicsLayer(scaleX = buttonScale, scaleY = buttonScale)
            .clip(RemoteRoundedCornerShape(23.rdp))
            .background(buttonBg)
            .border(1.rdp, 0xFFD2FFBA.toInt().rc, RemoteRoundedCornerShape(23.rdp))
            .rippleEffect()
            .clickable(onRandomizeClick),
        contentAlignment = RemoteAlignment.Center,
      ) {
        RemoteColumn(
          verticalArrangement = RemoteArrangement.Center,
          horizontalAlignment = RemoteAlignment.CenterHorizontally,
        ) {
          RemoteText(
            text = "RAND()".rs,
            color = buttonTextDark,
            fontSize = 12.rsp,
            fontWeight = RemoteFontWeight.Bold,
          )
          RemoteText(
            text = "Tap 🎲".rs,
            color = buttonTextDark,
            fontSize = 10.rsp,
            fontWeight = RemoteFontWeight.Medium,
          )
        }
      }
    }
  }
}

/**
 * Computes `(fromSteps, toSteps, localProgress)` along a 4-stage cyclic timeline:
 * - Stage 0: `3,238 -> 4,238`
 * - Stage 1: `4,238 -> 6,450`
 * - Stage 2: `6,450 -> 4,819`
 * - Stage 3: `4,819 -> 3,238`
 */
public fun computeTimelineTransition(
  timeSeconds: RemoteFloat,
  stageDurationSec: Float = 1.6f,
  holdFraction: Float = 0.25f,
): Triple<RemoteFloat, RemoteFloat, RemoteFloat> {
  val cycleSec = (stageDurationSec * 4f).rf
  val tMod = ((timeSeconds % cycleSec) + cycleSec) % cycleSec
  val stageFloat = tMod / stageDurationSec.rf
  val stageIndex = floor(stageFloat)
  val rawInStage = stageFloat - stageIndex
  val moveWindow = (1f - holdFraction).coerceAtLeast(0.2f).rf
  val localProgress = clamp((rawInStage - holdFraction.rf) / moveWindow, 0f.rf, 1f.rf)

  val v0 = 3238f.rf
  val v1 = 4238f.rf
  val v2 = 6450f.rf
  val v3 = 4819f.rf

  val fromSteps =
    ifElse(
      stageIndex - 2.5f.rf,
      v3,
      ifElse(stageIndex - 1.5f.rf, v2, ifElse(stageIndex - 0.5f.rf, v1, v0)),
    )
  val toSteps =
    ifElse(
      stageIndex - 2.5f.rf,
      v0,
      ifElse(stageIndex - 1.5f.rf, v3, ifElse(stageIndex - 0.5f.rf, v2, v1)),
    )
  return Triple(fromSteps, toSteps, localProgress)
}

/**
 * Wear OS Health "Steps" Pill Card featuring a circular progress ring + sneaker icon on the left,
 * `"Steps"` + [RemoteAnimatedCounter] (`3,238 /8,000`) in the center, and an optional `rand()`
 * trigger action on tap.
 */
@RemoteComposable
@Composable
public fun RemoteStepsPillCard(
  fromSteps: RemoteFloat,
  toSteps: RemoteFloat,
  progress: RemoteFloat,
  style: CounterAnimationStyle = CounterAnimationStyle.STAGGERED_CASCADE,
  goalSteps: Int = 8000,
  subtitleOverride: String? = null,
) {
  val prevSteps = remember { MutableRemoteFloat(3238f) }
  val currentSteps = remember { MutableRemoteFloat(3238f) }
  val clickTick = remember { MutableRemoteFloat(0f) }

  val nextRandomSteps = floor(rand() * 7500f.rf + 1000f.rf)
  val onTapPill =
    combinedAction(
      valueChangeAction(prevSteps, currentSteps),
      valueChangeAction(currentSteps, nextRandomSteps),
      valueChangeAction(clickTick, clickTick + 1f.rf),
    )

  val animatedTick = animateRemoteFloat(clickTick, duration = 0.85f, type = CUBIC_STANDARD)
  val clickProgress = clamp(1f.rf - (clickTick - animatedTick), 0f.rf, 1f.rf)
  val hasClicked = clickTick - 0.5f.rf

  val activeFrom = ifElse(hasClicked, prevSteps, fromSteps)
  val activeTo = ifElse(hasClicked, currentSteps, toSteps)
  val activeProgress = ifElse(hasClicked, clickProgress, progress)

  val pillGreen = 0xFF3B6E23.toInt().rc
  val ringTrackGreen = 0xFF234514.toInt().rc
  val ringActiveGreen = 0xFF8EF65C.toInt().rc
  val goalTextGreen = 0xFFB7DCA5.toInt().rc

  val easedProgress = activeProgress * activeProgress * (3f.rf - 2f.rf * activeProgress)
  val interpolatedSteps = activeFrom + (activeTo - activeFrom) * easedProgress
  val sweepAngle = clamp(interpolatedSteps / goalSteps.toFloat().rf, 0f.rf, 1f.rf) * 300f.rf

  RemoteBox(
    modifier =
      RemoteModifier.width(216.rdp)
        .height(82.rdp)
        .clip(RemoteRoundedCornerShape(41.rdp))
        .background(pillGreen)
        .rippleEffect()
        .clickable(onTapPill)
        .padding(horizontal = 12.rdp, vertical = 8.rdp),
    contentAlignment = RemoteAlignment.Center,
  ) {
    RemoteRow(
      modifier = RemoteModifier.fillMaxSize(),
      verticalAlignment = RemoteAlignment.CenterVertically,
      horizontalArrangement = RemoteArrangement.Start,
    ) {
      RemoteBox(modifier = RemoteModifier.size(52.rdp), contentAlignment = RemoteAlignment.Center) {
        RemoteCanvas(modifier = RemoteModifier.fillMaxSize()) {
          val w = remote.component.width
          val h = remote.component.height
          val stroke = 6f.rf
          val pad = 4f.rf
          val arcTopLeft = RemoteOffset(pad, pad)
          val arcSize = RemoteSize(w - pad * 2f.rf, h - pad * 2f.rf)

          drawCircle(paint = RemotePaint { color = ringTrackGreen }, radius = w * 0.46f.rf)

          drawArc(
            paint =
              RemotePaint {
                color = 0xFF2E581B.toInt().rc
                this.style = RemotePaintingStyle.Stroke
                strokeWidth = stroke
                strokeCap = RemoteStrokeCap.Round
              },
            startAngle = 120f.rf,
            sweepAngle = 300f.rf,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
          )

          drawArc(
            paint =
              RemotePaint {
                color = ringActiveGreen
                this.style = RemotePaintingStyle.Stroke
                strokeWidth = stroke
                strokeCap = RemoteStrokeCap.Round
              },
            startAngle = 120f.rf,
            sweepAngle = sweepAngle,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
          )

          drawRoundRect(
            paint = RemotePaint { color = ringActiveGreen },
            topLeft = RemoteOffset(w * 0.30f.rf, h * 0.46f.rf),
            size = RemoteSize(w * 0.40f.rf, h * 0.18f.rf),
            cornerRadius = RemoteCornerRadius(6f.rf, 6f.rf),
          )
          drawCircle(
            paint = RemotePaint { color = ringActiveGreen },
            radius = w * 0.12f.rf,
            center = RemoteOffset(w * 0.56f.rf, h * 0.42f.rf),
          )
        }
      }

      RemoteBox(modifier = RemoteModifier.width(10.rdp))

      RemoteColumn(
        verticalArrangement = RemoteArrangement.Center,
        horizontalAlignment = RemoteAlignment.Start,
      ) {
        RemoteText(
          text = (subtitleOverride ?: "Steps").rs,
          color = RemoteColor.White,
          fontSize = 15.rsp,
          fontWeight = RemoteFontWeight.Medium,
        )
        RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically) {
          RemoteAnimatedCounter(
            fromSteps = activeFrom,
            toSteps = activeTo,
            progress = activeProgress,
            style = style,
            digitWidth = 15.rdp,
            slotHeight = 32.rdp,
            stepPitchDp = 17f,
            fontSize = 25.rsp,
            textColor = RemoteColor.White,
          )
          RemoteBox(modifier = RemoteModifier.width(4.rdp))
          RemoteText(
            text = "/8,000".rs,
            color = goalTextGreen,
            fontSize = 14.rsp,
            fontWeight = RemoteFontWeight.Medium,
          )
        }
      }
    }
  }
}

/** Interactive multi-style comparison board with a shared **`RAND()`** button at the top. */
@RemoteComposable
@Composable
public fun RemoteAnimatedCounterComparisonDemo(
  fromSteps: RemoteFloat? = null,
  toSteps: RemoteFloat? = null,
  progressOverride: RemoteFloat? = null,
) {
  val prevSteps = remember { MutableRemoteFloat(3238f) }
  val currentSteps = remember { MutableRemoteFloat(3238f) }
  val clickTick = remember { MutableRemoteFloat(0f) }

  val nextRandomSteps = floor(randRange(1000f.rf, 9999f.rf))
  val onRandomizeAllClick =
    combinedAction(
      valueChangeAction(prevSteps, currentSteps),
      valueChangeAction(currentSteps, nextRandomSteps),
      valueChangeAction(clickTick, clickTick + 1f.rf),
    )

  val animatedTick = animateRemoteFloat(clickTick, duration = 0.9f, type = CUBIC_STANDARD)
  val clickProgress = clamp(1f.rf - (clickTick - animatedTick), 0f.rf, 1f.rf)
  val hasClicked = clickTick - 0.5f.rf

  val previewTimeOffset = rememberNamedRemoteFloat("preview_time_sec", 0f.rf)
  val timeSeconds = RemoteFloat(FLOAT_CONTINUOUS_SEC) + previewTimeOffset
  val (timelineFrom, timelineTo, timelineProgress) = computeTimelineTransition(timeSeconds)

  val defaultFrom = fromSteps ?: timelineFrom
  val defaultTo = toSteps ?: timelineTo
  val defaultProgress = progressOverride ?: timelineProgress

  val activeFrom = ifElse(hasClicked, prevSteps, defaultFrom)
  val activeTo = ifElse(hasClicked, currentSteps, defaultTo)
  val activeProgress = ifElse(hasClicked, clickProgress, defaultProgress)

  val styles =
    listOf(
      CounterAnimationStyle.DIRECTIONAL_SYNCHRONIZED,
      CounterAnimationStyle.SHORTEST_PATH,
      CounterAnimationStyle.STAGGERED_CASCADE,
      CounterAnimationStyle.CARRY_ODOMETER,
    )

  RemoteColumn(
    modifier = RemoteModifier.fillMaxSize().background(0xFF0D140A.toInt().rc).padding(8.rdp),
    verticalArrangement = RemoteArrangement.Center,
    horizontalAlignment = RemoteAlignment.CenterHorizontally,
  ) {
    RemoteBox(
      modifier =
        RemoteModifier.fillMaxWidth()
          .height(42.rdp)
          .padding(bottom = 4.rdp)
          .clip(RemoteRoundedCornerShape(20.rdp))
          .background(0xFF1E3A12.toInt().rc)
          .padding(horizontal = 12.rdp),
      contentAlignment = RemoteAlignment.Center,
    ) {
      RemoteRow(
        modifier = RemoteModifier.fillMaxSize(),
        verticalAlignment = RemoteAlignment.CenterVertically,
        horizontalArrangement = RemoteArrangement.SpaceBetween,
      ) {
        RemoteText(
          text =
            "From ".rs +
              activeFrom.toRemoteStringOptions(
                before = 4,
                after = 0,
                flags = GROUPED_INTEGER_FLAGS,
              ) +
              " → ".rs +
              activeTo.toRemoteStringOptions(before = 4, after = 0, flags = GROUPED_INTEGER_FLAGS),
          color = RemoteColor.White,
          fontSize = 12.rsp,
          fontWeight = RemoteFontWeight.Bold,
        )
        RemoteBox(
          modifier =
            RemoteModifier.width(86.rdp)
              .height(28.rdp)
              .clip(RemoteRoundedCornerShape(14.rdp))
              .background(0xFF8EF65C.toInt().rc)
              .rippleEffect()
              .clickable(onRandomizeAllClick),
          contentAlignment = RemoteAlignment.Center,
        ) {
          RemoteText(
            text = "🎲 RAND()".rs,
            color = 0xFF122808.toInt().rc,
            fontSize = 11.rsp,
            fontWeight = RemoteFontWeight.Bold,
          )
        }
      }
    }

    styles.forEach { style ->
      RemoteBox(
        modifier =
          RemoteModifier.fillMaxWidth()
            .height(48.rdp)
            .padding(vertical = 2.rdp)
            .clip(RemoteRoundedCornerShape(22.rdp))
            .background(0xFF2D551B.toInt().rc)
            .padding(horizontal = 12.rdp),
        contentAlignment = RemoteAlignment.Center,
      ) {
        RemoteRow(
          modifier = RemoteModifier.fillMaxSize(),
          verticalAlignment = RemoteAlignment.CenterVertically,
          horizontalArrangement = RemoteArrangement.SpaceBetween,
        ) {
          RemoteColumn(
            verticalArrangement = RemoteArrangement.Center,
            horizontalAlignment = RemoteAlignment.Start,
          ) {
            RemoteText(
              text = style.title.rs,
              color = 0xFF9EF86E.toInt().rc,
              fontSize = 11.rsp,
              fontWeight = RemoteFontWeight.Bold,
            )
            RemoteText(text = style.subtitle.rs, color = 0xFFD0E8C5.toInt().rc, fontSize = 9.rsp)
          }
          RemoteAnimatedCounter(
            fromSteps = activeFrom,
            toSteps = activeTo,
            progress = activeProgress,
            style = style,
            digitWidth = 13.rdp,
            slotHeight = 28.rdp,
            stepPitchDp = 15f,
            fontSize = 21.rsp,
            textColor = RemoteColor.White,
          )
        }
      }
    }
  }
}
