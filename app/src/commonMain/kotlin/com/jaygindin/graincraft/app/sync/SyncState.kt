package com.jaygindin.graincraft.app.sync

import kotlinx.serialization.Serializable

// Longer than an upload can take from its check to its end.
private const val OVERWRITE_WINDOW_MILLIS = 2 * 60 * 1000L

/** A file's place and contents at one moment. */
@Serializable data class FileText(val path: String, val text: String)

/**
 * A write by this device that another device may still have overwritten without noticing.
 *
 * @param before what the write replaced, or null when there was no file.
 */
@Serializable data class OwnWrite(val id: String, val atMillis: Long, val before: FileText?)

/**
 * What this device and the provider both had after the last sync.
 *
 * @param history the write ids of that version, newest first; empty when the provider has none.
 * @param ownWrites this device's recent writes, newest first, until they are known to have lasted.
 */
@Serializable
data class Agreed(
  val file: FileText,
  val version: String,
  val history: List<String>,
  val ownWrites: List<OwnWrite> = emptyList(),
) {
  /** Forgets writes that a later listing still shows and that nobody can be about to overwrite. */
  fun settled(nowMillis: Long): Agreed =
    copy(ownWrites = ownWrites.filter { nowMillis - it.atMillis < OVERWRITE_WINDOW_MILLIS })

  /**
   * The contents this device's file and the changed [remote] both started from: the agreed ones,
   * unless this device's last writes are missing from [remote]'s history.
   *
   * @param remote the file as it is now, or null when it is gone.
   */
  fun commonBase(remote: RemoteFile?, remoteText: String?): FileText? {
    val newest = ownWrites.firstOrNull() ?: return file
    val history = remote?.history
    val lasted =
      when {
        remote == null -> false
        // Without a history, a file still in its place was replaced knowingly.
        history == null -> remote.path == file.path || remoteText == file.text
        else -> newest.id in history
      }
    val known = ownWrites.indexOfFirst { it.id in history.orEmpty() }
    return when {
      lasted -> file
      known > 0 -> ownWrites[known - 1].before
      else -> ownWrites.last().before
    }
  }
}

/** Which shop profile to keep when a device joins and both have one of their own. */
@Serializable
enum class ShopChoice {
  THIS_DEVICE,
  REMOTE,
}

/**
 * The engine's memory between syncs.
 *
 * @param joined false until the owner has confirmed how this device joins.
 * @param joining set until the first sync has finished.
 * @param agreed by design id or file name.
 */
@Serializable
data class SyncState(
  val joined: Boolean = false,
  val joining: ShopChoice? = null,
  val agreed: Map<String, Agreed> = emptyMap(),
)

/** Keeps the [SyncState] of one account on this device. */
interface SyncStateStore {
  /** The saved state, or a new one when there is none that can be read. */
  suspend fun load(): SyncState

  suspend fun save(state: SyncState)
}
