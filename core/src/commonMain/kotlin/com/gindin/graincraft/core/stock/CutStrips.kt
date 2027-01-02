package com.gindin.graincraft.core.stock

/** A good strip there is, and how it was cut. */
private class CutStrip(val strip: StripNeed, val placed: PlacedStrip) {
  /** The ways a strip may lie are its size, so a cut that is one of them is of the same size. */
  fun serves(need: StripNeed) = strip.length == need.length && need.canLieAs(placed, strip.woodId)
}

/** The good strip by this id that came from the cut. None where a damaged file doesn't list it. */
private fun BuildCut.good(stripId: Int): CutStrip? {
  val strip = strips.find { it.id == stripId } ?: return null
  val placed = sections.placed.find { it.stripId == stripId && stripId !in spoiled }
  return placed?.let { CutStrip(strip, it) }
}

/**
 * Every strip cut for the board and not spoiled, by id, with the cut it is from. The board may not
 * want it now. Devices that were apart can each have cut a strip by one id. One that serves for the
 * board's own strip by that id counts first, then the earlier cut, or the one with the lower id.
 * The other strip is a spare that nothing matches.
 */
private fun BoardBuild.cutStrips(): Map<Int, BuildCut> {
  val wanted = strips.associateBy { it.id }
  return cuts
    .sortedWith(compareBy({ it.cutAtMillis }, { it.id }))
    .flatMap { cut ->
      cut.sections.placed.map { it.stripId }.filter { it !in cut.spoiled }.map { it to cut }
    }
    .groupBy({ it.first }, { it.second })
    .mapValues { (id, from) -> from.find { it.gave(wanted[id]) } ?: from.first() }
}

/**
 * Whether the cut's good strip by this id serves for the one the board needs. One whose size a
 * damaged file doesn't tell counts as well, because it was cut.
 */
private fun BuildCut.gave(need: StripNeed?): Boolean =
  need != null &&
    sections.placed.any { it.stripId == need.id && need.id !in spoiled } &&
    good(need.id)?.serves(need) != false

/**
 * The strips the board wants and has, by id, with the cut each is from. Two devices that planned
 * again while apart can have given one id to different strips, so a cut strip counts only if it
 * serves for the board's. One that doesn't is a good spare, which a later change may want.
 */
internal fun BoardBuild.heldStrips(): Map<Int, BuildCut> {
  val wanted = strips.associateBy { it.id }
  return cutStrips().filter { (id, cut) -> cut.gave(wanted[id]) }
}

/** The strips the board wants and has from [cut], by id. */
fun BoardBuild.held(cut: BuildCut): Set<Int> = heldStrips().filterValues { it == cut }.keys

private fun BoardBuild.benchStrips(): List<CutStrip> =
  cutStrips().mapNotNull { (id, cut) -> cut.good(id) }.sortedBy { it.strip.id }

/**
 * [strips] with the ids of the board's own where they are the same strip. A cut strip is wood in
 * hand, so those are matched first, also those the board didn't want until now. One serves for any
 * strip of its wood and size that may lie the way it was cut, whatever panel it is for. New ids are
 * above any the board has used.
 */
internal fun BoardBuild.numbered(strips: List<StripNeed>): List<StripNeed> {
  val ids = arrayOfNulls<Int>(strips.size)
  fun <T> match(own: List<T>, id: (T) -> Int, same: (T, StripNeed) -> Boolean) {
    val left = own.toMutableList()
    strips.forEachIndexed { i, strip ->
      val found = if (ids[i] == null) left.find { same(it, strip) } else null
      if (found != null) {
        ids[i] = id(found)
        left.remove(found)
      }
    }
  }
  val bench = benchStrips()
  match(bench, { it.strip.id }) { cut, new -> cut.serves(new) }
  // A strip by the number of a cut one that doesn't serve for it is another strip, and needs its
  // own number. Two devices that planned again while apart can leave it so.
  val benchIds = bench.map { it.strip.id }.toSet()
  val uncut = this.strips.distinctBy { it.id }.filter { it.id !in benchIds }
  match(uncut, { it.id }) { old, new -> old == new.copy(id = old.id) }
  val sections = pieces.values.flatMap { it.sections } + cuts.flatMap { it.sections }
  val used = (this.strips + cuts.flatMap { it.strips }).map { it.id }
  var next = ((used + sections.placed.map { it.stripId }).maxOrNull() ?: -1) + 1
  return strips.mapIndexed { i, strip -> strip.copy(id = ids[i] ?: next++) }
}
