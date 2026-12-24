package com.jaygindin.graincraft.core.stock

import kotlinx.serialization.Serializable

/** A pencil label: a wood code and a number path, written `WAL 14.1`. */
@Serializable data class PieceLabel(val code: String, val numbers: List<Int>)
