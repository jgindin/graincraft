package com.gindin.graincraft.app.ui.lumber

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.gindin.graincraft.app.ui.LocalUnitFormatter
import com.gindin.graincraft.app.ui.diagram.DiagramCanvas
import com.gindin.graincraft.app.ui.diagram.LocalDiagramDispatcher
import com.gindin.graincraft.app.ui.editor.nameOf
import com.gindin.graincraft.app.ui.preview.ColorSwatch
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.guide.CuttingStep
import com.gindin.graincraft.core.guide.Diagram
import com.gindin.graincraft.core.guide.cuttingDiagram
import com.gindin.graincraft.core.guide.cuttingSteps
import com.gindin.graincraft.core.guide.joinAnd
import com.gindin.graincraft.core.guide.leavesText
import com.gindin.graincraft.core.stock.PieceThickness
import com.gindin.graincraft.core.stock.PlannedPiece
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.text
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Woods
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_expand_less
import graincraft.app.generated.resources.ic_expand_more
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource

/**
 * Each piece the plan cuts; the [open] ones show how to cut them. Nobody is to cut from a plan for
 * an earlier version of the board, so its pieces are only named. But one may have been cut before
 * the board changed, so what came out of it can be recorded all the same.
 *
 * @param actions null where the board is only to look at, or the rack can't change.
 */
@Composable
internal fun FromYourLumber(
  lumber: BoardLumberState,
  woods: Woods,
  open: OpenPieces,
  actions: BoardLumber?,
) {
  val build = lumber.build
  lumber.plan.pieces.withKeys().forEach { (id, planned) ->
    // Keyed so that a piece never shows for a moment the cuts of one that has left the plan.
    key(id) {
      PlannedPieceCard(id, planned, lumber, woods, open) {
        if (build != null && actions != null && !planned.cut) {
          TextButton(
            onClick = { actions.finishing.recorder.open(planned.piece.id, build.id) },
            modifier =
              Modifier.padding(start = Spacing.sm, bottom = Spacing.sm)
                .testTag("plan-record-${planned.piece.id}"),
          ) {
            Text("Record cuts")
          }
        }
      }
    }
  }
}

/**
 * The planned pieces, each with an id of its own. A board can have cut a piece, more than once
 * even, and hold what is left of it, so only what is still to cut goes by the piece's id.
 */
private fun List<PlannedPiece>.withKeys(): List<Pair<String, PlannedPiece>> {
  val cuts = mutableMapOf<String, Int>()
  return map { planned ->
    val id = planned.piece.id
    if (!planned.cut) return@map id to planned
    val n = (cuts[id] ?: 0) + 1
    cuts[id] = n
    "$id-cut-$n" to planned
  }
}

@Composable
private fun PlannedPieceCard(
  id: String,
  planned: PlannedPiece,
  lumber: BoardLumberState,
  woods: Woods,
  openPieces: OpenPieces,
  action: @Composable () -> Unit,
) {
  val piece = planned.piece
  val stale = lumber.stale
  val open = !stale && id in openPieces
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    modifier = Modifier.fillMaxWidth(),
  ) {
    ListItem(
      leadingContent = { ColorSwatch(woods.byId(piece.woodId)?.raw?.base) },
      headlineContent = { Text(piece.label.toString()) },
      supportingContent = {
        Text(givesText(planned))
      },
      trailingContent = {
        if (!stale) {
          Icon(
            painterResource(if (open) Res.drawable.ic_expand_less else Res.drawable.ic_expand_more),
            contentDescription = if (open) "Hide cuts" else "Show cuts",
          )
        }
      },
      colors = ListItemDefaults.colors(containerColor = Color.Transparent),
      modifier =
        Modifier.clickable(enabled = !stale) { openPieces.toggle(id) }.testTag("plan-piece-$id"),
    )
    if (open) Cuts(id, planned, lumber, woods)
    action()
  }
}

/** How to cut one piece: its diagram, its steps and what they leave. */
private class PieceCuts(val diagram: Diagram, val steps: List<CuttingStep>, val leaves: String?)

@Composable
private fun Cuts(id: String, planned: PlannedPiece, lumber: BoardLumberState, woods: Woods) {
  val f = LocalUnitFormatter.current
  val dispatcher = LocalDiagramDispatcher.current
  // Keyed by all that the cuts are made from: a new plan never shows the last one's while its own
  // are worked out, and one that leaves this piece as it was keeps them.
  val cuts =
    key(
      planned,
      lumber.plan.strips,
      lumber.leftovers[planned],
      lumber.profile,
      woods.byId(planned.piece.woodId),
      f,
    ) {
      // Off the main thread, as the diagram's labels are placed: a pixel grid has hundreds of
      // strips to number.
      produceState<PieceCuts?>(null) {
          value = withContext(dispatcher) { cutsOf(planned, lumber, woods, f) }
        }
        .value
    }
  val shown = cuts ?: return
  Column(
    Modifier.fillMaxWidth()
      .padding(start = Spacing.md, end = Spacing.md, bottom = Spacing.md)
      .testTag("plan-cuts-$id"),
    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
  ) {
    if (!planned.cut) PieceFacts(planned.piece)
    // A plain surface of its own, as the build guide's diagrams have.
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLowest,
      shape = MaterialTheme.shapes.small,
      modifier = Modifier.fillMaxWidth(),
    ) {
      DiagramCanvas(shown.diagram, Modifier.padding(Spacing.sm))
    }
    shown.steps.forEachIndexed { i, step ->
      Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text("${i + 1}.", style = MaterialTheme.typography.bodySmall)
        Column {
          Text(step.text, style = MaterialTheme.typography.bodySmall)
          step.parts.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
      }
    }
    shown.leaves?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    lumber.alsoPlannedBy[planned.piece.id]?.let {
      Text(alsoPlansText(it), style = MaterialTheme.typography.bodySmall)
    }
  }
}

/** Which board to fetch, and from where. */
@Composable
private fun PieceFacts(piece: StockPiece) {
  val f = LocalUnitFormatter.current
  val surface = if (piece.size.thickness is PieceThickness.Rough) "rough" else "surfaced"
  Column {
    Text("Size: ${piece.size.text(f)} $surface", style = MaterialTheme.typography.bodyMedium)
    if (piece.location.isNotBlank()) {
      Text("Where: ${piece.location}", style = MaterialTheme.typography.bodyMedium)
    }
  }
}

private fun cutsOf(
  planned: PlannedPiece,
  lumber: BoardLumberState,
  woods: Woods,
  f: UnitFormatter,
): PieceCuts {
  val strips = lumber.plan.strips
  val leftovers = lumber.leftovers.getValue(planned)
  val diagram = cuttingDiagram(planned, strips, woods, lumber.profile, f)
  // A cut that is made is only shown, as there is nothing left to do.
  if (planned.cut) return PieceCuts(diagram, emptyList(), null)
  return PieceCuts(
    diagram,
    cuttingSteps(planned, strips, leftovers, lumber.profile, f),
    leavesText(leftovers, f),
  )
}

/** That the other [designs] want this piece too; none of them holds it. */
private fun alsoPlansText(designs: List<String>): String =
  "${joinAnd(designs)} also ${if (designs.size == 1) "plans" else "plan"} on this piece."

/** The strips the board has from a piece; those that were spoiled are not among them. */
private fun givesText(planned: PlannedPiece): String {
  val n = planned.gives.size
  return if (!planned.cut) stripCount(n) else if (n == 0) "Cut" else "${stripCount(n)}, cut"
}

/** `1 strip`, or `4 Black Walnut strips` of a [wood]. */
internal fun stripCount(n: Int, wood: String? = null): String =
  listOfNotNull("$n", wood, if (n == 1) "strip" else "strips").joinToString(" ")

/**
 * The strips still to buy although the rack has their wood, or null when there are none. A cleverer
 * layout might fit them, so it does not say that they can't be cut from it. Those on offer to a
 * board in progress are not among them.
 */
internal fun notPlannedText(lumber: BoardLumberState, woods: Woods): String? {
  val owned = lumber.pieces.map { it.woodId }.toSet()
  val byWood =
    (lumber.offer ?: lumber.plan)
      .unplaced
      .filter { it.woodId in owned }
      .groupBy { it.woodId }
      .map { (id, unplaced) -> stripCount(unplaced.size, woods.nameOf(id)) }
  return if (byWood.isEmpty()) null else "Not planned from your lumber: ${joinAnd(byWood)}."
}
