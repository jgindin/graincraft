package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.ui.components.Hint
import com.jaygindin.graincraft.app.ui.theme.Spacing
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_brush
import graincraft.app.generated.resources.ic_colorize
import graincraft.app.generated.resources.ic_fill
import graincraft.app.generated.resources.ic_flip
import graincraft.app.generated.resources.ic_image
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** The `Preview | Paint` switch above the centre pane, shown only for a pixel grid. */
@OptIn(ExperimentalMaterial3Api::class) // SegmentedButton is still experimental in Material 3
@Composable
internal fun CentreModeButtons(mode: CentreMode, onSelect: (CentreMode) -> Unit) {
  Row(
    Modifier.fillMaxWidth().padding(top = Spacing.md),
    horizontalArrangement = Arrangement.Center,
  ) {
    SingleChoiceSegmentedButtonRow {
      CentreMode.entries.forEachIndexed { i, m ->
        SegmentedButton(
          selected = mode == m,
          onClick = { onSelect(m) },
          shape = SegmentedButtonDefaults.itemShape(i, CentreMode.entries.size),
          modifier = Modifier.testTag("centre-${m.name.lowercase()}"),
        ) {
          Text(if (m == CentreMode.PREVIEW) "Preview" else "Paint")
        }
      }
    }
  }
}

private data class ToolButton(
  val tool: PaintTool,
  val label: String,
  val hint: String,
  val icon: DrawableResource,
)

private val TOOLS =
  listOf(
    ToolButton(
      PaintTool.BRUSH,
      "Brush",
      "Paint cells one at a time or by dragging (B)",
      Res.drawable.ic_brush,
    ),
    ToolButton(
      PaintTool.FILL,
      "Fill",
      "Fill the connected cells of one wood (F)",
      Res.drawable.ic_fill,
    ),
    ToolButton(
      PaintTool.PICK,
      "Pick",
      "Pick the wood of a cell to paint with (I)",
      Res.drawable.ic_colorize,
    ),
  )

/**
 * Brush, Fill and Pick (keys B, F and I), the left-right and top-bottom mirrors, and, at the far
 * end, Pictures…, which offers a ready-made picture to start from. Hovering any of them says what
 * it does.
 */
@Composable
internal fun PaintToolbar(
  paint: PaintState,
  onTool: (PaintTool) -> Unit,
  onMirror: (leftRight: Boolean, topBottom: Boolean) -> Unit,
  picturesEnabled: Boolean,
  onPictures: () -> Unit,
) {
  Row(
    Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
  ) {
    ToolButtons(paint.tool, onTool)
    Text(
      "Mirror",
      style = MaterialTheme.typography.labelLarge,
      modifier = Modifier.padding(start = Spacing.lg),
    )
    MirrorButton(
      "paint-mirror-lr",
      "Mirror left and right",
      paint.mirrorLeftRight,
      turned = false,
    ) {
      onMirror(it, paint.mirrorTopBottom)
    }
    MirrorButton(
      "paint-mirror-tb",
      "Mirror top and bottom",
      paint.mirrorTopBottom,
      turned = true,
    ) {
      onMirror(paint.mirrorLeftRight, it)
    }
    // Pictures replaces the painting rather than painting, so it stands apart at the end, labelled.
    Spacer(Modifier.weight(1f))
    PicturesButton(picturesEnabled, onPictures)
  }
}

@OptIn(ExperimentalMaterial3Api::class) // SegmentedButton is still experimental in Material 3
@Composable
private fun ToolButtons(selected: PaintTool, onTool: (PaintTool) -> Unit) {
  SingleChoiceSegmentedButtonRow {
    TOOLS.forEachIndexed { i, t ->
      val tag = "paint-${t.tool.name.lowercase()}"
      // The row shares its width out by weight among its direct children, and the tooltip box
      // around each button nests it too deep for that, so each gets the same width instead.
      Hint(t.hint, tag, modifier = Modifier.width(91.dp)) {
        SegmentedButton(
          selected = selected == t.tool,
          onClick = { onTool(t.tool) },
          shape = SegmentedButtonDefaults.itemShape(i, TOOLS.size),
          icon = {
            Icon(
              painterResource(t.icon),
              contentDescription = null,
              modifier = Modifier.size(SegmentedButtonDefaults.IconSize),
            )
          },
          modifier = Modifier.fillMaxWidth().testTag(tag),
        ) {
          Text(t.label)
        }
      }
    }
  }
}

/** A mirror toggle; [turned] turns the flip icon a quarter for the top-bottom mirror. */
@Composable
private fun MirrorButton(
  tag: String,
  name: String,
  checked: Boolean,
  turned: Boolean,
  onChecked: (Boolean) -> Unit,
) {
  Hint("$name: paint the matching cell too", tag) {
    FilledIconToggleButton(
      checked = checked,
      onCheckedChange = onChecked,
      modifier = Modifier.testTag(tag),
    ) {
      Icon(
        painterResource(Res.drawable.ic_flip),
        contentDescription = name,
        modifier = if (turned) Modifier.rotate(90f) else Modifier,
      )
    }
  }
}

@Composable
private fun PicturesButton(enabled: Boolean, onClick: () -> Unit) {
  Hint("Start from a ready-made picture", "paint-pictures") {
    OutlinedButton(
      onClick = onClick,
      enabled = enabled,
      modifier = Modifier.testTag("paint-pictures"),
    ) {
      Icon(
        painterResource(Res.drawable.ic_image),
        contentDescription = null,
        modifier = Modifier.size(ButtonDefaults.IconSize),
      )
      Text("Pictures…", Modifier.padding(start = Spacing.sm))
    }
  }
}
