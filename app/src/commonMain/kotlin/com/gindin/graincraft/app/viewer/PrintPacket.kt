package com.gindin.graincraft.app.viewer

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.gindin.graincraft.app.data.SharedRack
import com.gindin.graincraft.app.platform.PacketPrinter
import com.gindin.graincraft.app.platform.PrintResult
import com.gindin.graincraft.app.ui.lumber.PacketAction
import com.gindin.graincraft.app.ui.lumber.PacketWait
import kotlinx.coroutines.launch

/**
 * Print for [viewModel]'s board: its shop packet, with what [rack] gives of it, goes to [printer],
 * and a failure shows a "Couldn't print" snackbar on [snackbars] with the reason.
 */
@Composable
fun rememberPacketPrint(
  viewModel: BoardViewModel,
  rack: SharedRack,
  printer: PacketPrinter,
  snackbars: SnackbarHostState,
): PacketAction {
  val scope = rememberCoroutineScope()
  // A second press before the print screen is up would start another job.
  var printing by remember { mutableStateOf(false) }
  val wait = remember { PacketWait() }
  return remember(viewModel, rack, printer, snackbars) {
    PacketAction(wait) {
      if (!printing) {
        printing = true
        scope.launch {
          val result =
            try {
              wait.during { made ->
                viewModel.packet(rack)?.let {
                  made()
                  printer.print(it.name, it.html)
                }
              }
            } finally {
              printing = false
            }
          if (result is PrintResult.Failed) {
            snackbars.showSnackbar("Couldn't print: ${result.reason}")
          }
        }
      }
    }
  }
}
