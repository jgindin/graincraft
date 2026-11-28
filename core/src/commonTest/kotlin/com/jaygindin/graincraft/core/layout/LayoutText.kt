package com.jaygindin.graincraft.core.layout

import kotlin.math.roundToLong

/**
 * A layout as text, one piece per line in order of its first corner, with every number a whole
 * nanometre (or a transform's whole linear entry), so it reads the same on every platform.
 */
internal fun BoardLayout.describe(): String = buildString {
  append("size ${size.length.nanometres} ${size.width.nanometres} ${size.thickness.nanometres}\n")
  val ordered =
    pieces.sortedWith(compareBy({ it.polygon[0].x.nanometres }, { it.polygon[0].y.nanometres }))
  for (p in ordered) {
    val t = p.transform
    val linear = listOf(t.a, t.b, t.c, t.d).joinToString(",") { it.roundToLong().toString() }
    append(p.polygon.joinToString(" ") { "${it.x.nanometres},${it.y.nanometres}" })
    append(" | ${p.speciesId} ${p.fibre} strip=${p.sourceStrip} seed=${p.seedIndex}")
    append(" lam=${p.laminationIndex} slice=${p.sliceIndex} ${p.role} wood=${p.woodRole}")
    append(" t=$linear,${t.tx.roundToLong()},${t.ty.roundToLong()} panel=${p.panelName}")
    append(" source=${p.sourceStripIndex} flipped=${p.flipped} shift=${p.shiftY.nanometres}\n")
  }
}
