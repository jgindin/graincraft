package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.sum

/**
 * A quick layout for the search to start from: [strips] in order, each where it wastes least. It is
 * good when there are too many layouts to try them all.
 */
internal fun greedyLayout(strips: List<StripNeed>, boards: List<Board>, kerf: Length): Layout {
  val filling = boards.map(::Filling)
  val unplaced = mutableListOf<StripNeed>()
  for (strip in strips) {
    val best = filling.flatMap { it.candidates(strip, kerf) }.minWithOrNull(leastWaste(strip, kerf))
    if (best == null) unplaced += strip else best.place(strip)
  }
  val cuts =
    filling
      .filter { it.sections.isNotEmpty() }
      .associate { f -> f.board to f.sections.map { PlanSection(it.length, it.strips) } }
  return Layout(cuts, unplaced)
}

/** A section being filled. */
private class Section(val length: Length) {
  val strips = mutableListOf<PlacedStrip>()
}

/** A piece being filled. */
private class Filling(val board: Board) {
  private val usable = board.usable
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
private class Candidate(val filling: Filling, val sectionIndex: Int, val way: Way) {
  val section: Section?
    get() = filling.sections.getOrNull(sectionIndex)

  fun place(strip: StripNeed) {
    val into = section ?: Section(strip.length).also { filling.sections += it }
    into.strips += PlacedStrip(strip.id, way.thickness, way.rip)
  }
}

/** Best first. Waste is seen from the end of the board; the strip's own area there is constant. */
private fun leastWaste(strip: StripNeed, kerf: Length): Comparator<Candidate> =
  compareBy(
    { Volume.of(it.filling.board.usable.thickness, it.way.rip + kerf, strip.length) },
    { it.section == null }, // a started section first
    { (it.section?.length ?: strip.length) - strip.length },
    { it.filling.board.usable.length },
    { it.filling.board.usable.width },
    { it.filling.board.piece.label },
    { it.filling.board.piece.id },
    { it.sectionIndex },
  )
