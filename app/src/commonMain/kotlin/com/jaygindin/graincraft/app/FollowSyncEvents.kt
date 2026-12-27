package com.jaygindin.graincraft.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.jaygindin.graincraft.app.sync.SyncEvent
import com.jaygindin.graincraft.app.ui.settings.HostDevice
import com.jaygindin.graincraft.app.ui.settings.syncNotice
import com.jaygindin.graincraft.core.units.UnitFormatter

/** True for what the open board's editor says by itself. */
internal fun AppController.tells(event: SyncEvent): Boolean {
  val open = openEditor?.state?.value?.design?.id
  return event is SyncEvent.CopyKept && (open == event.originalId || open == event.copyId)
}

/**
 * Tells the owner what syncs decided.
 *
 * @param shownElsewhere true for what a screen tells by itself, as the editor does of its board.
 */
@Composable
internal fun FollowSyncEvents(
  graph: AppGraph,
  device: HostDevice,
  formatter: () -> UnitFormatter,
  woodName: (String) -> String?,
  shownElsewhere: (SyncEvent) -> Boolean = { false },
) {
  LaunchedEffect(graph.storage) {
    graph.storage.syncing.events.collect { event ->
      if (!shownElsewhere(event)) {
        val here = graph.storage.state.value.deviceName
        val text = syncNotice(event, here, device.word, formatter(), woodName)
        graph.store.notices.add(text)
      }
    }
  }
}
