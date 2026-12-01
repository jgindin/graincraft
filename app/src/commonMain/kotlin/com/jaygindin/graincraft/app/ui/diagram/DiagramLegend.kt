package com.jaygindin.graincraft.app.ui.diagram

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.guide.LegendEntry

/**
 * A diagram's species legend, laid out as real text that wraps to the width it is given, so a long
 * name never runs into the next one. A swatch with no fill is an outline only.
 */
@OptIn(ExperimentalLayoutApi::class) // FlowRow is still experimental in Compose foundation
@Composable
fun DiagramLegend(legend: List<LegendEntry>, modifier: Modifier = Modifier) {
  if (legend.isEmpty()) return
  FlowRow(
    modifier.testTag("diagram-legend"),
    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
  ) {
    legend.forEachIndexed { i, entry ->
      Row(
        Modifier.testTag("legend-$i").semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
      ) {
        val swatch =
          Modifier.size(Spacing.lg)
            .let { m -> entry.fill?.let { m.background(Color(it.argb)) } ?: m }
            .border(1.dp, MaterialTheme.colorScheme.outline)
        Spacer(swatch)
        Spacer(Modifier.width(Spacing.xs))
        Text(entry.name, style = MaterialTheme.typography.labelSmall)
      }
    }
  }
}
