package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.Examples
import kotlin.test.Test
import kotlin.test.assertEquals

class Phase1RecipesTest {
  @Test
  fun phase1RecipesRunClean() {
    for (design in listOf(Examples.a, Examples.b, Examples.c)) {
      val result = build(design.grainMode, design.finished, design.pattern)
      val run = run(result)
      val rect = finishedRect(result)
      val area = run.boardParts().sumOf { it.shape.area() }
      assertEquals((rect.x1 - rect.x0) * (rect.y1 - rect.y0), area, 1e6, design.name)
    }
  }
}
