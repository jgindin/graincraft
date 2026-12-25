package com.jaygindin.graincraft.app.data

import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

/** Tries to claim the folder it is given; exits with 0 if it could and 3 if it could not. */
internal object ClaimProcess {
  @JvmStatic
  fun main(args: Array<String>) {
    Runtime.getRuntime().halt(if (claimFolder(java.nio.file.Path.of(args[0])) != null) 0 else 3)
  }
}

class FolderClaimTest : StoreTestBase() {
  private fun claimInAnotherProcess(): Int {
    val java = ProcessHandle.current().info().command().get()
    val classes = System.getProperty("java.class.path")
    val folder = root.resolve("sync").toString()
    val process =
      ProcessBuilder(java, "-cp", classes, ClaimProcess::class.java.name, folder)
        .redirectErrorStream(true)
        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
        .start()
    check(process.waitFor(30, TimeUnit.SECONDS))
    return process.exitValue()
  }

  @Test
  fun anotherRunningCopyCannotClaimTheFolder() =
    runBlocking<Unit> {
      val claim = assertNotNull(store.claimSync())
      assertEquals(3, claimInAnotherProcess())
      claim.release()
      // The other process ended without releasing it, as in a crash.
      assertEquals(0, claimInAnotherProcess())
      assertNotNull(store.claimSync()).release()
    }

  @Test
  fun oneProcessClaimsItOnceAtATime() =
    runBlocking<Unit> {
      val claim = assertNotNull(store.claimSync())
      assertNull(store.claimSync())
      claim.release()
      assertNotNull(store.claimSync()).release()
      assertEquals(emptySet(), store.synced.snapshot().keys)
    }
}
