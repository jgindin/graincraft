package com.jaygindin.graincraft.app.data

import com.jaygindin.graincraft.app.sync.SyncClaim
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE

/**
 * Claims [folder] for this process, or returns null when another has it. The system drops the claim
 * of a process that ends in any way, so a crash never leaves the folder claimed.
 */
internal fun claimFolder(folder: Path): SyncClaim? {
  Files.createDirectories(folder)
  val channel = FileChannel.open(folder.resolve("lock"), CREATE, WRITE)
  val lock = tryLock(channel)
  if (lock == null) channel.close()
  return lock?.let { SyncClaim { channel.close() } }
}

private fun tryLock(channel: FileChannel): FileLock? =
  try {
    channel.tryLock()
  } catch (_: OverlappingFileLockException) {
    // This process has it already.
    null
  } catch (_: IOException) {
    // A drive without locks cannot say who else is syncing, so nobody does.
    null
  }
