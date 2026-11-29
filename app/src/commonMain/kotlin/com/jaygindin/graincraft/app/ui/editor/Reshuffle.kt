package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.patterns.SplitMix64

/**
 * Draws a chaotic board's strips again with a new seed, as one undo step. The seed comes from the
 * clock mixed with the old seed, so two reshuffles in the same millisecond still differ. Another
 * pattern has no seed, so nothing happens.
 */
fun EditorViewModel.reshuffle() {
  edit { design ->
    val pattern = design.pattern as? PatternSpec.Chaotic ?: return@edit design
    design.copy(pattern = pattern.copy(seed = SplitMix64(nowMillis xor pattern.seed).nextLong()))
  }
}
