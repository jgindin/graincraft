package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.core.design.GrainMode

/** A segment of a grain picker: its grain, label and tag suffix, as in `grain-face`. */
internal class GrainSegment(val mode: GrainMode, val label: String, val tag: String)

/** The grain pickers' segments, in order: the long-grain boards first, then end grain. */
internal val GRAIN_SEGMENTS =
  listOf(
    GrainSegment(GrainMode.EDGE_GRAIN, "Edge", "edge"),
    GrainSegment(GrainMode.FACE_GRAIN, "Face", "face"),
    GrainSegment(GrainMode.END_GRAIN, "End", "end"),
  )
