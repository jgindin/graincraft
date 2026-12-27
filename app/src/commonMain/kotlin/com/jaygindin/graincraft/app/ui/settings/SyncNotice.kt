package com.jaygindin.graincraft.app.ui.settings

import com.jaygindin.graincraft.app.sync.SyncEvent
import com.jaygindin.graincraft.app.sync.SyncPaths
import com.jaygindin.graincraft.app.sync.SyncStatus
import com.jaygindin.graincraft.app.ui.rack.relabelText
import com.jaygindin.graincraft.core.stock.StockPiece
import com.jaygindin.graincraft.core.units.UnitFormatter

private const val NAMED = 3

/**
 * One sentence or two for the owner about something a sync did.
 *
 * @param here this device's name.
 * @param device from [HostDevice.word].
 * @param woodName the name of the custom wood with an id.
 */
internal fun syncNotice(
  event: SyncEvent,
  here: String,
  device: String,
  formatter: UnitFormatter,
  woodName: (String) -> String?,
): String =
  when (event) {
    is SyncEvent.CopyKept ->
      "“${event.copyName.substringBeforeLast(" (from ")}” was also changed on another device. " +
        "This device's version is now “${event.copyName}”."
    is SyncEvent.FieldsChosen -> choiceNotice(event, here, formatter, woodName)
    is SyncEvent.Relabelled -> relabelNotice(event.pieces)
    is SyncEvent.Stopped ->
      when (event.status) {
        SyncStatus.StorageFull -> "Google Drive is full, so your changes stay on this $device."
        SyncStatus.FolderMissing ->
          "Your GrainCraft Studio folder is missing from Google Drive. Open Settings to choose " +
            "what to do."
        else -> "Sign in to Google Drive again in Settings to keep syncing."
      }
  }

private fun relabelNotice(pieces: List<StockPiece>): String {
  val boards = if (pieces.size == 1) "this board" else "these boards"
  return "Relabel $boards: ${firstFew(pieces.map { it.relabelText() })}."
}

private fun firstFew(names: List<String>): String {
  val more = names.size - NAMED
  return names.take(NAMED).joinToString() + if (more > 0) " and $more more" else ""
}

private fun choiceNotice(
  event: SyncEvent.FieldsChosen,
  here: String,
  formatter: UnitFormatter,
  woodName: (String) -> String?,
): String {
  val there = event.device ?: "another device"
  val only = event.choices.singleOrNull()
  if (only != null && event.path !in setOf(SyncPaths.WOODS, SyncPaths.RACK)) {
    val (newer, older) = if (event.keptHere) here to there else there to here
    val (kept, dropped) = fieldValues(only, formatter)
    return "${fieldLabel(only.path)} is now $kept, changed on $newer. " +
      "${older.replaceFirstChar(Char::uppercase)} had $dropped."
  }
  val shown = firstFew(namesOf(event.path, event.choices, woodName))
  return "Changed on both $here and $there: $shown. The newer changes were kept."
}
