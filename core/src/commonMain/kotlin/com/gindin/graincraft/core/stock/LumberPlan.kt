package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.fabrication.CutPart
import com.gindin.graincraft.core.fabrication.PartFromPieces
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.sum
import kotlinx.serialization.Serializable

/** A strip's place in a section: it is planed to `thickness` and ripped `rip` wide. */
@Serializable data class PlacedStrip(val stripId: Int, val thickness: Length, val rip: Length)

/** A crosscut length of a piece, planed once and then ripped into its strips. */
@Serializable
data class PlanSection(val length: Length, val strips: List<PlacedStrip>) {
  /** The thickest strip: thinner ones are planed again after ripping. */
  val planedTo: Length
    get() = strips.maxOf { it.thickness }

  /**
   * What the section is planed to once crosscut from a piece of [pieceThickness]; null when the
   * piece is that thick already. The piece's cutting steps and the build guide both read this and
   * [planedAfterRipping], so that they ask for the same planing.
   */
  fun planedBeforeRipping(pieceThickness: PieceThickness): Length? = planedTo.takeIf {
    pieceThickness !is PieceThickness.Surfaced || pieceThickness.thickness > it
  }

  /** What [strip] is planed to once ripped; null when it is as thick as the section. */
  fun planedAfterRipping(strip: PlacedStrip): Length? = strip.thickness.takeIf { it < planedTo }
}

/** A piece and the sections to crosscut from it, in order; `cut` once that is done. */
data class PlannedPiece(
  val piece: StockPiece,
  val sections: List<PlanSection>,
  val cut: Boolean = false,
) {
  /**
   * For each section, whether it is crosscut from the piece: one that takes all that the sections
   * before it and their kerfs leave is that long already. The piece's cutting steps and the build
   * guide both read this, so that they ask for the same crosscuts.
   */
  internal fun crosscuts(kerf: Length): List<Boolean> {
    var remaining = piece.size.length
    return sections.map { section ->
      (section.length < remaining).also { remaining -= section.length + kerf }
    }
  }
}

/** Which strips come from which pieces: pieces in label order, unplaced strips in id order. */
data class LumberPlan(
  val strips: List<StripNeed>,
  val pieces: List<PlannedPiece>,
  val unplaced: List<StripNeed>,
)

/**
 * Matches strips to the pieces of their wood, the longest strips first, each where it wastes least.
 * Every piece given is offered, so the caller leaves out removed and claimed ones. A placed strip
 * fits; an unplaced one might still fit with a cleverer layout.
 */
fun planLumber(
  strips: List<StripNeed>,
  pieces: List<StockPiece>,
  profile: ShopProfile,
): LumberPlan {
  val boards = pieces.map { Board(it, it.size.usable(profile)) }.groupBy { it.piece.woodId }
  val unplaced = mutableListOf<StripNeed>()
  val longestFirst =
    compareByDescending<StripNeed> { it.length }
      .thenByDescending { it.width.nanometres * it.height.nanometres }
      .thenBy { it.id }
  for (strip in strips.sortedWith(longestFirst)) {
    val best =
      boards[strip.woodId]
        .orEmpty()
        .flatMap { it.candidates(strip, profile.kerf) }
        .minWithOrNull(leastWaste(strip, profile.kerf))
    if (best == null) unplaced += strip else best.place(strip)
  }
  val planned =
    boards.values
      .flatten()
      .filter { it.sections.isNotEmpty() }
      .sortedWith(compareBy<Board> { it.piece.label }.thenBy { it.piece.id })
      .map { board ->
        PlannedPiece(board.piece, board.sections.map { PlanSection(it.length, it.strips) })
      }
  return LumberPlan(strips, planned, unplaced.sortedBy { it.id })
}

/** A section being filled. */
private class Section(val length: Length) {
  val strips = mutableListOf<PlacedStrip>()
}

/** A piece being filled. */
private class Board(val piece: StockPiece, val usable: UsableSize) {
  val sections = mutableListOf<Section>()

  /** Every section, started or new, and way round in which the strip fits this piece. */
  fun candidates(strip: StripNeed, kerf: Length): List<Candidate> =
    strip
      .ways()
      .filter { it.thickness <= usable.thickness }
      .flatMap { way ->
        val started =
          sections.indices
            .filter { holds(sections[it], strip.length, way.rip, kerf) }
            .map {
              Candidate(this, it, way)
            }
        if (roomForSection(strip.length, way.rip, kerf)) {
          started + Candidate(this, sections.size, way)
        } else started
      }

  private fun holds(section: Section, length: Length, rip: Length, kerf: Length): Boolean {
    val across = section.strips.map { it.rip }.sum() + kerf * section.strips.size + rip
    return length <= section.length && across <= usable.width
  }

  private fun roomForSection(length: Length, rip: Length, kerf: Length): Boolean {
    val along = sections.map { it.length }.sum() + kerf * sections.size + length
    return along <= usable.length && rip <= usable.width
  }
}

/** One place a strip could go; `sectionIndex` one past the last starts a new section. */
private class Candidate(val board: Board, val sectionIndex: Int, val way: Way) {
  val section: Section?
    get() = board.sections.getOrNull(sectionIndex)

  fun place(strip: StripNeed) {
    val into = section ?: Section(strip.length).also { board.sections += it }
    into.strips += PlacedStrip(strip.id, way.thickness, way.rip)
  }
}

/** Best first. Waste is seen from the end of the board; the strip's own area there is constant. */
private fun leastWaste(strip: StripNeed, kerf: Length): Comparator<Candidate> =
  compareBy(
    { it.board.usable.thickness.nanometres * (it.way.rip + kerf).nanometres },
    { it.section == null }, // a started section first
    { (it.section?.length ?: strip.length) - strip.length },
    { it.board.usable.length },
    { it.board.usable.width },
    { it.board.piece.label },
    { it.board.piece.id },
    { it.sectionIndex },
  )

/** What the plan's pieces give of each of [parts], the cut list it was made for. */
fun LumberPlan.fromPieces(parts: List<CutPart>): List<PartFromPieces> =
  stripIdsOf(parts).map { ids ->
    val used = pieces.filter { piece ->
      piece.sections.any { section -> section.strips.any { it.stripId in ids } }
    }
    PartFromPieces(used.map { it.piece.label.toString() }, unplaced.any { it.id in ids })
  }
