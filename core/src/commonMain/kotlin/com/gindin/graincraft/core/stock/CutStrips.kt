package com.gindin.graincraft.core.stock

/**
 * Every strip cut for the board and not spoiled, by id, with the cut it is from. The board may not
 * want it now. Devices that were apart can each have cut a strip by one id. The earlier cut counts
 * then, or the one with the lower id, and the other strip is a spare that nothing matches.
 */
internal fun BoardBuild.cutStrips(): Map<Int, BuildCut> =
  cuts
    // The last of two entries for a strip counts, so the cut that holds it comes last.
    .sortedWith(compareBy<BuildCut>({ it.cutAtMillis }, { it.id }).reversed())
    .flatMap { cut ->
      cut.sections.placed.filter { it.stripId !in cut.spoiled }.map { it.stripId to cut }
    }
    .toMap()

/** The strips the board wants and has from [cut], by id. */
fun BoardBuild.held(cut: BuildCut): Set<Int> {
  val wanted = strips.map { it.id }.toSet()
  return cutStrips().filter { (id, from) -> from == cut && id in wanted }.keys
}

/** A good strip there is, and how it was cut. */
private class CutStrip(val strip: StripNeed, val lay: Way) {
  /** The ways a strip may lie are its size, so a cut that is one of them is of the same size. */
  fun serves(need: StripNeed) =
    strip.woodId == need.woodId && strip.length == need.length && lay in need.ways()
}

private fun BoardBuild.benchStrips(): List<CutStrip> =
  cutStrips()
    .mapNotNull { (id, cut) ->
      val lay = cut.sections.placed.first { it.stripId == id }.let { Way(it.thickness, it.rip) }
      cut.strips.find { it.id == id }?.let { CutStrip(it, lay) }
    }
    .sortedBy { it.strip.id }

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
