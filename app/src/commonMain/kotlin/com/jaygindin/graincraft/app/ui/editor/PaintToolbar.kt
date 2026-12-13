package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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

private data class ToolButton(val tool: PaintTool, val label: String, val icon: DrawableResource)

private val TOOLS =
  listOf(
    ToolButton(PaintTool.BRUSH, "Brush", Res.drawable.ic_brush),
    ToolButton(PaintTool.FILL, "Fill", Res.drawable.ic_fill),
    ToolButton(PaintTool.PICK, "Pick", Res.drawable.ic_colorize),
  )

/**
 * Brush, Fill and Pick (keys B, F and I), the left-right and top-bottom mirrors, and, at the far
 * end, Pictures…, which offers a ready-made picture to start from.
 */
@OptIn(ExperimentalMaterial3Api::class) // SegmentedButton is still experimental in Material 3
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
    SingleChoiceSegmentedButtonRow {
      TOOLS.forEachIndexed { i, t ->
        SegmentedButton(
          selected = paint.tool == t.tool,
          onClick = { onTool(t.tool) },
          shape = SegmentedButtonDefaults.itemShape(i, TOOLS.size),
          icon = {
            Icon(
              painterResource(t.icon),
              contentDescription = null,
              modifier = Modifier.size(SegmentedButtonDefaults.IconSize),
            )
          },
          modifier = Modifier.testTag("paint-${t.tool.name.lowercase()}"),
        ) {
          Text(t.label)
        }
      }
    }
    Text(
      "Mirror",
      style = MaterialTheme.typography.labelLarge,
      modifier = Modifier.padding(start = Spacing.lg),
    )
    FilledIconToggleButton(
      checked = paint.mirrorLeftRight,
      onCheckedChange = { onMirror(it, paint.mirrorTopBottom) },
      modifier = Modifier.testTag("paint-mirror-lr"),
    ) {
      Icon(painterResource(Res.drawable.ic_flip), contentDescription = "Mirror left and right")
    }
    FilledIconToggleButton(
      checked = paint.mirrorTopBottom,
      onCheckedChange = { onMirror(paint.mirrorLeftRight, it) },
      modifier = Modifier.testTag("paint-mirror-tb"),
    ) {
      Icon(
        painterResource(Res.drawable.ic_flip),
        contentDescription = "Mirror top and bottom",
        modifier = Modifier.rotate(90f),
      )
    }
    // Pictures replaces the painting rather than painting, so it stands apart at the end, labelled.
    Spacer(Modifier.weight(1f))
    PicturesButton(picturesEnabled, onPictures)
  }
}

@Composable
private fun PicturesButton(enabled: Boolean, onClick: () -> Unit) {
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
