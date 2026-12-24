package com.jaygindin.graincraft.app.ui.rack

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.jaygindin.graincraft.app.ui.LocalUnitFormatter
import com.jaygindin.graincraft.app.ui.library.formatDate
import com.jaygindin.graincraft.app.ui.preview.ColorSwatch
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.app.ui.woods.FlagIcon
import com.jaygindin.graincraft.core.fabrication.formatBoardFeet
import com.jaygindin.graincraft.core.stock.PieceThickness
import com.jaygindin.graincraft.core.stock.RackTotals
import com.jaygindin.graincraft.core.stock.Verdict
import com.jaygindin.graincraft.core.stock.WoodTotal
import com.jaygindin.graincraft.core.stock.boardFeet
import com.jaygindin.graincraft.core.stock.valueOf
import com.jaygindin.graincraft.core.units.UnitFormatter
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_warning

@Composable
internal fun PieceRow(row: RackRow, onClick: () -> Unit) {
  val f = LocalUnitFormatter.current
  val piece = row.piece
  val removed = piece.removed
  val dim = MaterialTheme.colorScheme.outline
  Card(
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth(),
  ) {
    ListItem(
      leadingContent = { ColorSwatch(row.wood?.raw?.base) },
      overlineContent = { Text(piece.label.toString()) },
      headlineContent = { Text(row.woodName) },
      supportingContent = { Text(rowDetails(row, f)) },
      trailingContent = { RowTrailing(row) },
      colors =
        if (removed == null) ListItemDefaults.colors(containerColor = Color.Transparent)
        else
          ListItemDefaults.colors(
            containerColor = Color.Transparent,
            headlineColor = dim,
            overlineColor = dim,
            supportingColor = dim,
            trailingIconColor = dim,
          ),
      modifier = Modifier.clickable(onClick = onClick).testTag("rack-row-${tagOf(piece.label)}"),
    )
  }
}

/** The row's second line: size, location, and anything wrong with its label or parent. */
private fun rowDetails(row: RackRow, f: UnitFormatter): String {
  val piece = row.piece
  val rough = piece.size.thickness is PieceThickness.Rough
  return buildList {
      add(piece.size.text(f) + if (rough) " rough" else "")
      if (piece.location.isNotBlank()) add(piece.location)
      piece.removed?.let { add("${it.reason.label()} ${formatDate(it.atMillis)}") }
      if (row.duplicateLabel) add("Another piece has this label; relabel one")
      if (row.missingParent) add("cut from a piece no longer in the file")
    }
    .joinToString(" · ")
}

@Composable
private fun RowTrailing(row: RackRow) {
  val piece = row.piece
  Row(
    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val verdict = row.check.verdict
    if (verdict != Verdict.WORTH_KEEPING && piece.removed == null) {
      FlagIcon(Res.drawable.ic_warning, verdict.label(), "rack-mark-${tagOf(piece.label)}")
    }
    val bf = piece.size.boardFeet()
    Text(formatBoardFeet(bf))
    piece.pricePerBoardFoot?.let {
      Text(formatMoney(valueOf(bf, it)))
    }
  }
}

@Composable
internal fun Totals(totals: RackTotals, woods: List<WoodChoice>) {
  fun text(label: String, t: WoodTotal) =
    "$label ${pieces(t.pieces)} ${formatBoardFeet(t.boardFeet)}" +
      (t.value?.let { " ${formatMoney(it)}" } ?: "")
  Row(
    horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.padding(bottom = Spacing.lg),
  ) {
    Text("Totals", style = MaterialTheme.typography.titleSmall)
    totals.byWood.forEach { t ->
      val name = woods.firstOrNull { it.id == t.woodId }?.name ?: t.woodId.orEmpty()
      Text(text(name, t), modifier = Modifier.testTag("rack-total-${t.woodId}"))
    }
    Text(text("All", totals.all), modifier = Modifier.testTag("rack-total-all"))
  }
}
