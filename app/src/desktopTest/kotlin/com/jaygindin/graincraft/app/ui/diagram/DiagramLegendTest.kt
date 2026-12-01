package com.jaygindin.graincraft.app.ui.diagram

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.ui.theme.GrainCraftTheme
import com.jaygindin.graincraft.core.guide.LegendEntry
import com.jaygindin.graincraft.core.wood.Rgb
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DiagramLegendTest {
  private val names = listOf("A", "B", "C").map { it.repeat(LONG) }

  @Test
  fun wrapsLongNames() {
    val legend = names.mapIndexed { i, n ->
      LegendEntry(if (i == 1) null else Rgb.hex("#8B5A2B"), n)
    }
    runDesktopComposeUiTest(380, 400) {
      setContent { GrainCraftTheme(dark = false) { DiagramLegend(legend, Modifier.width(380.dp)) } }
      names.forEachIndexed { i, n -> onNodeWithTag("legend-$i").assertTextEquals(n) }
      val bounds = names.indices.map { onNodeWithTag("legend-$it").getUnclippedBoundsInRoot() }
      for (i in bounds.indices) for (j in i + 1 until bounds.size) {
        val a = bounds[i]
        val b = bounds[j]
        val apart = a.right <= b.left || b.right <= a.left || a.bottom <= b.top || b.bottom <= a.top
        assertTrue(apart, "entries $i and $j overlap: $a $b")
      }
    }
  }

  @Test
  fun emptyLegendDrawsNothing() {
    runDesktopComposeUiTest(380, 400) {
      setContent { GrainCraftTheme(dark = false) { DiagramLegend(emptyList()) } }
      onNodeWithTag("diagram-legend").assertDoesNotExist()
    }
  }

  private companion object {
    const val LONG = 40
  }
}
