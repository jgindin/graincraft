package com.gindin.graincraft.app.ui.lumber

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.wood.Woods

/** The dialog that is open of those that start a board, record its cuts and mark it as built. */
@Composable
internal fun BoardDialogs(board: BoardLumber, woods: Woods) {
  StartBoardDialog(board, woods)
  val load by board.finishing.rack.collectAsState()
  val recording by board.finishing.recorder.recording.collectAsState()
  val marking by board.finishing.marking.collectAsState()
  val rack = (load as? RackLoad.Ready)?.rack
  val built = marking
  // A piece is recorded from the other dialog too, which shows again after that.
  if (recording != null) RecordCuts(board.finishing.recorder)
  else if (built != null) MarkBuilt(built, rack, board)
}

/** Closed once the board is built or stopped, here or on another device. */
@Composable
private fun MarkBuilt(buildId: String, rack: Rack?, board: BoardLumber) {
  val build = rack?.builds?.find { it.id == buildId && it.inProgress }
  if (rack == null || build == null) {
    LaunchedEffect(buildId) { board.finishing.closeMarkBuilt() }
    return
  }
  val shown by board.state.collectAsState()
  MarkBuiltDialog(
    shown?.compiled?.design?.name ?: build.designName,
    build,
    rack,
    onRecord = { board.finishing.recorder.open(it, buildId) },
    onRelease = board::release,
    onMark = { board.markBuilt() },
    onDismiss = board.finishing::closeMarkBuilt,
  )
}
