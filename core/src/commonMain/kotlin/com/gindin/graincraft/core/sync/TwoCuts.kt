package com.gindin.graincraft.core.sync

import com.gindin.graincraft.core.design.WorkspaceJson
import com.gindin.graincraft.core.stock.PieceSize
import com.gindin.graincraft.core.stock.StockPiece
import kotlinx.serialization.json.jsonObject

private val SIZE_FIELDS = setOf("thickness", "width", "length")

/**
 * One piece that was last cut at different times on two sides. Each cut of a piece is later than
 * its last, so the [later] one tells what is left of it, whichever side was changed last.
 */
internal class TwoCuts
private constructor(
  private val before: StockPiece?,
  private val earlier: StockPiece,
  private val later: StockPiece,
) {
  val id: String
    get() = later.id

  /** Neither side knew of the other's cut, so what they left may be listed twice. */
  private val apart =
    earlier.cutAtMillis != before?.cutAtMillis && later.cutAtMillis != before?.cutAtMillis

  /** [merged] is the piece combined field by field. */
  fun combine(merged: StockPiece): StockPiece =
    merged.copy(
      size =
        PieceSize(
          size(merged) { it.thickness },
          size(merged) { it.width },
          size(merged) { it.length },
        ),
      // While one side still has some of it, it stays in the rack for the owner to check.
      removed =
        when {
          !apart -> merged.removed
          earlier.removed == null -> null
          else -> later.removed
        },
      cutAtMillis = later.cutAtMillis,
      checkLeftovers = apart || later.checkLeftovers,
    )

  private fun <T> size(merged: StockPiece, field: (PieceSize) -> T): T {
    val agreed = before?.let { field(it.size) }
    val bothChanged = listOf(earlier, later).none { field(it.size) == agreed }
    return field(if (bothChanged) later.size else merged.size)
  }

  /** The [choice] as [combine] makes it, or null where the warning to check the piece tells it. */
  fun correct(choice: FieldChoice): FieldChoice? {
    val field = choice.path.last()
    val ofTheCut = field in SIZE_FIELDS
    if (apart && (ofTheCut || field == "removed")) return null
    val cut = WorkspaceJson.json.encodeToJsonElement(StockPiece.serializer(), later).jsonObject
    return if (!ofTheCut || choice.kept == cut[field]) choice
    else choice.copy(kept = choice.dropped, dropped = choice.kept)
  }

  companion object {
    fun of(before: StockPiece?, mine: StockPiece?, theirs: StockPiece?): TwoCuts? {
      if (mine == null || theirs == null || mine.cutAtMillis == theirs.cutAtMillis) return null
      val (earlier, later) = listOf(mine, theirs).sortedBy { it.cutAtMillis ?: Long.MIN_VALUE }
      return TwoCuts(before, earlier, later)
    }
  }
}
