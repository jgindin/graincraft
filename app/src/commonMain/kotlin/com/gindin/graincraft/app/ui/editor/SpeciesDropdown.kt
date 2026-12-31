package com.gindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gindin.graincraft.app.ui.preview.ColorSwatch
import com.gindin.graincraft.app.ui.theme.LocalRatingColors
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.rating
import com.gindin.graincraft.core.wood.Rating
import com.gindin.graincraft.core.wood.WoodSpecies
import com.gindin.graincraft.core.wood.Woods
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_search
import org.jetbrains.compose.resources.painterResource

private val SWATCH_SIZE = 20.dp

/**
 * A read-only field that opens a menu of every wood, built-in and custom, each with its swatch.
 * Woods not suited to [grainMode] can still be picked, but are marked in the rating colour; with no
 * grain mode (a piece of lumber, not a board) nothing is marked. Option tags are `<tag>-<species
 * id>`.
 */
@OptIn(ExperimentalMaterial3Api::class) // ExposedDropdownMenuBox is still experimental
@Composable
internal fun SpeciesDropdown(
  label: String,
  woods: Woods,
  selectedId: String,
  grainMode: GrainMode?,
  tag: String,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  onSelect: (String) -> Unit,
) {
  var open by remember { mutableStateOf(false) }
  var query by remember { mutableStateOf("") }
  val selected = woods.byId(selectedId)
  ExposedDropdownMenuBox(
    expanded = open,
    onExpandedChange = {
      open = it && enabled
      if (open) query = ""
    },
    modifier = modifier,
  ) {
    OutlinedTextField(
      value = selected?.name ?: selectedId,
      onValueChange = {},
      readOnly = true,
      enabled = enabled,
      singleLine = true,
      label = { Text(label) },
      leadingIcon = { ColorSwatch(selected?.raw?.base, size = SWATCH_SIZE) },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
      modifier =
        Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
          .fillMaxWidth()
          .testTag(tag),
    )
    // Not ExposedDropdownMenu, whose popup keeps Android's keyboard away from the search field.
    DropdownMenu(
      expanded = open,
      onDismissRequest = { open = false },
      modifier = Modifier.exposedDropdownSize(),
    ) {
      WoodSearch(query, { query = it }, "$tag-search")
      val shown =
        speciesMenuOrder(woods).filter { it.name.contains(query.trim(), ignoreCase = true) }
      if (shown.isEmpty()) {
        DropdownMenuItem(text = { Text("No wood matches") }, onClick = {}, enabled = false)
      }
      shown.forEach { wood ->
        WoodItem(wood, grainMode, "$tag-${wood.id}") {
          onSelect(wood.id)
          open = false
        }
      }
    }
  }
}

/** One wood in a wood menu: its swatch and name, marked when the grain can't use it. */
@Composable
private fun WoodItem(wood: WoodSpecies, grainMode: GrainMode?, tag: String, onClick: () -> Unit) {
  val rating = grainMode?.rating(wood.suitability)?.rating
  val ratings = LocalRatingColors.current
  DropdownMenuItem(
    text = { Text(wood.name) },
    leadingIcon = { ColorSwatch(wood.raw.base, size = SWATCH_SIZE) },
    trailingIcon =
      if (rating == Rating.NOT_SUITABLE) {
        {
          Text(
            "Not suitable",
            style = MaterialTheme.typography.labelMedium,
            color = ratings.notSuitable,
          )
        }
      } else {
        null
      },
    onClick = onClick,
    modifier = Modifier.testTag(tag),
  )
}

/** The search field at the top of a wood menu; it takes the keyboard when the menu opens. */
@Composable
private fun WoodSearch(query: String, onQuery: (String) -> Unit, tag: String) {
  val focus = remember { FocusRequester() }
  OutlinedTextField(
    value = query,
    onValueChange = onQuery,
    placeholder = { Text("Search woods") },
    leadingIcon = { Icon(painterResource(Res.drawable.ic_search), contentDescription = null) },
    singleLine = true,
    modifier =
      Modifier.padding(horizontal = Spacing.sm).fillMaxWidth().focusRequester(focus).testTag(tag),
  )
  LaunchedEffect(Unit) { focus.requestFocus() }
}

/**
 * The species in the order the wood menus list them: alphabetical by name, ignoring case, with
 * custom woods mixed in, so a wood is found where its name says it is.
 */
internal fun speciesMenuOrder(woods: Woods): List<WoodSpecies> =
  woods.all.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
