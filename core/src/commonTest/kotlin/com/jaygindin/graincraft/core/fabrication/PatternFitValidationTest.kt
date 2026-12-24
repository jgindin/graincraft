package com.jaygindin.graincraft.core.fabrication

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.compile.message
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternKind
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import com.jaygindin.graincraft.core.design.modes
import com.jaygindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PatternFitValidationTest {
  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  private val stripes =
    PatternSpec.Stripes(listOf(Strip("black-walnut", inch(3)), Strip("hard-maple", inch(5))))

  private fun thick(t: Length) = Dimensions(inch(16), inch(8), t)

  @Test
  fun halfInchValidOnlyForFaceGrain() {
    val half = thick(inch(0, 1, 2))
    assertNull(validate(GrainMode.FACE_GRAIN, half, stripes))
    val longGrainRange = CompileError.OutOfRange("thickness", inch(0, 3, 4), inch(3))
    assertEquals(longGrainRange, validate(GrainMode.EDGE_GRAIN, half, stripes))
    assertEquals(longGrainRange, validate(GrainMode.END_GRAIN, half, stripes))
    assertEquals(
      CompileError.OutOfRange("thickness", inch(0, 1, 2), inch(3)),
      validate(GrainMode.FACE_GRAIN, thick(inch(0, 7, 16)), stripes),
    )
    assertEquals(
      CompileError.OutOfRange("thickness", inch(0, 1, 2), inch(3)),
      validate(GrainMode.FACE_GRAIN, thick(inch(3, 1, 16)), stripes),
    )
  }

  @Test
  fun thicknessRangeByMode() {
    assertEquals(inch(0, 1, 2)..inch(3), thicknessRange(GrainMode.FACE_GRAIN))
    assertEquals(inch(0, 3, 4)..inch(3), thicknessRange(GrainMode.EDGE_GRAIN))
    assertEquals(inch(0, 3, 4)..inch(3), thicknessRange(GrainMode.END_GRAIN))
  }

  @Test
  fun patternKindsByMode() {
    assertEquals(GrainMode.entries.toSet(), PatternKind.STRIPES.modes)
    assertEquals(setOf(GrainMode.END_GRAIN), PatternKind.CHECKERBOARD.modes)
    assertEquals(setOf(GrainMode.FACE_GRAIN), PatternKind.BOOKMATCH.modes)
    for (kind in PatternKind.entries - PatternKind.STRIPES - PatternKind.BOOKMATCH) {
      assertEquals(setOf(GrainMode.END_GRAIN), kind.modes, "$kind")
    }
    val checker = PatternSpec.Checkerboard("black-walnut", "hard-maple", inch(1, 1, 2))
    assertEquals(
      CompileError.PatternNotAllowedInGrain(GrainMode.FACE_GRAIN),
      validate(GrainMode.FACE_GRAIN, thick(inch(1, 1, 2)), checker),
    )
    assertEquals(
      CompileError.PatternNotAllowedInGrain(GrainMode.EDGE_GRAIN),
      validate(GrainMode.EDGE_GRAIN, thick(inch(1, 1, 2)), checker),
    )
  }

  @Test
  fun patternNotAllowedNamesTheGrain() {
    val fmt = Examples.fmt
    assertEquals(
      "Edge-grain boards can only be striped; a bookmatch needs face grain, and checkerboard " +
        "and brick patterns need end grain.",
      CompileError.PatternNotAllowedInGrain(GrainMode.EDGE_GRAIN).message(fmt),
    )
    assertEquals(
      "Face-grain boards can only be striped or bookmatched; checkerboard and brick patterns " +
        "need end grain.",
      CompileError.PatternNotAllowedInGrain(GrainMode.FACE_GRAIN).message(fmt),
    )
    // Only a bookmatch is refused in end grain.
    assertEquals(
      "End-grain boards can't be bookmatched; a bookmatch needs face grain.",
      CompileError.PatternNotAllowedInGrain(GrainMode.END_GRAIN).message(fmt),
    )
  }
}
