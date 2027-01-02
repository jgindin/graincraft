package com.gindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.components.LengthField
import com.gindin.graincraft.app.ui.components.ScrollingColumn
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.compile.message
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.fabrication.CompileError
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.units.Length

/**
 * The left pane: grain, finished size, pattern and its parameters, and edge details. Every change
 * is one undo step, applied to the design as it is when the change lands.
 *
 * @param pieces the owner's lumber, for the wood suggestions.
 */
@Composable
internal fun DesignPane(
  state: EditorState,
  viewModel: EditorViewModel,
  errors: List<CompileError>,
  pieces: List<StockPiece>,
  onEditPicture: () -> Unit,
  modifier: Modifier,
) {
  val design = state.design
  val shop by viewModel.shopProfile.collectAsState()
  Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier) {
    ScrollingColumn(
      "design-scrollbar",
      verticalArrangement = Arrangement.spacedBy(Spacing.md),
      contentPadding = PaddingValues(Spacing.lg),
    ) {
      Heading("Grain")
      GrainPicker(design.grainMode, viewModel::requestGrainMode)
      HorizontalDivider()
      Heading("Finished size")
      SizeFields(design.finished, errors) { key, f ->
        viewModel.edit(key) { it.copy(finished = f(it.finished)) }
      }
      HorizontalDivider()
      Heading("Pattern")
      PatternChoice(state, viewModel)
      PatternParams(
        design.pattern,
        design.grainMode,
        design.finished.width,
        state.woods,
        errors,
        shop,
        suggest = { SuggestWoods(state, viewModel, pieces) },
        pixelGrid = { grid ->
          PixelGridParams(
            grid,
            state.woods,
            viewModel,
            suggest = { SuggestWoods(state, viewModel, pieces) },
            onEditPicture = onEditPicture,
          )
        },
        reshuffle = viewModel::reshuffle,
      ) { key, f ->
        viewModel.edit(key) { it.copy(pattern = f(it.pattern)) }
      }
      HorizontalDivider()
      Heading("Edge details")
      EdgeDetailsSection(design.edges) { key, f ->
        viewModel.edit(key) { it.copy(edges = f(it.edges)) }
      }
    }
  }
}

/**
 * Changes one part of the design, [T], as an undo step. A field that commits every keystroke passes
 * its own key, so they share one step; other controls, length fields included, pass none.
 */
internal fun interface PartUpdate<T> {
  fun update(key: String?, change: (T) -> T)
}

internal operator fun <T> PartUpdate<T>.invoke(change: (T) -> T) = update(null, change)

/** The same updates, aimed at a part [P] of [T] that [lift] applies a change to. */
internal fun <T, P> PartUpdate<T>.part(lift: (T, (P) -> P) -> T): PartUpdate<P> =
  PartUpdate { key, change ->
    update(key) { lift(it, change) }
  }

@Composable
private fun Heading(text: String) {
  Text(text, style = MaterialTheme.typography.titleSmall)
}

@OptIn(ExperimentalMaterial3Api::class) // SegmentedButton is still experimental in Material 3
@Composable
private fun GrainPicker(mode: GrainMode, onPick: (GrainMode) -> Unit) {
  SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
    GRAIN_SEGMENTS.forEachIndexed { i, segment ->
      SegmentedButton(
        selected = mode == segment.mode,
        onClick = { onPick(segment.mode) },
        shape = SegmentedButtonDefaults.itemShape(i, GRAIN_SEGMENTS.size),
        modifier = Modifier.testTag("grain-${segment.tag}"),
      ) {
        Text(segment.label)
      }
    }
  }
}

/** Length, width and thickness; a size the compiler refuses shows why under its field. */
@Composable
private fun SizeFields(
  finished: Dimensions,
  errors: List<CompileError>,
  update: PartUpdate<Dimensions>,
) {
  val formatter = LocalUnitFormatter.current
  fun problem(field: String): String? =
    errors
      .firstOrNull {
        (it is CompileError.OutOfRange && it.field == field) ||
          (it is CompileError.NonPositiveDimension && it.field == field)
      }
      ?.message(formatter)

  @Composable
  fun field(label: String, field: String, value: Length, set: (Dimensions, Length) -> Dimensions) =
    LengthField(
      label = label,
      value = value,
      onValueChange = { l -> update { set(it, l) } },
      testTag = "dim-$field",
      supportingText = problem(field),
      allowZero = false,
      modifier = Modifier.fillMaxWidth(),
    )

  Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    field("Length", "length", finished.length) { d, l -> d.copy(length = l) }
    field("Width", "width", finished.width) { d, l -> d.copy(width = l) }
    field("Thickness", "thickness", finished.thickness) { d, l -> d.copy(thickness = l) }
  }
}
