package com.jaygindin.graincraft.app.ui.woods

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import com.jaygindin.graincraft.app.ui.components.VerticalScrollIndicator
import com.jaygindin.graincraft.app.ui.components.isNarrow
import com.jaygindin.graincraft.app.ui.components.screenMargin
import com.jaygindin.graincraft.app.ui.components.searchWidth
import com.jaygindin.graincraft.app.ui.preview.ColorSwatch
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.wood.GrainRating
import com.jaygindin.graincraft.core.wood.WoodSpecies
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_add
import graincraft.app.generated.resources.ic_expand_less
import graincraft.app.generated.resources.ic_expand_more
import graincraft.app.generated.resources.ic_palette
import graincraft.app.generated.resources.ic_search
import graincraft.app.generated.resources.ic_warning
import graincraft.app.generated.resources.ic_water_drop
import org.jetbrains.compose.resources.painterResource

private val FILTER_LABELS =
  mapOf(
    WoodFilter.RECOMMENDED_ONLY to "Recommended only",
    WoodFilter.HIDE_NOT_SUITABLE to "Hide not suitable",
    WoodFilter.CUSTOM to "Custom",
  )

/**
 * The species list: search, filters, expandable rows, and the custom wood dialog.
 *
 * @param searchFocus focuses the search field, for the app's find shortcut.
 */
@Composable
fun WoodsScreen(
  viewModel: WoodsViewModel,
  searchFocus: FocusRequester = remember { FocusRequester() },
) {
  val woods by viewModel.visible.collectAsState()
  val query by viewModel.query.collectAsState()
  val filters by viewModel.filters.collectAsState()
  // `null` is closed; a dialog for a new wood has no species to edit.
  var dialog by remember { mutableStateOf<CustomWoodDialogTarget?>(null) }
  var deleting by remember { mutableStateOf<WoodSpecies?>(null) }

  WoodsContent(
    woods = woods,
    query = query,
    filters = filters,
    onQuery = viewModel::setQuery,
    onFilter = viewModel::setFilter,
    onAdd = { dialog = CustomWoodDialogTarget(null) },
    onEdit = { dialog = CustomWoodDialogTarget(it) },
    onDelete = { deleting = it },
    searchFocus = searchFocus,
  )
  dialog?.let { target ->
    CustomWoodDialog(
      initial = target.wood,
      onSave = {
        viewModel.saveCustom(it)
        dialog = null
      },
      onDismiss = { dialog = null },
    )
  }
  deleting?.let { wood ->
    DeleteWoodDialog(
      wood = wood,
      blockedReason = { viewModel.deleteBlockedReason(wood.id) },
      onDelete = {
        viewModel.deleteCustom(wood.id)
        deleting = null
      },
      onDismiss = { deleting = null },
    )
  }
}

/** Which dialog to open: [wood] is the custom wood being edited, or null to add one. */
private class CustomWoodDialogTarget(val wood: WoodSpecies?)

@OptIn(ExperimentalMaterial3Api::class) // TopAppBar is still experimental in Material 3
@Composable
private fun WoodsContent(
  woods: List<WoodSpecies>,
  query: String,
  filters: Set<WoodFilter>,
  onQuery: (String) -> Unit,
  onFilter: (WoodFilter, Boolean) -> Unit,
  onAdd: () -> Unit,
  onEdit: (WoodSpecies) -> Unit,
  onDelete: (WoodSpecies) -> Unit,
  searchFocus: FocusRequester,
) {
  var expanded by rememberSaveable { mutableStateOf(emptySet<String>()) }
  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Woods") },
        actions = {
          Button(onClick = onAdd, modifier = Modifier.testTag("woods-add-custom")) {
            Icon(painterResource(Res.drawable.ic_add), contentDescription = null)
            Text("Add custom wood", modifier = Modifier.padding(start = Spacing.sm))
          }
          Spacer(Modifier.width(Spacing.lg))
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
          ),
      )
    },
    containerColor = MaterialTheme.colorScheme.background,
    modifier = Modifier.fillMaxSize().testTag("screen-woods"),
  ) { padding ->
    Column(
      verticalArrangement = Arrangement.spacedBy(Spacing.md),
      modifier = Modifier.padding(padding).padding(horizontal = screenMargin()),
    ) {
      SearchAndFilters(query, filters, onQuery, onFilter, searchFocus)
      val listState = rememberLazyListState()
      Box(Modifier.fillMaxSize()) {
        LazyColumn(
          state = listState,
          verticalArrangement = Arrangement.spacedBy(Spacing.sm),
          modifier = Modifier.fillMaxSize().padding(end = Spacing.md).testTag("woods-list"),
        ) {
          items(woods, key = { it.id }) { wood ->
            val open = wood.id in expanded
            WoodRow(
              wood = wood,
              expanded = open,
              onToggle = { expanded = if (open) expanded - wood.id else expanded + wood.id },
              onEdit = { onEdit(wood) },
              onDelete = { onDelete(wood) },
            )
          }
        }
        VerticalScrollIndicator(
          listState,
          Modifier.matchParentSize().wrapContentWidth(Alignment.End).testTag("woods-scrollbar"),
        )
      }
    }
  }
}

@Composable
private fun WoodRow(
  wood: WoodSpecies,
  expanded: Boolean,
  onToggle: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  val narrow = isNarrow()
  Card(
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth(),
  ) {
    ListItem(
      leadingContent = {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
          ColorSwatch(wood.raw.base, Modifier.testTag("wood-raw-${wood.id}"))
          ColorSwatch(wood.oiled.base, Modifier.testTag("wood-oiled-${wood.id}"))
        }
      },
      headlineContent = { Text(wood.name) },
      supportingContent = {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
          Text("Janka ${wood.jankaLbf} lbf · ${wood.poreType.label()}")
          if (narrow) RatingsBelow(wood, onToggle)
        }
      },
      trailingContent = { RowTrailing(wood, expanded, showRatings = !narrow) },
      colors = ListItemDefaults.colors(containerColor = Color.Transparent),
      modifier = Modifier.clickable(onClick = onToggle).testTag("wood-row-${wood.id}"),
    )
    if (expanded) WoodDetails(wood, onEdit, onDelete)
  }
}

@Composable
private fun RowTrailing(wood: WoodSpecies, expanded: Boolean, showRatings: Boolean) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (wood.oily) {
      FlagIcon(
        Res.drawable.ic_water_drop,
        "Oily: wipe with acetone before gluing",
        "wood-oily-${wood.id}",
      )
    }
    if (wood.bleedsColor) {
      FlagIcon(
        Res.drawable.ic_palette,
        "Colour can bleed into neighbouring wood",
        "wood-bleeds-${wood.id}",
      )
    }
    if (wood.irritant) {
      FlagIcon(Res.drawable.ic_warning, "Dust irritates skin or lungs", "wood-irritant-${wood.id}")
    }
    if (showRatings) Ratings(wood, onClick = {})
    Icon(
      painterResource(if (expanded) Res.drawable.ic_expand_less else Res.drawable.ic_expand_more),
      contentDescription = if (expanded) "Collapse" else "Expand",
    )
  }
}

@Composable
private fun Ratings(wood: WoodSpecies, onClick: () -> Unit) {
  val rated = wood.suitability
  RatingChip("Edge", rated.edgeGrain.rating, Modifier.testTag("wood-edge-${wood.id}"), onClick)
  RatingChip("End", rated.endGrain.rating, Modifier.testTag("wood-end-${wood.id}"), onClick)
}

/** The ratings under the wood's name. They take up most of the row, so they open it too. */
@Composable
private fun RatingsBelow(wood: WoodSpecies, onClick: () -> Unit) {
  // The whole row can be tapped, so the chips need no room of their own around them for a finger.
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
      verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
      Ratings(wood, onClick)
    }
  }
}

@Composable
private fun WoodDetails(wood: WoodSpecies, onEdit: () -> Unit, onDelete: () -> Unit) {
  Column(
    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    modifier =
      Modifier.padding(horizontal = Spacing.lg)
        .padding(bottom = Spacing.lg)
        .testTag("wood-reasons-${wood.id}"),
  ) {
    if (wood.botanicalName.isNotBlank()) {
      Text(
        wood.botanicalName,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    GrainReasons("Edge grain", wood.suitability.edgeGrain)
    GrainReasons("End grain", wood.suitability.endGrain)
    wood.notes.forEach { Text("Note: $it", style = MaterialTheme.typography.bodyMedium) }
    if (wood.custom) {
      Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        OutlinedButton(onClick = onEdit, modifier = Modifier.testTag("wood-edit-${wood.id}")) {
          Text("Edit")
        }
        TextButton(onClick = onDelete, modifier = Modifier.testTag("wood-delete-${wood.id}")) {
          Text("Delete")
        }
      }
    }
  }
}

@Composable
private fun GrainReasons(title: String, rating: GrainRating) {
  Column {
    Text("$title: ${rating.rating.label()}", style = MaterialTheme.typography.titleSmall)
    rating.reasons.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
  }
}

@Composable
private fun SearchAndFilters(
  query: String,
  filters: Set<WoodFilter>,
  onQuery: (String) -> Unit,
  onFilter: (WoodFilter, Boolean) -> Unit,
  searchFocus: FocusRequester,
) {
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    OutlinedTextField(
      value = query,
      onValueChange = onQuery,
      placeholder = { Text("Search woods") },
      leadingIcon = { Icon(painterResource(Res.drawable.ic_search), contentDescription = null) },
      singleLine = true,
      modifier = Modifier.then(searchWidth()).focusRequester(searchFocus).testTag("woods-search"),
    )
    WoodFilter.entries.forEach { filter ->
      FilterChip(
        selected = filter in filters,
        onClick = { onFilter(filter, filter !in filters) },
        label = { Text(FILTER_LABELS.getValue(filter)) },
        modifier = Modifier.testTag("woods-filter-${filter.name.lowercase()}"),
      )
    }
  }
}

/**
 * Asks before deleting a custom wood, or says why it can't be: pieces still in the rack use it. The
 * check reads the rack, so Delete only appears once it has said yes.
 */
@Composable
private fun DeleteWoodDialog(
  wood: WoodSpecies,
  blockedReason: suspend () -> String?,
  onDelete: () -> Unit,
  onDismiss: () -> Unit,
) {
  var checked by remember(wood.id) { mutableStateOf(false) }
  var reason by remember(wood.id) { mutableStateOf<String?>(null) }
  LaunchedEffect(wood.id) {
    reason = blockedReason()
    checked = true
  }
  val blocked = reason
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (blocked == null) "Delete ${wood.name}?" else "Can't delete ${wood.name}") },
    text = {
      Text(
        blocked?.let { "$it Remove those pieces from the rack first." }
          ?: "Designs that use it keep their own copy, so they are not changed.",
      )
    },
    confirmButton = {
      if (checked && blocked == null) {
        TextButton(onClick = onDelete, modifier = Modifier.testTag("wood-delete-confirm")) {
          Text("Delete")
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.testTag("wood-delete-cancel")) {
        Text(if (blocked == null) "Cancel" else "OK")
      }
    },
  )
}
