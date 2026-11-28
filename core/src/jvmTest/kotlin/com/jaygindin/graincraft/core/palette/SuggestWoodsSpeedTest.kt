package com.jaygindin.graincraft.core.palette

import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.patterns.RoleKind
import com.jaygindin.graincraft.core.patterns.WoodRole
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.measureTime

class SuggestWoodsSpeedTest {
  @Test
  fun threeRolesUnder200ms() {
    val request =
      SuggestRequest(
        roles = listOf("A", "B", "C").map { WoodRole(it, RoleKind.MAIN) },
        weights = mapOf((0 to 1) to 0.4, (1 to 2) to 0.4, (0 to 2) to 0.2),
        mode = GrainMode.EDGE_GRAIN,
        woods = Woods(emptyList()),
        pins = emptyMap(),
        includeCaution = true,
        page = 0,
      )
    assertEquals(
      SUGGESTIONS_PER_PAGE,
      suggestWoods(request).size,
    ) // warm-up, so the JIT is not what is timed
    val took = measureTime { suggestWoods(request) }
    assertTrue(took.inWholeMilliseconds < LIMIT_MILLIS, "took $took")
  }

  private companion object {
    const val LIMIT_MILLIS = 200
  }
}
