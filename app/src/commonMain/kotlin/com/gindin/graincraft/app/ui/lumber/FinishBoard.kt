package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.SharedRack
import com.gindin.graincraft.core.shop.ShopProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The dialogs that take a board in progress to its end: recording what came out of each piece, and
 * marking the board as built. They are about the board as it was started and the rack as it is now,
 * so neither waits for a plan.
 */
internal class FinishBoard(shared: SharedRack, private val profile: StateFlow<ShopProfile>) {
  val rack: StateFlow<RackLoad?> = shared.load
  private val cut = MutableStateFlow<CutToRecord?>(null)
  private val marked = MutableStateFlow<String?>(null)

  /** The piece whose cuts are being recorded, or null while that dialog is closed. */
  val recording: StateFlow<CutToRecord?> = cut.asStateFlow()

  /** The id of the board that is being marked as built, or null while that dialog is closed. */
  val marking: StateFlow<String?> = marked.asStateFlow()

  /** Asks what came out of a piece, if the board [buildId] holds it. */
  fun openRecord(buildId: String, pieceId: String) {
    val rack = (rack.value as? RackLoad.Ready)?.rack
    cut.value = rack?.cutToRecord(pieceId, profile.value)?.takeIf { it.buildId == buildId }
  }

  fun closeRecord() {
    cut.value = null
  }

  fun openMarkBuilt(buildId: String) {
    marked.value = buildId
  }

  fun closeMarkBuilt() {
    marked.value = null
  }
}
