package com.jaygindin.graincraft.app.ui.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * [content], a control tagged [tag], with a tooltip saying [text] while the pointer is over it, so
 * an icon says what it does (and its key, where it has one). The tooltip is tagged `<tag>-tooltip`.
 * It shows [above] the control for controls along the bottom of a pane, otherwise below; a
 * [modifier] such as a row's weight goes on the box around the control.
 */
@OptIn(ExperimentalMaterial3Api::class) // TooltipBox is still experimental in Material 3
@Composable
internal fun Hint(
  text: String,
  tag: String,
  above: Boolean = false,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val anchor = if (above) TooltipAnchorPosition.Above else TooltipAnchorPosition.Below
  TooltipBox(
    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(anchor),
    tooltip = { PlainTooltip { Text(text, Modifier.testTag("$tag-tooltip")) } },
    state = rememberTooltipState(),
    modifier = modifier,
  ) {
    content()
  }
}
