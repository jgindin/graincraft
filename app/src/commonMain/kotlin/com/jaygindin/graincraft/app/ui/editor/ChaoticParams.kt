package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.ui.LocalUnitFormatter
import com.jaygindin.graincraft.app.ui.components.LengthField
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.compile.message
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.wood.Woods
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_add
import graincraft.app.generated.resources.ic_delete
import graincraft.app.generated.resources.ic_refresh
import org.jetbrains.compose.resources.painterResource

private val ROW_ICON = 20.dp

/** A chaotic board holds 2 to 4 species. */
private const val MIN_SPECIES = 2
private const val MAX_SPECIES = 4

/** What a new species falls back to when the catalog woods below are all in use. */
private val NEXT_SPECIES = listOf("black-walnut", "hard-maple", "american-cherry")

/**
 * A chaotic board's species from first to last, each a wood with a Remove button, then "Add
 * species", Suggest woods, the strip widths, the most a row shifts, the row height and Reshuffle,
 * which draws the strips again. A board holds 2 to 4 species, and the buttons stop there; species
 * tags count from 0. A value the compiler refuses shows why under its field.
 */
@Composable
internal fun ChaoticParams(
  pattern: PatternSpec.Chaotic,
  grainMode: GrainMode,
  woods: Woods,
  errors: List<CompileError>,
  suggest: @Composable () -> Unit,
  reshuffle: () -> Unit,
  update: PartUpdate<PatternSpec.Chaotic>,
) {
  val formatter = LocalUnitFormatter.current
  val species = pattern.species
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    ChaoticSpecies(species, grainMode, woods, update)
    errors
      .firstNotNullOfOrNull { it as? CompileError.SpeciesCount }
      ?.let {
        Text(
          it.message(formatter),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.testTag("chaos-species-error"),
        )
      }
    OutlinedButton(
      onClick = { update { it.copy(species = it.species + nextSpecies(it.species)) } },
      enabled = species.size < MAX_SPECIES,
      modifier = Modifier.testTag("chaos-add-species"),
    ) {
      Icon(
        painterResource(Res.drawable.ic_add),
        contentDescription = null,
        modifier = Modifier.size(ROW_ICON),
      )
      Text("Add species", Modifier.padding(start = Spacing.sm))
    }
    suggest()
    ChaoticLengths(pattern, errors, formatter, update)
    FilledTonalButton(onClick = reshuffle, modifier = Modifier.testTag("chaos-reshuffle")) {
      Icon(
        painterResource(Res.drawable.ic_refresh),
        contentDescription = null,
        modifier = Modifier.size(ROW_ICON),
      )
      Text("Reshuffle", Modifier.padding(start = Spacing.sm))
    }
  }
}

/** One wood dropdown per species with its Remove button. */
@Composable
private fun ChaoticSpecies(
  species: List<String>,
  grainMode: GrainMode,
  woods: Woods,
  update: PartUpdate<PatternSpec.Chaotic>,
) {
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    species.forEachIndexed { i, id ->
      Row(verticalAlignment = Alignment.CenterVertically) {
        SpeciesDropdown(
          "Species ${i + 1}",
          woods,
          id,
          grainMode,
          "chaos-species-$i",
          Modifier.weight(1f),
        ) { picked ->
          update { it.copy(species = it.species.mapIndexed { j, s -> if (j == i) picked else s }) }
        }
        IconButton(
          onClick = { update { it.copy(species = it.species.filterIndexed { j, _ -> j != i }) } },
          enabled = species.size > MIN_SPECIES,
          modifier = Modifier.testTag("chaos-remove-$i"),
        ) {
          Icon(
            painterResource(Res.drawable.ic_delete),
            contentDescription = "Remove",
            modifier = Modifier.size(ROW_ICON),
          )
        }
      }
    }
  }
}

/** The first catalog wood the board does not use yet, else a copy of the last species. */
private fun nextSpecies(species: List<String>): String =
  NEXT_SPECIES.firstOrNull { it !in species } ?: species.lastOrNull() ?: NEXT_SPECIES.first()

@Composable
private fun ChaoticLengths(
  pattern: PatternSpec.Chaotic,
  errors: List<CompileError>,
  formatter: UnitFormatter,
  update: PartUpdate<PatternSpec.Chaotic>,
) {
  fun problem(field: String): String? =
    errors
      .firstOrNull {
        (it is CompileError.OutOfRange && it.field == field) ||
          (it is CompileError.NonPositiveDimension && it.field == field)
      }
      ?.message(formatter)
  // An empty width range is the pair's fault, so it shows under the maximum.
  val emptyRange =
    errors.firstNotNullOfOrNull { it as? CompileError.WidthRangeEmpty }?.message(formatter)
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    LengthField(
      label = "Minimum strip width",
      value = pattern.minWidth,
      onValueChange = { l -> update.update("chaos-min") { it.copy(minWidth = l) } },
      testTag = "chaos-min",
      supportingText = problem("minWidth"),
      allowZero = false,
      modifier = Modifier.fillMaxWidth(),
    )
    LengthField(
      label = "Maximum strip width",
      value = pattern.maxWidth,
      onValueChange = { l -> update.update("chaos-max") { it.copy(maxWidth = l) } },
      testTag = "chaos-max",
      supportingText = problem("maxWidth") ?: emptyRange,
      allowZero = false,
      modifier = Modifier.fillMaxWidth(),
    )
    LengthField(
      label = "Maximum row shift",
      value = pattern.maxShift,
      onValueChange = { l -> update.update("chaos-shift") { it.copy(maxShift = l) } },
      testTag = "chaos-shift",
      supportingText = problem("maxShift") ?: "Each row slides by up to this much, either way",
      modifier = Modifier.fillMaxWidth(),
    )
    LengthField(
      label = "Row height",
      value = pattern.rowHeight,
      onValueChange = { l -> update.update("chaos-row") { it.copy(rowHeight = l) } },
      testTag = "chaos-row",
      supportingText = problem("rowHeight"),
      allowZero = false,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}
