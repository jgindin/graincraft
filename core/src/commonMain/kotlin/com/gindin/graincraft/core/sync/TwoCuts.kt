package com.gindin.graincraft.core.sync

import com.gindin.graincraft.core.design.WorkspaceJson
import com.gindin.graincraft.core.stock.PieceSize
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.StockPiece
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject

private val SIZE_FIELDS = setOf("thickness", "width", "length")

/**
 * One piece as two sides have it, where a cut says more than its fields do one by one. Each cut of
 * a piece is later than its last, so the [later] one tells what is left of it, whichever side was
 * changed last.
 *
 * @param before the piece as the two last agreed on it, null also when it was added since.
 * @param noneAgreed that the two have agreed on no rack at all, so either may be an old copy.
 */
internal class TwoCuts
private constructor(
  private val noneAgreed: Boolean,
  private val before: StockPiece?,
  private val earlier: PieceSide,
  private val later: PieceSide,
) {
  private val sameTime = earlier.cutAt == later.cutAt
  private val onlyEarlier = earlier.left - later.left
  private val onlyLater = later.left - earlier.left

  /** Neither side knew of the other's cut, so what they left may be listed twice. */
  private val apart = (onlyEarlier.isNotEmpty() && onlyLater.isNotEmpty()) || bothCutSince()

  /** One side is a copy from before the last cut, so the other knows all there is. */
  private val oldCopy = before == null && !sameTime && (earlier.cutAt == null || knewOfBoth())

  /** One cut used the piece up, and the side that has it all the same put it back. */
  private val isPutBack =
    sameTime && listOf(earlier, later).let { s -> s.any { it.isInShop } && s.any { it.usedByCut } }

  private val toCheck = apart || (noneAgreed && (usedUpUnexplained() || cutUnexplained()))

  /** The later side's word counts on whether the piece is in the shop, and not the later save. */
  private val laterTells = !sameTime && (toCheck || oldCopy || knewOfBoth())

  private fun bothCutSince(): Boolean {
    val known = setOf(before?.cutAtMillis, later.cutAt)
    return later.cutAt != before?.cutAtMillis && earlier.cutAt !in known && !knewOfBoth()
  }

  /**
   * Whether the later cut was made where the earlier side's last one was known: what that left is
   * there, with all the rest that side has. That is so of an old copy, and of a side that heard no
   * answer to what it sent. A cut that left nothing to know it by may not have been known, nor that
   * the piece was taken away since.
   */
  private fun knewOfBoth(): Boolean =
    onlyEarlier.isEmpty() && earlier.leftLast && (earlier.isInShop || earlier.usedByCut)

  /**
   * One side used the piece up without a cut to say when, by hand or in an older app. The other may
   * be a copy from before, or may have put the piece back.
   */
  private fun usedUpUnexplained(): Boolean =
    (earlier.usedUp && later.isInShop) || (sameTime && later.usedUp && earlier.isInShop)

  /** An older app's cut has no time, but what it left tells of it. */
  private fun cutUnexplained(): Boolean =
    later.cutAt == null && (onlyEarlier + onlyLater).isNotEmpty()

  /** [merged] is the piece combined field by field. */
  fun combine(merged: StockPiece): StockPiece =
    merged.copy(
      size =
        PieceSize(
          size(merged) { it.thickness },
          size(merged) { it.width },
          size(merged) { it.length },
        ),
      removed =
        when {
          // While one side still has some of it, it stays in the rack for the owner to check.
          toCheck && listOf(earlier, later).any { it.isInShop } -> null
          isPutBack -> null
          laterTells -> later.piece.removed
          else -> merged.removed
        },
      cutAtMillis = later.cutAt,
      checkLeftovers = toCheck || isStillWarned(merged),
    )

  /**
   * Whether a warning there was still stands. A side may not have heard of it when it cut the piece
   * again, and one that took it away may not have seen all that the other side's cuts left.
   */
  private fun isStillWarned(merged: StockPiece): Boolean {
    val warned = if (sameTime) merged.checkLeftovers else later.piece.checkLeftovers
    val since = before?.checkLeftovers != true
    return warned ||
      (earlier.piece.checkLeftovers && (since || onlyEarlier.isNotEmpty())) ||
      (later.piece.checkLeftovers && (since || onlyLater.isNotEmpty()))
  }

  private fun <T> size(merged: StockPiece, field: (PieceSize) -> T): T {
    val agreed = before?.let { field(it.size) }
    val bothChanged = listOf(earlier, later).none { field(it.piece.size) == agreed }
    return field(if (bothChanged && !sameTime) later.piece.size else merged.size)
  }

  /** The [choice] as [combine] makes it, or null where the warning to check the piece tells it. */
  fun correct(choice: FieldChoice): FieldChoice? {
    val field = choice.path.last()
    val isSize = field in SIZE_FIELDS
    val isRemoved = field == "removed"
    if (toCheck && (isSize || isRemoved)) return null
    val kept =
      when {
        isRemoved && isPutBack -> JsonNull
        (isSize && !sameTime) || (isRemoved && laterTells) -> later.field(field)
        else -> choice.kept
      }
    return if (choice.kept == kept) choice
    else choice.copy(kept = choice.dropped, dropped = choice.kept)
  }

  companion object {
    /** The pieces that both sides have, by id. */
    fun of(base: Rack?, mine: Rack, theirs: Rack): Map<String, TwoCuts> {
      val before = base?.pieces.orEmpty().associateBy { it.id }
      val known = base?.leftByCuts().orEmpty().mapValues { it.value.keys }
      fun sides(rack: Rack): Map<String, PieceSide> {
        val left = rack.leftByCuts()
        return rack.pieces.associate {
          it.id to PieceSide(it, left[it.id].orEmpty() - known[it.id].orEmpty())
        }
      }
      val there = sides(theirs)
      return sides(mine)
        .filterKeys { it in there }
        .mapValues { (id, side) ->
          val (earlier, later) =
            listOf(side, there.getValue(id)).sortedBy { it.cutAt ?: Long.MIN_VALUE }
          TwoCuts(base == null, before[id], earlier, later)
        }
    }
  }
}

/**
 * One side's [piece], and what its cuts left that the agreed rack doesn't have: the id of each, and
 * the time it is from.
 */
private class PieceSide(val piece: StockPiece, since: Map<String, Long>) {
  val left = since.keys
  val cutAt = piece.cutAtMillis

  /** The last cut left something. */
  val leftLast = since.values.any { it == cutAt }
  val isInShop = piece.removed == null
  val usedUp = piece.removed?.reason == RemovalReason.USED

  /** Nothing was left of the piece itself, rather than that someone took it away since. */
  val usedByCut = usedUp && piece.removed?.atMillis == cutAt

  fun field(name: String): JsonElement =
    WorkspaceJson.json.encodeToJsonElement(StockPiece.serializer(), piece).jsonObject[name]
      ?: JsonNull
}

/** By piece, its leftovers and the cuts that boards recorded in it: their ids, and their times. */
private fun Rack.leftByCuts(): Map<String, Map<String, Long>> {
  val leftovers = pieces.mapNotNull { piece ->
    piece.parentId?.let { it to (piece.id to piece.addedAtMillis) }
  }
  val cuts = builds.flatMap { build -> build.cuts.map { it.pieceId to (it.id to it.cutAtMillis) } }
  return (leftovers + cuts).groupBy({ it.first }, { it.second }).mapValues { it.value.toMap() }
}
