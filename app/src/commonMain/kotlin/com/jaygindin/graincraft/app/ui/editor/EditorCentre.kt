package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.jaygindin.graincraft.app.AppAction
import com.jaygindin.graincraft.app.ui.LocalUnitFormatter
import com.jaygindin.graincraft.app.ui.preview.BoardPreview
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.compile.CompiledDesign
import com.jaygindin.graincraft.core.compile.message
import com.jaygindin.graincraft.core.fabrication.CompileError
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_error
import org.jetbrains.compose.resources.painterResource

/** What the centre pane shows for a pixel grid: the board preview, or the grid to paint. */
enum class CentreMode {
  PREVIEW,
  PAINT,
}

/** What the centre pane needs to switch a pixel grid between its preview and its paint canvas. */
internal class CentreState(
  val mode: MutableState<CentreMode>,
  val viewModel: EditorViewModel,
  val paintKeys: @Composable (Map<AppAction, () -> Unit>) -> Unit,
)

/**
 * The board preview, with any compile errors in a card above it. A pixel grid has a `Preview |
 * Paint` switch above, and in paint mode the grid to paint instead of the preview; a grid that is
 * not paintable, from a damaged file, shows only the preview's error.
 */
@Composable
internal fun Centre(
  state: EditorState,
  compiled: CompiledDesign?,
  errors: List<CompileError>,
  centre: CentreState,
  modifier: Modifier,
) {
  var showDimensions by rememberSaveable { mutableStateOf(true) }
  val grid = state.design.pattern.paintableGrid
  Column(modifier) {
    if (grid != null) CentreModeButtons(centre.mode.value) { centre.mode.value = it }
    if (errors.isNotEmpty()) {
      CompileErrorCard(errors, Modifier.fillMaxWidth().padding(Spacing.lg))
    }
    if (grid != null && centre.mode.value == CentreMode.PAINT) {
      PaintPane(
        centre.viewModel,
        grid,
        state.design.finished.width,
        state.woods,
        state.finish,
        centre.paintKeys,
        Modifier.weight(1f).fillMaxWidth(),
      )
      return@Column
    }
    Box(Modifier.weight(1f).fillMaxWidth()) {
      if (compiled != null) {
        BoardPreview(
          layout = compiled.layout,
          woods = state.woods,
          finish = state.finish,
          edges = state.design.edges,
          target = state.design.finished,
          showDimensions = showDimensions,
          modifier = Modifier.fillMaxSize(),
        )
      } else if (errors.isEmpty()) {
        CircularProgressIndicator(Modifier.align(Alignment.Center))
      }
      DimensionsChip(
        showDimensions,
        onToggle = { showDimensions = !showDimensions },
        Modifier.align(Alignment.TopEnd).padding(Spacing.md),
      )
    }
  }
}

/** Shows or hides the board's size under its preview. */
@Composable
internal fun DimensionsChip(shown: Boolean, onToggle: () -> Unit, modifier: Modifier) {
  FilterChip(
    selected = shown,
    onClick = onToggle,
    label = { Text("Dimensions") },
    modifier = modifier.testTag("preview-dimensions-toggle"),
  )
}

@Composable
internal fun CompileErrorCard(errors: List<CompileError>, modifier: Modifier) {
  val formatter = LocalUnitFormatter.current
  Card(
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
      ),
    modifier = modifier.testTag("compile-error"),
  ) {
    Row(Modifier.padding(Spacing.lg), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
      Icon(painterResource(Res.drawable.ic_error), contentDescription = "Error")
      Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text("This design can't be built yet", style = MaterialTheme.typography.titleSmall)
        errors.forEachIndexed { i, error ->
          Text(
            error.message(formatter),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("compile-error-$i"),
          )
        }
      }
    }
  }
}
