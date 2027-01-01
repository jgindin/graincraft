package com.gindin.graincraft.app.ui.editor

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.SharedRack
import com.gindin.graincraft.app.platform.ExternalBrowser
import com.gindin.graincraft.app.platform.FileDialogs
import com.gindin.graincraft.app.platform.SaveResult
import com.gindin.graincraft.app.ui.lumber.LumberPlanner
import com.gindin.graincraft.app.ui.lumber.PacketAction
import com.gindin.graincraft.app.ui.lumber.PacketWait
import com.gindin.graincraft.app.ui.lumber.packetLumber
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.packet.ShopPacketExporter
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Woods
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PACKET_EXTENSION = "html"

/**
 * Builds the shop packet for [compiled] on [compute] and lets the user save it, starting from
 * `<design name> - shop packet.html`. What [rack] gives of the board is planned with the rest, so
 * the packet never has another design's plan, and the packet waits while that takes: nobody should
 * print a plan that is about to change.
 *
 * @param made called once the packet is there, before the user is asked where to save it.
 */
suspend fun exportPacket(
  compiled: CompiledDesign,
  rack: RackLoad?,
  woods: Woods,
  profile: ShopProfile,
  formatter: UnitFormatter,
  dialogs: FileDialogs,
  compute: CoroutineDispatcher,
  planner: LumberPlanner,
  made: () -> Unit = {},
): SaveResult {
  val html =
    withContext(compute) {
      val lumber = planner.packetLumber(compiled, rack, profile, woods, formatter)
      ShopPacketExporter.html(compiled, woods, profile, formatter, lumber)
    }
  // The save dialog adds the extension itself.
  val name =
    ShopPacketExporter.defaultFileName(compiled.design.name).removeSuffix(".$PACKET_EXTENSION")
  made()
  return dialogs.saveFile(name, PACKET_EXTENSION, html)
}

/**
 * Export packet for [viewModel]'s design: the save dialog, then a "Packet saved" snackbar on
 * [snackbars] whose "Open in browser" shows the file, from which the user prints it, or a "Couldn't
 * save" snackbar with the reason.
 */
@Composable
internal fun rememberPacketExport(
  viewModel: EditorViewModel,
  rack: SharedRack,
  dialogs: FileDialogs,
  browser: ExternalBrowser,
  snackbars: SnackbarHostState,
): PacketAction {
  val scope = rememberCoroutineScope()
  // A second press while the save dialog is up would open another one.
  var exporting by remember { mutableStateOf(false) }
  val wait = remember { PacketWait() }
  return remember(viewModel, rack, dialogs, browser, snackbars) {
    PacketAction(wait) {
      if (!exporting) {
        exporting = true
        scope.launch {
          val saved =
            try {
              wait.during { made -> viewModel.exportPacket(rack, dialogs, made) }
            } finally {
              exporting = false
            }
          when (saved) {
            is SaveResult.Saved -> {
              val result =
                snackbars.showSnackbar(
                  "Packet saved",
                  actionLabel = "Open in browser",
                  duration = SnackbarDuration.Long,
                )
              if (result == SnackbarResult.ActionPerformed) browser.openFile(saved.path)
            }
            is SaveResult.Failed -> snackbars.showSnackbar("Couldn't save: ${saved.reason}")
            SaveResult.Cancelled -> Unit
          }
        }
      }
    }
  }
}

/**
 * Saves the shop packet of the design as it is now, waiting for it to compile if it has just
 * changed, built with the woods, profile and units the editor follows and the lumber in [rack], for
 * which it waits too. A design that cannot be built saves nothing, as if cancelled.
 */
suspend fun EditorViewModel.exportPacket(
  rack: SharedRack,
  dialogs: FileDialogs,
  made: () -> Unit = {},
): SaveResult {
  rack.loaded()
  compiledVersion.first { it == contentVersion.value }
  val current = state.value
  val compiled = (current.compile as? CompileResult.Ok)?.compiled ?: return SaveResult.Cancelled
  return exportPacket(
    compiled,
    rack.load.value,
    current.woods,
    shopProfile.value,
    formatter.value,
    dialogs,
    compileDispatcher,
    lumberPlanner,
    made,
  )
}
