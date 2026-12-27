package com.jaygindin.graincraft.app.ui.settings

import com.jaygindin.graincraft.app.sync.ConnectFailure
import com.jaygindin.graincraft.app.sync.FileHealth
import com.jaygindin.graincraft.app.sync.FileProblem
import com.jaygindin.graincraft.app.sync.SyncProgress
import com.jaygindin.graincraft.app.sync.SyncStatus

private const val MINUTE = 60_000L
private const val HOUR = 60

/**
 * How syncing stands, in a few words.
 *
 * @param device from [HostDevice.word].
 */
internal fun statusText(progress: SyncProgress, nowMillis: Long, device: String): String =
  if (progress.elsewhere) "Another open GrainCraft Studio is syncing"
  else
    when (val status = progress.status) {
      SyncStatus.Idle,
      SyncStatus.Syncing -> "Syncing"
      is SyncStatus.UpToDate -> "Up to date, ${ago(nowMillis - status.atMillis)}"
      SyncStatus.Waiting -> "Waiting for a connection"
      SyncStatus.SignInAgain -> "Sign in again"
      SyncStatus.StorageFull -> "Google Drive is full"
      SyncStatus.FolderMissing -> "Your GrainCraft Studio folder is missing from Google Drive"
      SyncStatus.LocalFailure -> "Couldn't read or save the files on this $device"
    }

private fun ago(millis: Long): String {
  val minutes = millis / MINUTE
  return when {
    minutes < 1 -> "just now"
    minutes < HOUR -> count(minutes, "minute")
    else -> count(minutes / HOUR, "hour")
  }
}

private fun count(n: Long, unit: String) = "$n $unit${if (n == 1L) "" else "s"} ago"

/** What to say about the files a sync left alone, one line each. */
internal fun problemTexts(problems: List<FileProblem>): List<String> {
  val (newer, damaged) = problems.partition { it.health == FileHealth.NEWER }
  return newer.map { "Update GrainCraft Studio to sync your ${fileLabel(it.path)}" }.distinct() +
    damaged.map { "Not synced because it can't be read: ${it.path}" }.distinct()
}

internal fun failureText(why: ConnectFailure, device: String): String =
  when (why) {
    ConnectFailure.REFUSED ->
      "Not connected. GrainCraft Studio needs your permission to keep its files in Google Drive."
    ConnectFailure.TIMED_OUT -> "Not connected. Signing in wasn't finished in five minutes."
    ConnectFailure.OFFLINE -> "Not connected. Google Drive can't be reached."
    ConnectFailure.FULL -> "Not connected. Google Drive is full."
    ConnectFailure.LOCAL -> "Not connected. Couldn't read or save the files on this $device."
    ConnectFailure.OTHER -> "Not connected. Google Drive didn't answer as expected."
  }
