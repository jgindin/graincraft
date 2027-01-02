package com.gindin.graincraft.core.sync

import com.gindin.graincraft.core.design.WorkspaceJson
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.WoodCodes
import com.gindin.graincraft.core.stock.handedOut
import kotlinx.serialization.json.jsonObject

/** One device's rack, and when it was last changed there. */
data class RackSide(val rack: Rack, val changedAtMillis: Long)

/**
 * @param choices the fields both sides had changed; each path is the piece's id and the field.
 * @param relabelled the pieces that got a label neither side had for them.
 */
data class CombinedRack(
  val rack: Rack,
  val choices: List<FieldChoice>,
  val relabelled: List<StockPiece>,
)

/**
 * Combines two racks that started from [base], piece by piece and then field by field, and then
 * their boards, as [combineBuilds] and [settled] say. No piece is ever dropped. Of two pieces with
 * one label the piece added first keeps it, and the other gets a label never handed out on either
 * side and remembers the one pencilled on it. The result does not depend on which side is [a].
 */
fun combineRacks(base: Rack?, a: RackSide, b: RackSide): CombinedRack {
  val combined =
    combineItems(
      base?.let(::itemsOf).orEmpty(),
      ItemsSide(itemsOf(a.rack), a.changedAtMillis),
      ItemsSide(itemsOf(b.rack), b.changedAtMillis),
      inUse = listOfNotNull(base, a.rack, b.rack).flatMap { it.pieces }.map { it.id }.toSet(),
    )
  val mine = a.rack.pieces.associateBy { it.id }
  val theirs = b.rack.pieces.associateBy { it.id }
  val before = base?.pieces.orEmpty().associateBy { it.id }
  val twoCuts =
    mine.keys
      .mapNotNull { id -> TwoCuts.of(before[id], mine[id], theirs[id]) }
      .associateBy { it.id }
  val pieces =
    combined.items.map {
      val piece = WorkspaceJson.json.decodeFromJsonElement(StockPiece.serializer(), it)
      val latest = piece.withLatest(mine[piece.id], theirs[piece.id])
      twoCuts[piece.id]?.combine(latest) ?: latest
    }
  val codes = combineCodes(a.rack, b.rack)
  val labels = Labeller(a.rack.handedOut() + b.rack.handedOut()).label(pieces, codes)
  // In one order on every device, however the pieces came together.
  val labelled = pieces.sortedWith(OLDEST_FIRST).map { it.withLabel(labels.getValue(it.id)) }
  val earlier =
    (a.rack.pieces + b.rack.pieces).groupBy({ it.id }, { it.label }).mapValues { it.value.toSet() }
  return CombinedRack(
    Rack(labelled, codes, combineBuilds(base, a, b)).settled(),
    combined.choices
      .filter { it.path.last() !in TOLD_BY_THE_PIECE }
      .mapNotNull { choice ->
        val cuts = twoCuts[choice.path.first()]
        if (cuts == null) choice else cuts.correct(choice)
      },
    labelled.filter { it.label !in earlier[it.id].orEmpty() },
  )
}

/** A new label is told by the relabelled pieces, and a second cut by the piece's own warning. */
private val TOLD_BY_THE_PIECE = setOf("label", "relabelFrom", "cutAtMillis", "checkLeftovers")

/**
 * The pieces with what is pencilled on each always in `relabelFrom`. As a field of its own it is
 * combined apart from the label, so one device can give a new label while another is told that the
 * board carries the old one.
 */
private fun itemsOf(rack: Rack) =
  rack.pieces.map {
    WorkspaceJson.json
      .encodeToJsonElement(StockPiece.serializer(), it.copy(relabelFrom = it.pencilled))
      .jsonObject
  }

/**
 * Takes the later label and the later pencil mark of the two. A piece's labels only ever go up, so
 * no older copy can bring back one that is gone, however little is known of what both started from.
 */
private fun StockPiece.withLatest(mine: StockPiece?, theirs: StockPiece?): StockPiece {
  if (mine == null || theirs == null) return this
  fun later(a: PieceLabel, b: PieceLabel, merged: PieceLabel) =
    if (a.code == b.code) maxOf(a, b) else merged
  return copy(
    label = later(mine.label, theirs.label, label),
    relabelFrom = later(mine.pencilled, theirs.pencilled, pencilled),
  )
}

private val StockPiece.pencilled: PieceLabel
  get() = relabelFrom ?: label

private fun StockPiece.withLabel(new: PieceLabel) =
  copy(label = new, relabelFrom = pencilled.takeIf { it != new })

private val OLDEST_FIRST = compareBy<StockPiece>({ it.addedAtMillis }, { it.id })

/**
 * The custom woods' codes, each on one wood only. A code belongs to the wood whose first piece is
 * older, and a wood with two codes keeps the one on its older piece. A code on no piece gives way.
 */
private fun combineCodes(a: Rack, b: Rack): Map<String, String> {
  val pieces = (a.pieces + b.pieces).sortedWith(OLDEST_FIRST)
  val order = pieces.withIndex().reversed().associate { (i, piece) -> piece.woodId to i }
  val woods =
    (a.codes.keys + b.codes.keys).sortedWith(compareBy({ order[it] ?: pieces.size }, { it }))
  val known = (a.handedOut() + b.handedOut()).map { it.code } + a.codes.values + b.codes.values
  val result = mutableMapOf<String, String>()
  for (wood in woods) {
    val candidates = setOfNotNull(a.codes[wood], b.codes[wood])
    val first = pieces.firstOrNull { it.woodId == wood && it.label.code in candidates }?.label?.code
    val code = first ?: candidates.min()
    result[wood] =
      if (code in result.values) WoodCodes.propose(code, (known + result.values).toSet()) else code
  }
  return result.toList().sortedBy { it.first }.toMap()
}

/** Gives every piece a label of its own. [known] are the labels handed out so far. */
private class Labeller(known: List<PieceLabel>) {
  // By a label without its last number, the highest last number under it.
  private val highest = mutableMapOf<PieceLabel, Int>()
  private val result = mutableMapOf<String, PieceLabel>()
  private val given = mutableSetOf<PieceLabel>()

  init {
    known.forEach(::note)
  }

  private fun note(label: PieceLabel) {
    val under = label.withoutLast()
    highest[under] = maxOf(highest[under] ?: 0, label.numbers.lastOrNull() ?: 0)
  }

  /** The labels by piece id: parents first, because a child's label starts with its parent's. */
  fun label(pieces: List<StockPiece>, codes: Map<String, String>): Map<String, PieceLabel> {
    val ids = pieces.map { it.id }.toSet()
    val children = pieces.groupBy { it.parentId }
    var level = pieces.filter { it.parentId !in ids }
    while (level.isNotEmpty()) {
      give(level) { it.ownLabel(codes) }
      level = level.flatMap { children[it.id].orEmpty() }
    }
    // Pieces that name each other as parents, as only a hand edit can leave them.
    give(pieces.filter { it.id !in result }) { it.ownLabel(codes) }
    return result
  }

  private fun StockPiece.ownLabel(codes: Map<String, String>): PieceLabel {
    val parent = parentId?.let { result[it] }
    val last = label.numbers.lastOrNull()
    return if (parent != null && last != null) parent.child(last)
    else label.copy(code = codes[woodId] ?: label.code)
  }

  private fun give(pieces: List<StockPiece>, wanted: (StockPiece) -> PieceLabel) {
    val labels = pieces.associateWith(wanted)
    labels.values.forEach(::note)
    for ((piece, label) in labels.toList().sortedWith(compareBy(OLDEST_FIRST) { it.first })) {
      result[piece.id] = if (given.add(label)) label else next(label).also(given::add)
    }
  }

  private fun next(label: PieceLabel): PieceLabel {
    val under = label.withoutLast()
    return under.child((highest[under] ?: 0) + 1).also(::note)
  }
}

private fun PieceLabel.withoutLast() = copy(numbers = numbers.dropLast(1))
