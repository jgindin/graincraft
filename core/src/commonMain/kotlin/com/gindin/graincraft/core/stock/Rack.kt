package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.units.Length
import kotlinx.serialization.Serializable

private const val MOST_AT_ONCE = 50

/** What the owner types to add pieces; the rack hands out the labels and ids. */
data class NewPiece(
  val woodId: String,
  val size: PieceSize,
  val location: String = "",
  val pricePerBoardFoot: Long? = null,
  val note: String = "",
)

/**
 * Totals for one wood, or for the whole rack when [woodId] is null. [value] counts priced pieces.
 */
data class WoodTotal(val woodId: String?, val pieces: Int, val boardFeet: Double, val value: Long?)

data class RackTotals(val byWood: List<WoodTotal>, val all: WoodTotal)

/**
 * Every piece of lumber the owner has had, and the custom woods' label codes. Pieces are never
 * deleted, only marked removed, so a label once handed out is never handed out again: new numbers
 * are one more than the highest any piece has ever had.
 */
@Serializable
data class Rack(
  val pieces: List<StockPiece> = emptyList(),
  /** Custom wood id to its two- or four-letter code. */
  val codes: Map<String, String> = emptyMap(),
  /** The boards in progress and built, in the order they were started here. */
  val builds: List<BoardBuild> = emptyList(),
) {
  init {
    // Ids are identity: two pieces with one id can't be told apart, so such a file is unreadable.
    require(pieces.map { it.id }.toSet().size == pieces.size) { "two pieces share an id" }
    require(builds.map { it.id }.toSet().size == builds.size) { "two boards share an id" }
  }

  fun codeFor(woodId: String): String? = WoodCodes.catalog[woodId] ?: codes[woodId]

  /** Sets a custom wood's code. A code is fixed once any piece uses it. */
  fun withCustomCode(woodId: String, code: String): Rack {
    require(woodId !in WoodCodes.catalog) { "catalog woods have fixed codes" }
    require(WoodCodes.isValidCustom(code)) { "custom codes are two or four letters" }
    require(codes.none { (id, c) -> c == code && id != woodId }) { "$code is taken" }
    val current = codes[woodId]
    require(current == null || current == code || pieces.none { it.woodId == woodId }) {
      "$current is already on boards"
    }
    return copy(codes = codes + (woodId to code))
  }

  fun nextLabels(code: String, count: Int): List<PieceLabel> {
    val highest = handedOut().filter { it.code == code }.maxOfOrNull { it.numbers[0] } ?: 0
    return (1..count).map { PieceLabel(code, listOf(highest + it)) }
  }

  /** Adds [count] pieces alike, each with its own label. */
  fun add(piece: NewPiece, count: Int, newId: () -> String, nowMillis: Long): Rack {
    val code = requireNotNull(codeFor(piece.woodId)) { "${piece.woodId} has no code yet" }
    require(count in 1..MOST_AT_ONCE) { "add 1 to $MOST_AT_ONCE pieces at once" }
    val added =
      nextLabels(code, count).map {
        StockPiece(
          id = newId(),
          label = it,
          woodId = piece.woodId,
          size = piece.size,
          location = piece.location,
          pricePerBoardFoot = piece.pricePerBoardFoot,
          note = piece.note,
          addedAtMillis = nowMillis,
        )
      }
    return copy(pieces = pieces + added)
  }

  /** The wood and label never change: the label's code comes from the wood. */
  fun edit(
    id: String,
    size: PieceSize,
    location: String,
    pricePerBoardFoot: Long?,
    note: String,
  ): Rack =
    change(id) {
      it.copy(size = size, location = location, pricePerBoardFoot = pricePerBoardFoot, note = note)
    }

  /**
   * Records a cut. The piece that keeps the pencil mark takes the marked size as its new one, or is
   * removed as used when there is none; each leftover becomes a child piece. A cut never adds wood,
   * so nothing may be bigger than the piece it came from. A piece a board holds is cut with
   * [recordCuts], so that the board knows.
   */
  fun cut(id: String, cuts: RecordedCuts, newId: () -> String, nowMillis: Long): Rack {
    val (marked, leftovers) = cuts
    val parent = requireNotNull(pieces.find { it.id == id }) { "no piece $id" }
    require(parent.removed == null) { "${parent.label} is no longer in the rack" }
    require(id !in claims()) { "${parent.label} is held by a board" }
    (listOfNotNull(marked) + leftovers).forEach {
      require(it.fitsIn(parent.size, cuts.stock ?: parent.size.thicknessLength())) {
        "a leftover can't be bigger than ${parent.label}"
      }
    }
    val labels = nextChildren(parent.label, leftovers.size)
    val children =
      leftovers.zip(labels) { size, label ->
        StockPiece(
          id = newId(),
          label = label,
          woodId = parent.woodId,
          size = size,
          location = parent.location,
          pricePerBoardFoot = parent.pricePerBoardFoot,
          addedAtMillis = nowMillis,
          parentId = parent.id,
        )
      }
    val cut = parent.copy(cutAtMillis = timeAfter(parent.cutAtMillis, nowMillis))
    val cutParent =
      if (marked != null) cut.copy(size = marked)
      else cut.copy(removed = Removal(nowMillis, RemovalReason.USED))
    return copy(pieces = pieces.map { if (it.id == id) cutParent else it } + children)
  }

  /** A piece a board holds is released first, so that the board says its strips are needed. */
  fun remove(id: String, reason: RemovalReason, note: String, nowMillis: Long): Rack =
    change(id) {
      require(id !in claims()) { "${it.label} is held by a board" }
      require(it.removed == null) { "${it.label} is already removed" }
      it.copy(removed = Removal(nowMillis, reason, note))
    }

  /**
   * Puts a removed piece back. It comes back free: a board that still claimed it when it went, as
   * when it was removed on another device, has lost it.
   */
  fun restore(id: String): Rack {
    val gone = pieces.any { it.id == id && it.removed != null }
    val rack = if (gone) loseClaims(id, LostReason.REMOVED) else this
    return rack.change(id) { it.copy(removed = null) }
  }

  fun keepAnyway(id: String, kept: Boolean): Rack = change(id) { it.copy(keptAnyway = kept) }

  /** The owner has pencilled the new label on the board. */
  fun relabelDone(id: String): Rack = change(id) { it.copy(relabelFrom = null) }

  private fun change(id: String, f: (StockPiece) -> StockPiece): Rack {
    require(pieces.any { it.id == id }) { "no piece $id" }
    return copy(pieces = pieces.map { if (it.id == id) f(it) else it })
  }
}

/** The owner has compared the list with what is left of a piece that two devices cut. */
fun Rack.leftoversChecked(id: String): Rack =
  copy(pieces = pieces.map { if (it.id == id) it.copy(checkLeftovers = false) else it })

/** Every label a piece has or still has pencilled on it; none may be handed out again. */
fun Rack.handedOut(): List<PieceLabel> = pieces.flatMap { listOfNotNull(it.label, it.relabelFrom) }

/** The labels that the next [count] pieces cut from the one labelled [parent] get, in order. */
fun Rack.nextChildren(parent: PieceLabel, count: Int): List<PieceLabel> {
  val depth = parent.numbers.size
  val highest =
    handedOut()
      .filter {
        it.code == parent.code &&
          it.numbers.size == depth + 1 &&
          it.numbers.take(depth) == parent.numbers
      }
      .maxOfOrNull { it.numbers.last() } ?: 0
  return (1..count).map { parent.child(highest + it) }
}

/** Labels on more than one piece, as a hand edit could leave. */
fun Rack.duplicateLabels(): Set<PieceLabel> =
  pieces.groupBy { it.label }.filterValues { it.size > 1 }.keys

/** The pieces not removed, sorted by label. */
fun Rack.inRack(): List<StockPiece> = pieces.filter { it.removed == null }.sortedBy { it.label }

/** Per wood in label order, then for the whole rack; removed pieces don't count. */
fun Rack.totals(): RackTotals {
  val present = inRack()
  val byWood = present.groupBy { it.woodId }.map { (wood, ps) -> total(wood, ps) }
  return RackTotals(byWood, total(null, present))
}

/**
 * True when a piece of this size could come from [parent]: no dimension is bigger, since a cut
 * never adds wood. A rough grade counts as its nominal thickness, unless [stock] says how thick the
 * parent is.
 */
fun PieceSize.fitsIn(parent: PieceSize, stock: Length = parent.thicknessLength()): Boolean =
  thicknessLength() <= stock && width <= parent.width && length <= parent.length

private fun total(woodId: String?, pieces: List<StockPiece>): WoodTotal {
  val values = pieces.mapNotNull { p ->
    p.pricePerBoardFoot?.let { valueOf(p.size.boardFeet(), it) }
  }
  return WoodTotal(
    woodId,
    pieces.size,
    pieces.sumOf { it.size.boardFeet() },
    if (values.isEmpty()) null else values.sum(),
  )
}
