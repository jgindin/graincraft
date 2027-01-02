package com.gindin.graincraft.app.ui.lumber

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.components.FormDialog
import com.gindin.graincraft.app.ui.components.ScrollingColumn
import com.gindin.graincraft.app.ui.preview.ColorSwatch
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.stripCount
import com.gindin.graincraft.core.stock.text
import com.gindin.graincraft.core.wood.Woods

/**
 * Asks which pieces [board] may take, all of them at first, and shows what each gives and what is
 * left to buy. Start claims what is shown, so it waits for the plan, and when the lumber has
 * changed meanwhile the dialog stays open and plans again. Shown while [BoardLumber.starting] is
 * open.
 */
@Composable
internal fun StartBoardDialog(board: BoardLumber, woods: Woods) {
  val starting = board.starting
  val without by starting.without.collectAsState()
  val shown by starting.shown.collectAsState()
  val leftOut = without ?: return
  FormDialog(
    title = "Start board",
    maxWidth = 560.dp,
    dismissLabel = "Cancel",
    dismissTag = "start-cancel",
    onDismiss = starting::dismiss,
    confirm = {
      Button(
        enabled = shown?.let { it.finished && it.without == leftOut } == true,
        onClick = { board.start(leftOut) },
        modifier = Modifier.testTag("start-confirm"),
      ) {
        Text("Start")
      }
    },
  ) {
    ScrollingColumn("start-scrollbar", verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
      shown?.let { StartFields(it, leftOut, starting, woods) }
    }
  }
}

@Composable
private fun StartFields(
  shown: StartPlan,
  leftOut: Set<String>,
  starting: StartBoard,
  woods: Woods,
) {
  if (shown.pieces.isEmpty()) {
    Text("None of your lumber fits this board.", style = MaterialTheme.typography.bodyMedium)
  }
  shown.pieces.forEach { piece ->
    val use = piece.id !in leftOut
    StartPiece(
      piece,
      use,
      gives = if (use) shown.gives(piece.id) else null,
      woods,
      onUse = { starting.use(piece.id, it) },
    )
  }
  val plan = shown.plan
  if (plan == null) {
    CheckingRow(shown.trying, tag = "start-checking")
  } else {
    ShoppingHeading(Modifier.padding(top = Spacing.md))
    ShoppingList(plan.shopping, woods, tags = "start")
  }
}

/** @param gives the strips the plan takes from the piece, or null while that isn't known. */
@Composable
private fun StartPiece(
  piece: StockPiece,
  use: Boolean,
  gives: Int?,
  woods: Woods,
  onUse: (Boolean) -> Unit,
) {
  val f = LocalUnitFormatter.current
  val about = listOf(piece.size.text(f), piece.location).filter { it.isNotBlank() }
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    modifier =
      Modifier.fillMaxWidth()
        .toggleable(value = use, role = Role.Checkbox, onValueChange = onUse)
        .padding(vertical = Spacing.xs)
        .testTag("start-piece-${piece.id}"),
  ) {
    Checkbox(checked = use, onCheckedChange = null)
    ColorSwatch(woods.byId(piece.woodId)?.raw?.base)
    Column(Modifier.weight(1f)) {
      Text(piece.label.toString(), style = MaterialTheme.typography.bodyLarge)
      Text(
        about.joinToString(" · "),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (gives != null) {
      Text(
        if (gives == 0) "Not needed" else stripCount(gives),
        style = MaterialTheme.typography.bodyMedium,
      )
    }
  }
}
