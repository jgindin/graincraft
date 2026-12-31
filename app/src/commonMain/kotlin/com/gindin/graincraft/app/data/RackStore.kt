package com.gindin.graincraft.app.data

import com.gindin.graincraft.core.stock.Rack
import kotlinx.coroutines.flow.StateFlow

/**
 * What loading the rack found. A newer or unreadable rack locks the Lumber screen instead of
 * starting an empty one, because an empty rack would hand out labels already pencilled on boards.
 */
sealed interface RackLoad {
  data class Ready(val rack: Rack) : RackLoad

  /** Saved by a newer version of the app: never written, renamed or set aside. */
  data object Newer : RackLoad

  /** Not a rack the app can read; it stays where it is until the owner starts a new rack. */
  data class Unreadable(val fileName: String) : RackLoad
}

/** Where the rack is kept. Part of [WorkspaceStore]; a separate interface to keep each small. */
interface RackStore {
  /**
   * What the user should know about the files: one that could not be read and was kept aside, or a
   * change that could not be saved.
   */
  val notices: StoreNotices

  /** Counts the changes made to the files by a sync, so that open screens know to look again. */
  val outsideChanges: StateFlow<Int>

  /** The rack; an empty one when there is no rack file yet. */
  suspend fun loadRack(): RackLoad

  /**
   * Writes the rack atomically. If the file has changed since [basedOn], both changes are combined.
   *
   * @return what was written.
   * @throws IllegalStateException if the rack file on disk is newer or unreadable.
   */
  suspend fun saveRack(rack: Rack, basedOn: Rack? = null): Rack

  /**
   * Sets an unreadable rack file aside so a new rack can begin.
   *
   * @return the name the old file was kept under.
   * @throws IllegalStateException if the rack file is not unreadable.
   */
  suspend fun startNewRack(): String
}
