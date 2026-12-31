package com.gindin.graincraft.app.sync

import com.gindin.graincraft.app.sync.auth.Secret
import com.gindin.graincraft.app.sync.auth.SignInResult
import com.gindin.graincraft.app.testutil.FakeStorageHost
import com.gindin.graincraft.app.testutil.InMemoryState
import com.gindin.graincraft.app.testutil.OWNER
import com.gindin.graincraft.app.testutil.signedInAs
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val SHOP_HERE = """{"schemaVersion": 2, "kerf": 3000000}"""
private const val SHOP_THERE = """{"schemaVersion": 2, "kerf": 2000000}"""

/** One computer's storage, with syncs in virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
private class Computer(val scope: TestScope, val host: FakeStorageHost = FakeStorageHost()) {
  private var ids = 0
  val events = mutableListOf<SyncEvent>()
  val storage =
    Storage(host, { scope.currentTime }, { "w${ids++}".padStart(8, '0') }, scope.backgroundScope)

  init {
    scope.backgroundScope.launch { storage.syncing.events.collect { events += it } }
    storage.start()
    scope.runCurrent()
  }

  val state
    get() = storage.state.value

  val status
    get() = storage.syncing.progress.value.status

  fun signIn(result: SignInResult = signedInAs(OWNER)) {
    host.browser = CompletableDeferred(result)
    storage.connect()
    scope.runCurrent()
  }

  fun after(seconds: Long) {
    scope.advanceTimeBy(seconds * 1000)
    scope.runCurrent()
  }

  fun doing(action: Storage.() -> Unit) {
    storage.action()
    scope.runCurrent()
  }
}

class StorageConnectTest {
  @Test
  fun startsOnThisComputerOnlyAndAsksNobody() = runTest {
    val computer = Computer(this)
    computer.after(3600)
    assertEquals(StorageState(available = true, "Laptop"), computer.state)
    assertEquals(0, computer.host.signIns)
    assertEquals(emptyMap(), computer.host.remotes.toMap())
  }

  @Test
  fun anEmptyDriveGetsEverythingWithoutAQuestion() = runTest {
    val computer = Computer(this)
    computer.host.boardHere("a", "Walnut")
    computer.signIn()
    assertEquals(OWNER, computer.state.account)
    assertNull(computer.state.connecting)
    assertEquals(listOf("a"), computer.host.namesThere())
    assertIs<SyncStatus.UpToDate>(computer.status)
    assertEquals(StorageSettings(OWNER), computer.host.saved)
    assertEquals("refresh-$OWNER", computer.host.tokens.saved[OWNER]?.value)
  }

  @Test
  fun anEmptyComputerGetsEverythingWithoutAQuestion() = runTest {
    val computer = Computer(this)
    computer.host.boardThere("b", "Maple")
    computer.signIn()
    assertEquals(setOf(SyncPaths.design("b")), computer.host.files.files.keys)
  }

  @Test
  fun nothingIsKeptUntilTheOwnerAgreesToCombine() = runTest {
    val computer = Computer(this)
    computer.host.boardHere("a", "Walnut")
    computer.host.boardThere("b", "Maple")
    computer.signIn()
    val asking = assertIs<Connecting.Asking>(computer.state.connecting)
    assertEquals(1 to 1, asking.preview.boardsHere to asking.preview.boardsThere)
    assertNull(computer.state.account)
    assertEquals(StorageSettings(), computer.host.saved)
    assertTrue(computer.host.tokens.saved.isEmpty())
    assertEquals(listOf("b"), computer.host.namesThere())

    computer.doing { confirm(asking.preview.shopChoice) }
    assertEquals(listOf("a", "b"), computer.host.namesThere())
    assertEquals(OWNER, computer.state.account)
  }

  @Test
  fun sayingNoToCombiningLeavesEverythingAsItWas() = runTest {
    val computer = Computer(this)
    computer.host.boardHere("a", "Walnut")
    computer.host.boardThere("b", "Maple")
    computer.signIn()
    computer.doing { cancel() }
    computer.doing { confirm(ShopChoice.REMOTE) }
    assertEquals(StorageState(available = true, "Laptop"), computer.state)
    assertEquals(listOf("b"), computer.host.namesThere())
    assertTrue(computer.host.tokens.saved.isEmpty())
  }

  @Test
  fun shopSetupsThatDifferAreAskedAboutEvenWithoutBoards() = runTest {
    val computer = Computer(this)
    computer.host.files.files[SyncPaths.SHOP] = LocalFile(SHOP_HERE, 1)
    computer.host.remote().putByHand(SyncPaths.SHOP, SHOP_THERE)
    computer.signIn()
    val asking = assertIs<Connecting.Asking>(computer.state.connecting)
    assertEquals(listOf(listOf("kerf")), asking.preview.shopDifferences.map { it.path })
    computer.doing { confirm(ShopChoice.THIS_DEVICE) }
    assertTrue("3000000" in computer.host.remote().text(SyncPaths.SHOP).orEmpty())
    assertEquals(listOf(SHOP_THERE), computer.host.files.beside.values.toList())
  }

  @Test
  fun cancellingInTheBrowserGoesBack() = runTest {
    val computer = Computer(this)
    computer.doing { connect() }
    assertEquals(Connecting.SigningIn, computer.state.connecting)
    // A second click does not open a second page.
    computer.doing { connect() }
    assertEquals(1, computer.host.signIns)
    computer.doing { cancel() }
    computer.host.browser.complete(signedInAs(OWNER))
    runCurrent()
    assertEquals(StorageState(available = true, "Laptop"), computer.state)
    assertEquals(StorageSettings(), computer.host.saved)
  }

  @Test
  fun whatWentWrongIsSaidAndNothingIsKept() = runTest {
    val computer = Computer(this)
    fun why(result: SignInResult): ConnectFailure {
      computer.signIn(result)
      assertNull(computer.state.account)
      return assertIs<Connecting.Failed>(computer.state.connecting).why
    }
    assertEquals(ConnectFailure.REFUSED, why(SignInResult.Refused))
    assertEquals(ConnectFailure.TIMED_OUT, why(SignInResult.TimedOut))
    assertEquals(ConnectFailure.OFFLINE, why(SignInResult.Failed(RemoteProblem.OFFLINE)))
    // The sign-in works and reading the folder does not.
    computer.host.remote().apply { failAt = 1 }.problem = RemoteProblem.FULL
    assertEquals(ConnectFailure.FULL, why(signedInAs(OWNER)))
    assertTrue(computer.host.tokens.saved.isEmpty())
    computer.signIn()
    assertEquals(OWNER, computer.state.account)
  }
}

class StorageLeaveTest {
  @Test
  fun leavingDeletesNothingButTheSignInAndStopsSyncing() = runTest {
    val computer = Computer(this)
    computer.host.boardHere("a", "Walnut")
    computer.signIn()
    computer.doing { disconnect() }
    assertNull(computer.state.account)
    assertEquals(StorageSettings(), computer.host.saved)
    assertTrue(computer.host.tokens.saved.isEmpty())
    assertTrue(computer.host.claims.isEmpty())
    computer.host.boardHere("b", "Maple")
    computer.after(3600)
    assertEquals(listOf("a"), computer.host.namesThere())
    assertEquals(
      setOf("a", "b"),
      computer.host.files.files.keys.mapNotNull(SyncPaths::designId).toSet(),
    )
  }

  @Test
  fun comingBackToTheSameAccountGoesOnWithoutAQuestion() = runTest {
    val computer = Computer(this)
    computer.host.boardHere("a", "Walnut")
    computer.host.boardHere("b", "Maple")
    computer.signIn()
    computer.doing { disconnect() }
    // Deleted meanwhile, which a first connection would undo.
    val files = computer.host.files.files
    files[SyncPaths.trashed("b")] = checkNotNull(files.remove(SyncPaths.design("b")))
    computer.signIn()
    assertNull(computer.state.connecting)
    val there = computer.host.remote().files.keys
    assertEquals(setOf(SyncPaths.design("a"), SyncPaths.trashed("b")), there)
  }

  @Test
  fun anotherAccountIsAFirstConnectionAndForgetsTheOldSignIn() = runTest {
    val computer = Computer(this)
    computer.host.boardHere("a", "Walnut")
    computer.signIn()
    computer.host.boardThere("c", "Cherry", account = "other@example.com")
    computer.signIn(signedInAs("other@example.com"))
    assertIs<Connecting.Asking>(computer.state.connecting)
    // Until the owner agrees, the old account goes on.
    assertEquals(OWNER, computer.state.account)
    computer.doing { confirm(ShopChoice.REMOTE) }
    assertEquals("other@example.com", computer.state.account)
    assertEquals(setOf("other@example.com"), computer.host.tokens.saved.keys)
    assertEquals(listOf("a", "c"), computer.host.namesThere("other@example.com"))
    assertEquals(listOf("a"), computer.host.namesThere())
  }

  @Test
  fun aFailureOnTheWayToAnotherAccountLeavesTheOldOneSyncing() = runTest {
    val computer = Computer(this)
    computer.signIn()
    computer.host.states["other@example.com"] = InMemoryState().apply { savingFails = true }
    computer.signIn(signedInAs("other@example.com"))
    assertEquals(Connecting.Failed(ConnectFailure.LOCAL), computer.state.connecting)
    assertEquals(OWNER, computer.state.account)
    assertEquals(setOf(OWNER), computer.host.tokens.saved.keys)
    computer.host.boardHere("a", "Walnut")
    computer.doing { syncing.syncNow() }
    assertEquals(listOf("a"), computer.host.namesThere())
  }

  @Test
  fun aSignInThatEndedIsAskedForOnceAndTheSameAccountGoesOn() = runTest {
    val computer = Computer(this)
    computer.host.boardHere("a", "Walnut")
    computer.signIn()
    val remote = computer.host.remote()
    remote.problem = RemoteProblem.SIGN_IN
    remote.listMillis = 500
    repeat(3) {
      remote.failAt = 1
      computer.after(301)
      assertEquals(SyncStatus.SignInAgain, computer.status)
    }
    assertEquals(listOf<SyncEvent>(SyncEvent.Stopped(SyncStatus.SignInAgain)), computer.events)
    computer.host.tokens.saved[OWNER] = Secret("old")
    remote.listMillis = 0
    computer.signIn()
    assertIs<SyncStatus.UpToDate>(computer.status)
    assertEquals("refresh-$OWNER", computer.host.tokens.saved[OWNER]?.value)
  }

  @Test
  fun aMissingFolderIsUploadedAgainOnlyWhenTheOwnerSaysSo() = runTest {
    val computer = Computer(this)
    computer.host.boardHere("a", "Walnut")
    computer.signIn()
    computer.host.remote().apply { files.clear() }.folderExists = false
    computer.after(301)
    assertEquals(SyncStatus.FolderMissing, computer.status)
    assertEquals(listOf<SyncEvent>(SyncEvent.Stopped(SyncStatus.FolderMissing)), computer.events)
    computer.doing { syncing.uploadAgain() }
    assertEquals(listOf("a"), computer.host.namesThere())
    assertIs<SyncStatus.UpToDate>(computer.status)
  }
}

class StorageRunningTest {
  @Test
  fun theChoiceIsKeptForTheNextStart() = runTest {
    val host = FakeStorageHost()
    host.saved = StorageSettings(OWNER, "Workshop")
    host.states[OWNER] = InMemoryState().apply { state = SyncState(joined = true) }
    host.boardHere("a", "Walnut")
    val computer = Computer(this, host)
    assertEquals(OWNER to "Workshop", computer.state.account to computer.state.deviceName)
    assertEquals(listOf("a"), host.namesThere())
    assertEquals(0, host.signIns)
    assertEquals("Workshop", host.remote().list().files.single().device)
  }

  @Test
  fun aBuildWithoutRegistrationCanOnlyLeave() = runTest {
    val host = FakeStorageHost(registered = false)
    host.saved = StorageSettings(OWNER)
    val computer = Computer(this, host)
    assertFalse(computer.state.available)
    computer.doing { connect() }
    assertNull(computer.state.connecting)
    computer.doing { disconnect() }
    assertEquals(StorageSettings(), host.saved)
  }

  @Test
  fun theDeviceNameIsUsedAtOnceAndABlankOneIsTheComputers() = runTest {
    val computer = Computer(this)
    computer.signIn()
    computer.doing { rename(" Shed ") }
    assertEquals("Shed", computer.state.deviceName)
    assertEquals(StorageSettings(OWNER, "Shed"), computer.host.saved)
    computer.host.boardHere("a", "Walnut")
    computer.doing { syncing.syncNow() }
    assertEquals("Shed", computer.host.remote().list().files.single().device)
    computer.doing { rename("  ") }
    assertEquals("Laptop", computer.state.deviceName)
    assertEquals(StorageSettings(OWNER, null), computer.host.saved)
  }

  @Test
  fun anotherRunningCopySyncsInstead() = runTest {
    val host = FakeStorageHost().apply { claimable = false }
    val computer = Computer(this, host)
    host.boardHere("a", "Walnut")
    computer.signIn()
    assertTrue(computer.storage.syncing.progress.value.elsewhere)
    assertEquals(emptyList(), host.namesThere())
  }

  @Test
  fun closingSendsWhatIsWaiting() = runTest {
    val computer = Computer(this)
    computer.signIn()
    computer.host.boardHere("a", "Walnut")
    computer.host.files.saved.emit(Unit)
    computer.storage.syncing.finish()
    assertEquals(listOf("a"), computer.host.namesThere())
  }

  @Test
  fun twoRacksAreCombinedOnlyWhenTheOwnerAgrees() = runTest {
    val computer = Computer(this)
    fun rack(id: String) =
      """{"pieces":[{"id":"$id","label":{"code":"WAL","numbers":[1]},"woodId":"black-walnut",
        "thickness":{"type":"surfaced","thickness":1},"width":1,"length":1,"addedAtMillis":1}]}"""
    computer.host.files.files[SyncPaths.RACK] = LocalFile(rack("a"), 1)
    computer.host.remote().putByHand(SyncPaths.RACK, rack("b"))
    computer.signIn()
    val asking = assertIs<Connecting.Asking>(computer.state.connecting)
    assertEquals(RackPreview(1, 1, relabelled = 1), asking.preview.rack)
  }
}

/** The disk failing while where the data is kept changes. */
class StorageFailureTest {
  private val full = IOException("No space left on device")

  @Test
  fun aDeviceNameThatCannotBeSavedIsTold() = runTest {
    val computer = Computer(this)
    computer.signIn()
    computer.host.saveFailure = full
    computer.doing { rename("Shed") }
    assertEquals("Shed", computer.state.deviceName)
    assertEquals(
      listOf("Couldn't save this device's name: No space left on device."),
      computer.host.notices.pending.value,
    )
    // The next name is saved as usual.
    computer.host.saveFailure = null
    computer.doing { rename("Barn") }
    assertEquals(StorageSettings(OWNER, "Barn"), computer.host.saved)
  }

  @Test
  fun disconnectingThatCannotBeSavedLeavesTheAccountSyncing() = runTest {
    val computer = Computer(this)
    computer.signIn()
    computer.host.saveFailure = full
    computer.doing { disconnect() }
    assertEquals(
      listOf("Couldn't disconnect from Google Drive: No space left on device."),
      computer.host.notices.pending.value,
    )
    assertEquals(OWNER, computer.state.account)
    assertEquals(setOf(OWNER), computer.host.tokens.saved.keys)
    computer.host.boardHere("a", "Walnut")
    computer.doing { syncing.syncNow() }
    assertEquals(listOf("a"), computer.host.namesThere())

    computer.host.saveFailure = null
    computer.doing { disconnect() }
    assertNull(computer.state.account)
    assertEquals(StorageSettings(), computer.host.saved)
  }

  @Test
  fun uploadingAgainThatCannotStartIsTold() = runTest {
    val computer = Computer(this)
    computer.signIn()
    computer.host.states.getValue(OWNER).savingFails = true
    computer.doing { syncing.uploadAgain() }
    assertEquals(
      listOf("Couldn't upload your data again: No space left on device."),
      computer.host.notices.pending.value,
    )
  }
}
