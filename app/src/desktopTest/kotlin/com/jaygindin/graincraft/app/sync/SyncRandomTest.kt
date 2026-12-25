package com.jaygindin.graincraft.app.sync

import com.jaygindin.graincraft.app.sync.drive.FakeDrive
import com.jaygindin.graincraft.app.testutil.InMemoryRemote
import com.jaygindin.graincraft.app.testutil.TestDevice
import com.jaygindin.graincraft.app.testutil.TestProvider
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Long random mixes of edits, deletions, failures and overlapping syncs on three devices. */
class SyncRandomTest {
  private var now = 0L
  private var nextName = 0

  /** The board names whose latest version nobody has edited or purged since. */
  private val wanted = mutableSetOf<String>()

  private fun name(board: String) = board.substringBefore(" (")

  private fun boardAt(device: TestDevice, path: String): String =
    Regex("""name": "([^"]+)""").find(device.files.files.getValue(path).text)!!.groupValues[1]

  private fun edit(device: TestDevice, random: Random) {
    val ids =
      device.files.files.keys.filter(SyncPaths::isLiveDesign).mapNotNull(SyncPaths::designId)
    val id = if (ids.isEmpty() || random.nextInt(4) == 0) "n${nextName}" else ids.random(random)
    if (id in ids) wanted -= name(boardAt(device, SyncPaths.design(id)))
    val board = "Board${nextName++}"
    wanted += board
    device.save(id, board)
  }

  private fun act(device: TestDevice, random: Random) {
    val paths = device.files.files.keys.filter { SyncPaths.designId(it) != null }
    val path = paths.randomOrNull(random)
    val id = path?.let(SyncPaths::designId)
    when (random.nextInt(6)) {
      0 -> if (id != null && SyncPaths.isLiveDesign(path)) device.trash(id)
      1 -> if (id != null && !SyncPaths.isLiveDesign(path)) device.restore(id)
      else -> edit(device, random)
    }
  }

  private suspend fun mix(seed: Int, remote: TestProvider) {
    val random = Random(seed)
    val devices =
      listOf("Laptop", "Phone", "Tablet").map { TestDevice(it, remote.connect()) { now } }
    wanted.clear()
    devices.forEach { it.join() }
    repeat(200) {
      now += random.nextLong(1, 60_000)
      val device = devices.random(random)
      act(device, random)
      if (random.nextInt(3) == 0) {
        if (random.nextInt(4) == 0) remote.failAt = random.nextInt(1, 8)
        val other = devices.filter { it != device }.random(random)
        if (random.nextInt(3) == 0) remote.inTheGap = { other.sync() }
        device.sync()
        remote.failAt = null
        remote.inTheGap = null
      }
    }
    repeat(4) {
      now += 600_000
      devices.forEach { it.sync() }
    }
    val label = "seed $seed, ${remote::class.simpleName}"
    assertEquals(1, devices.map { it.boards to it.trashed }.toSet().size, "devices differ: $label")
    val left = (devices[0].boards + devices[0].trashed).map(::name).toSet()
    assertTrue(left.containsAll(wanted), "lost ${wanted - left}: $label")
  }

  @Test
  fun everyMixEndsWithTheSameBoardsAndNoneMissing() = runTest {
    for (seed in 1..60) for (mode in listOf(false, true)) mix(seed, InMemoryRemote(mode))
  }

  @Test
  fun everyMixThroughGoogleDriveDoesToo() = runTest {
    for (seed in 101..130) mix(seed, FakeDrive { now })
  }
}
