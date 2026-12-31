package com.gindin.graincraft.app.ui.editor

import com.gindin.graincraft.app.data.StoredDesign
import com.gindin.graincraft.app.data.WorkspaceStore
import com.gindin.graincraft.app.data.findDesign
import com.gindin.graincraft.app.data.loadDesign
import com.gindin.graincraft.app.sync.conflictCopy
import com.gindin.graincraft.app.sync.conflictCopyId
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.sync.sameBoard

/** What a sync did to the open design's file. */
internal sealed interface FileChange {
  /** Another device's version is in the file now. */
  data class Replaced(val design: BoardDesign) : FileChange

  /** Another device's version has the file, and the version in the editor became [copy]. */
  data class Moved(val copy: BoardDesign) : FileChange

  data object Deleted : FileChange
}

/** The open design's file, which a sync may change while the editor holds an older version. */
internal class EditorFile(
  opened: BoardDesign,
  private val store: WorkspaceStore,
  private val deviceName: String,
) {
  /** The version on disk that the editor's design was changed from. */
  private var known = opened

  /** What a sync has done to the file since the editor last saw it; null for nothing. */
  suspend fun change(): FileChange? {
    return when (val now = store.findDesign(known.id)) {
      null -> FileChange.Deleted
      // Damaged, not deleted: the design is still here, and its next save sets the file aside.
      is StoredDesign.Unreadable -> null
      is StoredDesign.Readable ->
        if (now.design.sameBoard(known)) null
        else movedCopy()?.let { FileChange.Moved(it) } ?: FileChange.Replaced(now.design)
    }
  }

  /** The board the sync made of [known], if it did. */
  private suspend fun movedCopy(): BoardDesign? = store.loadDesign(conflictCopyId(known))

  /** The editor shows [design] now. */
  fun accept(design: BoardDesign) {
    known = design
  }

  /**
   * Saves [design] and returns it as it was written: under an id and name of its own if another
   * device's version has the file.
   */
  suspend fun save(design: BoardDesign): BoardDesign {
    val written = if (store.saveDesign(design, basedOn = known)) design else saveCopy(design)
    known = written
    return written
  }

  private suspend fun saveCopy(design: BoardDesign): BoardDesign {
    val moved = movedCopy()
    val copy =
      if (moved == null) conflictCopy(design, deviceName)
      else
        design.copy(
          id = moved.id,
          name = if (design.name == known.name) moved.name else design.name,
        )
    store.saveDesign(copy)
    return copy
  }
}

internal fun changedElsewhere(name: String) = "“$name” now shows a change from another device"

internal fun deletedElsewhere(name: String) = "“$name” was deleted on another device"

internal fun nowEditingCopy(name: String, copy: String) =
  "“$name” was also changed on another device. You are now editing “$copy”."
