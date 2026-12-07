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

import androidx.compose.remote.creation.compose.state.rf
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

class RemoteAnimatedCounterTest {
  private fun assertClose(expected: Float, actual: Float?, tolerance: Float = 1e-4f) {
    assertTrue(
      actual != null && abs(actual - expected) <= tolerance,
      "Expected $expected (+/- $tolerance), but was $actual",
    )
  }

  @Test
  fun columnProgressBoundsAllStyles() {
    for (style in CounterAnimationStyle.entries) {
      for (col in 0 until 4) {
        assertClose(0f, computeColumnProgress(0f.rf, col, 4, style).constantValueOrNull)
        assertClose(1f, computeColumnProgress(1f.rf, col, 4, style).constantValueOrNull)
      }
    }
  }

  @Test
  fun staggeredCascadeLeadsFromMostSignificantDigit() {
    val leading =
      computeColumnProgress(0.4f.rf, 0, 4, CounterAnimationStyle.STAGGERED_CASCADE)
        .constantValueOrNull!!
    val trailing =
      computeColumnProgress(0.4f.rf, 3, 4, CounterAnimationStyle.STAGGERED_CASCADE)
        .constantValueOrNull!!
    assertTrue(leading > trailing, "Expected leading column ($leading) > trailing ($trailing)")
  }

  @Test
  fun digitReelPositionEndpointsMatchDigits() {
    val divisors = listOf(1000, 100, 10, 1)
    val expectedStart = listOf(3f, 2f, 3f, 8f)
    val expectedEndMod10 = listOf(6f, 4f, 5f, 0f)
    for (style in CounterAnimationStyle.entries) {
      divisors.forEachIndexed { index, divisor ->
        val start =
          computeDigitReelPosition(3238f.rf, 6450f.rf, 0f.rf, divisor, index, 4, style)
            .constantValueOrNull
        assertClose(expectedStart[index], start)

        val end =
          computeDigitReelPosition(3238f.rf, 6450f.rf, 1f.rf, divisor, index, 4, style)
            .constantValueOrNull!!
        val endMod10 = ((end % 10f) + 10f) % 10f
        assertClose(expectedEndMod10[index], endMod10)
      }
    }
  }

  @Test
  fun shortestPathTakesMinimalModularDelta() {
    // 2 -> 8 on hundreds place: shortest path is -4 (landing at -2f = 8 mod 10)
    val end =
      computeDigitReelPosition(
          3238f.rf,
          4819f.rf,
          1f.rf,
          divisor = 100,
          columnIndex = 1,
          totalColumns = 4,
          style = CounterAnimationStyle.SHORTEST_PATH,
        )
        .constantValueOrNull
    assertClose(-2f, end)
  }

  @Test
  fun timelineTransitionCyclesThroughStages() {
    val (from0, to0, prog0) = computeTimelineTransition(0.0f.rf, stageDurationSec = 1.6f)
    assertClose(3238f, from0.constantValueOrNull)
    assertClose(4238f, to0.constantValueOrNull)
    assertClose(0f, prog0.constantValueOrNull)

    val (from1, to1, _) = computeTimelineTransition(1.7f.rf, stageDurationSec = 1.6f)
    assertClose(4238f, from1.constantValueOrNull)
    assertClose(6450f, to1.constantValueOrNull)
  }
}
