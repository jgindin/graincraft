package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.ui.LocalUnitFormatter
import com.jaygindin.graincraft.app.ui.components.LengthField
import com.jaygindin.graincraft.app.ui.preview.ColorSwatch
import com.jaygindin.graincraft.app.ui.theme.LocalRatingColors
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.compile.message
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import com.jaygindin.graincraft.core.design.rating
import com.jaygindin.graincraft.core.fabrication.BASKETWEAVE_STRIPS
import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.fabrication.SEAM_RANGE
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.wood.Rating
import com.jaygindin.graincraft.core.wood.WoodSpecies
import com.jaygindin.graincraft.core.wood.Woods
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_add
import graincraft.app.generated.resources.ic_delete
import org.jetbrains.compose.resources.painterResource

private val SWATCH_SIZE = 20.dp
private val ROW_ICON = 20.dp
private const val FALLBACK_CELL_STRIP = "black-walnut"
private const val SEAM_WOOD = "hard-maple"
private const val SEAM_WOOD_ON_MAPLE = "black-walnut"
private val SEAM_WIDTH = Length.inches(0, 1, 4)

/**
 * The fields of whichever pattern the design has. A pixel grid's ([pixelGrid]) resize and remove
 * woods through the editor, which asks before dropping paint, so they come in as a slot. A chaotic
 * board's, a chevron's and a cubes board's fields show the compiler's [errors], and [reshuffle]
 * draws its strips again.
 */
@Composable
internal fun PatternParams(
  pattern: PatternSpec,
  grainMode: GrainMode,
  boardWidth: Length,
  woods: Woods,
  errors: List<CompileError>,
  shop: ShopProfile,
  suggest: @Composable () -> Unit,
  pixelGrid: @Composable (PatternSpec.PixelGrid) -> Unit,
  reshuffle: () -> Unit,
  update: PartUpdate<PatternSpec>,
) {
  when (pattern) {
    is PatternSpec.Stripes ->
      StripListEditor(
        pattern,
        grainMode,
        boardWidth,
        woods,
        suggest,
        update.part<PatternSpec, PatternSpec.Stripes> { p, f ->
          if (p is PatternSpec.Stripes) f(p) else p
        },
      )
    is PatternSpec.Checkerboard ->
      CheckerboardParams(
        pattern,
        grainMode,
        woods,
        suggest,
        update.part<PatternSpec, PatternSpec.Checkerboard> { p, f ->
          if (p is PatternSpec.Checkerboard) f(p) else p
        },
      )
    is PatternSpec.Brick ->
      BrickParams(
        pattern,
        grainMode,
        woods,
        suggest,
        update.part<PatternSpec, PatternSpec.Brick> { p, f ->
          if (p is PatternSpec.Brick) f(p) else p
        },
      )
    is PatternSpec.Basketweave ->
      BasketweaveParams(
        pattern,
        grainMode,
        woods,
        suggest,
        update.part<PatternSpec, PatternSpec.Basketweave> { p, f ->
          if (p is PatternSpec.Basketweave) f(p) else p
        },
      )
    is PatternSpec.PixelGrid -> pixelGrid(pattern)
    is PatternSpec.Chaotic,
    is PatternSpec.Chevron,
    is PatternSpec.TumblingCubes ->
      LaterPatternParams(pattern, grainMode, woods, errors, shop, suggest, reshuffle, update)
    is PatternSpec.Bookmatch ->
      BookmatchParams(
        pattern,
        grainMode,
        woods,
        suggest,
        update.part<PatternSpec, PatternSpec.Bookmatch> { p, f ->
          if (p is PatternSpec.Bookmatch) f(p) else p
        },
      )
  }
}

/** The fields of the patterns that show the compiler's [errors]; see [PatternParams]. */
@Composable
private fun LaterPatternParams(
  pattern: PatternSpec,
  grainMode: GrainMode,
  woods: Woods,
  errors: List<CompileError>,
  shop: ShopProfile,
  suggest: @Composable () -> Unit,
  reshuffle: () -> Unit,
  update: PartUpdate<PatternSpec>,
) {
  when (pattern) {
    is PatternSpec.Chaotic ->
      ChaoticParams(
        pattern,
        grainMode,
        woods,
        errors,
        suggest,
        reshuffle,
        update.part<PatternSpec, PatternSpec.Chaotic> { p, f ->
          if (p is PatternSpec.Chaotic) f(p) else p
        },
      )
    is PatternSpec.Chevron ->
      ChevronParams(
        pattern,
        grainMode,
        woods,
        errors,
        shop,
        suggest,
        update.part<PatternSpec, PatternSpec.Chevron> { p, f ->
          if (p is PatternSpec.Chevron) f(p) else p
        },
      )
    is PatternSpec.TumblingCubes ->
      CubesParams(
        pattern,
        grainMode,
        woods,
        errors,
        suggest,
        update.part<PatternSpec, PatternSpec.TumblingCubes> { p, f ->
          if (p is PatternSpec.TumblingCubes) f(p) else p
        },
      )
    // PatternParams shows these itself; naming them keeps this `when` exhaustive, so a new
    // pattern can't compile without fields.
    is PatternSpec.Stripes,
    is PatternSpec.Checkerboard,
    is PatternSpec.Brick,
    is PatternSpec.Basketweave,
    is PatternSpec.PixelGrid,
    is PatternSpec.Bookmatch -> Unit
  }
}

/**
 * A bookmatch's wood, and its seam strip: a switch, and while it is on the seam's wood and finished
 * width. A width outside what a seam can be says so and is not saved.
 */
@Composable
private fun BookmatchParams(
  pattern: PatternSpec.Bookmatch,
  grainMode: GrainMode,
  woods: Woods,
  suggest: @Composable () -> Unit,
  update: PartUpdate<PatternSpec.Bookmatch>,
) {
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    SpeciesDropdown("Wood", woods, pattern.speciesId, grainMode, "bm-wood") { id ->
      update { it.copy(speciesId = id) }
    }
    SwitchRow("Seam strip", "bm-seam", pattern.seam != null) { on ->
      update { it.copy(seam = if (on) newSeam(it.speciesId) else null) }
    }
    pattern.seam?.let { SeamFields(it, grainMode, woods, update) }
    suggest()
  }
}

@Composable
private fun SeamFields(
  seam: Strip,
  grainMode: GrainMode,
  woods: Woods,
  update: PartUpdate<PatternSpec.Bookmatch>,
) {
  val formatter = LocalUnitFormatter.current
  SpeciesDropdown("Seam wood", woods, seam.speciesId, grainMode, "bm-seam-wood") { id ->
    update { it.copy(seam = it.seam?.copy(speciesId = id)) }
  }
  LengthField(
    label = "Seam width",
    value = seam.width,
    onValueChange = { l -> update { it.copy(seam = it.seam?.copy(width = l)) } },
    testTag = "bm-seam-width",
    allowZero = false,
    check = { width ->
      CompileError.OutOfRange("seamWidth", SEAM_RANGE.start, SEAM_RANGE.endInclusive)
        .takeUnless { width in SEAM_RANGE }
        ?.message(formatter)
    },
    modifier = Modifier.fillMaxWidth(),
  )
}

/** A new seam is a 1/4" accent: maple, or walnut where the board itself is maple. */
private fun newSeam(boardWood: String): Strip =
  Strip(if (boardWood == SEAM_WOOD) SEAM_WOOD_ON_MAPLE else SEAM_WOOD, SEAM_WIDTH)

@Composable
private fun CheckerboardParams(
  pattern: PatternSpec.Checkerboard,
  grainMode: GrainMode,
  woods: Woods,
  suggest: @Composable () -> Unit,
  update: PartUpdate<PatternSpec.Checkerboard>,
) {
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    SpeciesDropdown("Wood A", woods, pattern.speciesA, grainMode, "checker-a") { id ->
      update { it.copy(speciesA = id) }
    }
    SpeciesDropdown("Wood B", woods, pattern.speciesB, grainMode, "checker-b") { id ->
      update { it.copy(speciesB = id) }
    }
    suggest()
    LengthField(
      label = "Cell size",
      value = pattern.targetCell,
      onValueChange = { l -> update { it.copy(targetCell = l) } },
      testTag = "checker-cell",
      supportingText = "Squares are adjusted slightly to fit the board",
      allowZero = false,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

/**
 * A basketweave cell's strips from first to last, each a wood with a Remove button, then "Add
 * strip", Suggest woods and the cell size. The strips are equal widths, so a strip is only its
 * wood; a cell holds 2 to 5 of them, and the buttons stop there. Strip tags count from 0.
 */
@Composable
private fun BasketweaveParams(
  pattern: PatternSpec.Basketweave,
  grainMode: GrainMode,
  woods: Woods,
  suggest: @Composable () -> Unit,
  update: PartUpdate<PatternSpec.Basketweave>,
) {
  val strips = pattern.cellStrips
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    strips.forEachIndexed { i, id ->
      Row(verticalAlignment = Alignment.CenterVertically) {
        SpeciesDropdown(
          "Strip ${i + 1}",
          woods,
          id,
          grainMode,
          "bw-strip-$i",
          Modifier.weight(1f),
        ) { picked ->
          update {
            it.copy(cellStrips = it.cellStrips.mapIndexed { j, s -> if (j == i) picked else s })
          }
        }
        IconButton(
          onClick = {
            update { it.copy(cellStrips = it.cellStrips.filterIndexed { j, _ -> j != i }) }
          },
          enabled = strips.size > BASKETWEAVE_STRIPS.first,
          modifier = Modifier.testTag("bw-remove-$i"),
        ) {
          Icon(
            painterResource(Res.drawable.ic_delete),
            contentDescription = "Remove",
            modifier = Modifier.size(ROW_ICON),
          )
        }
      }
    }
    OutlinedButton(
      onClick = { update { it.copy(cellStrips = it.cellStrips + nextCellStrip(it.cellStrips)) } },
      enabled = strips.size < BASKETWEAVE_STRIPS.last,
      modifier = Modifier.testTag("bw-add-strip"),
    ) {
      Icon(
        painterResource(Res.drawable.ic_add),
        contentDescription = null,
        modifier = Modifier.size(ROW_ICON),
      )
      Text("Add strip", Modifier.padding(start = Spacing.sm))
    }
    suggest()
    LengthField(
      label = "Cell size",
      value = pattern.targetCell,
      onValueChange = { l -> update { it.copy(targetCell = l) } },
      testTag = "bw-cell",
      supportingText = "Cells are adjusted slightly to fit the board",
      allowZero = false,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

/**
 * A new cell strip continues the alternation: a copy of the one before the last. A file edited by
 * hand can hold fewer than two, so it falls back to the last, or to walnut.
 */
private fun nextCellStrip(strips: List<String>): String =
  strips.getOrNull(strips.size - 2) ?: strips.lastOrNull() ?: FALLBACK_CELL_STRIP

@Composable
private fun BrickParams(
  pattern: PatternSpec.Brick,
  grainMode: GrainMode,
  woods: Woods,
  suggest: @Composable () -> Unit,
  update: PartUpdate<PatternSpec.Brick>,
) {
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    SpeciesDropdown("Bricks", woods, pattern.brickSpecies, grainMode, "brick-species") { id ->
      update { it.copy(brickSpecies = id) }
    }
    SpeciesDropdown("Mortar", woods, pattern.mortarSpecies, grainMode, "mortar-species") { id ->
      update { it.copy(mortarSpecies = id) }
    }
    suggest()
    LengthField(
      label = "Brick width",
      value = pattern.targetBrickWidth,
      onValueChange = { l -> update { it.copy(targetBrickWidth = l) } },
      testTag = "brick-width",
      allowZero = false,
      modifier = Modifier.fillMaxWidth(),
    )
    LengthField(
      label = "Brick height",
      value = pattern.targetBrickHeight,
      onValueChange = { l -> update { it.copy(targetBrickHeight = l) } },
      testTag = "brick-height",
      allowZero = false,
      modifier = Modifier.fillMaxWidth(),
    )
    LengthField(
      label = "Mortar width",
      value = pattern.mortarWidth,
      onValueChange = { l -> update { it.copy(mortarWidth = l) } },
      testTag = "mortar-width",
      allowZero = false,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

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
  val selected = woods.byId(selectedId)
  val ratings = LocalRatingColors.current
  ExposedDropdownMenuBox(
    expanded = open,
    onExpandedChange = { open = it && enabled },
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
    ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
      speciesMenuOrder(woods).forEach { wood ->
        val rating = grainMode?.rating(wood.suitability)?.rating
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
          onClick = {
            onSelect(wood.id)
            open = false
          },
          modifier = Modifier.testTag("$tag-${wood.id}"),
        )
      }
    }
  }
}

/**
 * The species in the order the wood menus list them: alphabetical by name, ignoring case, with
 * custom woods mixed in, so a wood is found where its name says it is.
 */
internal fun speciesMenuOrder(woods: Woods): List<WoodSpecies> =
  woods.all.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
