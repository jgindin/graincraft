package com.gindin.graincraft.core.guide

/** One thing to do to a piece; [parts] are lines under [text] naming what it is done to. */
data class CuttingStep(val text: String, val parts: List<String> = emptyList())
