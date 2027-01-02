package com.gindin.graincraft.app.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.wood.Woods

/** The choice to show only the designs that can be built. */
internal class CanBuildFilter(val on: Boolean, val onChange: (Boolean) -> Unit)

/**
 * What the library shows of the owner's lumber: [byDesign] by design id, and the [filter], null
 * where there is none to offer.
 */
internal class LibraryLumber(val byDesign: Map<String, DesignLumber>, val filter: CanBuildFilter?) {
  /** False while the plan of any of [items] is still being worked out. */
  fun isPlanned(items: List<LibraryItem>): Boolean = items.all {
    it.compiled == null || it.id in byDesign
  }
}

/** The plans of the library's designs, and the filter while there is lumber to filter by. */
@Composable
internal fun desktopLumber(viewModel: LibraryViewModel): LibraryLumber {
  val planner = viewModel.planner
  val byDesign by viewModel.lumber.collectAsState()
  val hasLumber by planner.hasLumber.collectAsState()
  val canBuildOnly by planner.canBuildOnly.collectAsState()
  return LibraryLumber(
    byDesign,
    if (hasLumber) CanBuildFilter(canBuildOnly, planner::showCanBuildOnly) else null,
  )
}

@Composable
internal fun CanBuildChip(filter: CanBuildFilter) {
  FilterChip(
    selected = filter.on,
    onClick = { filter.onChange(!filter.on) },
    label = { Text("Can build now") },
    modifier = Modifier.padding(horizontal = Spacing.xl).testTag("library-can-build"),
  )
}

@Composable
internal fun NothingToBuild() {
  Box(Modifier.fillMaxSize().padding(Spacing.xl), contentAlignment = Alignment.Center) {
    Text(
      "No design can be built from your lumber yet.",
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}

/** A card's line on whether the rack has the lumber for its design. */
@Composable
internal fun LumberLine(
  id: String,
  compiled: CompiledDesign,
  lumber: DesignLumber,
  woods: Woods,
) {
  // The woods its Lumber tab knows, so that both call a wood by one name.
  val known = woods.withExtra(compiled.design.embeddedCustomWoods)
  Text(
    if (lumber.canBuild) "You have the lumber" else shortText(lumber.shopping, known),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.testTag("design-lumber-$id"),
  )
}
