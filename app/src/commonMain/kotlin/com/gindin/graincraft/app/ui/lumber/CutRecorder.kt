package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.SharedRack
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.recordCuts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Recording what came out of a piece that a board holds, for the view model of any screen that
 * asks.
 */
internal class CutRecorder(
  private val shared: SharedRack,
  private val profile: StateFlow<ShopProfile>,
) {
  /** The rack that is saved to, and not one a screen has worked out, which can be behind it. */
  val rack: StateFlow<RackLoad?> = shared.load
  private val shown = MutableStateFlow<CutToRecord?>(null)

  /** The piece whose cuts are being recorded, or null while the dialog is closed. */
  val recording: StateFlow<CutToRecord?> = shown.asStateFlow()

  /**
   * Asks what came out of a piece, as its board's plan has it.
   *
   * @param buildId the board that is to hold it, or null for whichever does.
   * @return false when none does, and then nothing is asked.
   */
  fun open(pieceId: String, buildId: String? = null): Boolean {
    val cut = (rack.value as? RackLoad.Ready)?.rack?.cutToRecord(pieceId, profile.value)
    shown.value = cut?.takeIf { buildId == null || it.buildId == buildId }
    return shown.value != null
  }

  fun close() {
    shown.value = null
  }

  /**
   * Records what [cut]'s form says, and closes the dialog.
   *
   * @param labels those the dialog shows, which the owner pencils on the wood.
   * @return false when [cut] isn't what is being asked, its board no longer holds the piece as it
   *   was, or the pieces would get other labels. Nothing is recorded then.
   */
  fun save(cut: CutToRecord, labels: CutLabels): Boolean {
    if (shown.value !== cut) return false
    val cuts = cut.form.recorded()
    val saved = shared.update {
      require(cut.standsIn(it)) { "the piece or its claim has changed" }
      require(cut.labelsIn(it) == labels) { "the labels have moved on" }
      it.recordCuts(cut.buildId, cut.piece.id, cuts, shared::newId, shared.now())
    }
    if (saved) close()
    return saved
  }
}
