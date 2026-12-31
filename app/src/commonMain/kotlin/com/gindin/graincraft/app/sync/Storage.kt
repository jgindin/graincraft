package com.gindin.graincraft.app.sync

import com.gindin.graincraft.app.sync.auth.SignInResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.IOException

/** How far connecting to Google Drive has come. */
sealed interface Connecting {
  /** The owner is signing in in their browser. */
  data object SigningIn : Connecting

  data object Reading : Connecting

  /** Both sides have something, so the owner is asked first. */
  data class Asking(val preview: JoinPreview) : Connecting

  data class Failed(val why: ConnectFailure) : Connecting
}

enum class ConnectFailure {
  REFUSED,
  TIMED_OUT,
  OFFLINE,
  FULL,
  LOCAL,
  OTHER,
}

/**
 * @param available false when this build is not registered with Google.
 * @param account the account this device syncs with, or null for this computer only.
 * @param enteredName what the owner typed as this device's name, or null when they never did.
 * @param signInInFile true when the sign-in is in a file, for want of a password store.
 */
data class StorageState(
  val available: Boolean,
  val computerName: String,
  val account: String? = null,
  val enteredName: String? = null,
  val connecting: Connecting? = null,
  val signInInFile: Boolean = false,
) {
  /** Names this device's version of a board that another device changed too. */
  val deviceName: String
    get() = enteredName?.trim().orEmpty().ifEmpty { computerName }
}

/**
 * Where this device's data is kept: on this computer only, or in Google Drive as well.
 *
 * @param newId a fresh random id for a write.
 * @param scope runs syncs until the app exits; off the main thread.
 */
class Storage(
  private val host: StorageHost,
  clock: () -> Long,
  newId: () -> String,
  private val scope: CoroutineScope,
) {
  private val mutableState =
    MutableStateFlow(StorageState(host.provider != null, host.computerName))
  val state: StateFlow<StorageState> = mutableState.asStateFlow()

  val syncing = Syncing(host, SyncDevice({ state.value.deviceName }, clock, newId), scope)

  // Connecting and leaving change the same files, so they never overlap.
  private val changing = Mutex()
  private var attempt: Job? = null
  private var signedIn: SignInResult.SignedIn? = null

  /** Goes on with the storage chosen earlier. */
  fun start() {
    scope.launch {
      changing.withLock {
        val saved = host.load()
        mutableState.update { it.copy(account = saved.account, enteredName = saved.deviceName) }
        val provider = host.provider
        if (saved.account != null && provider != null) {
          syncing.start(syncing.engine(provider, saved.account, latest = null))
          val inFile = host.tokens.isInFile(saved.account)
          mutableState.update { it.copy(signInInFile = inFile) }
        }
      }
    }
  }

  /** Signs in and connects, or signs in again. Nothing is kept until the folder has been read. */
  fun connect() {
    val provider = host.provider
    if (provider == null || attempt?.isActive == true) return
    signedIn = null
    show(Connecting.SigningIn)
    attempt = scope.launch {
      when (val result = provider.signIn.signIn()) {
        is SignInResult.SignedIn -> orSayWhy { look(provider, result) }
        SignInResult.Refused -> show(Connecting.Failed(ConnectFailure.REFUSED))
        SignInResult.TimedOut -> show(Connecting.Failed(ConnectFailure.TIMED_OUT))
        is SignInResult.Failed -> show(Connecting.Failed(failureOf(result.problem)))
      }
    }
  }

  private fun show(connecting: Connecting?) = mutableState.update {
    it.copy(connecting = connecting)
  }

  private suspend fun look(provider: CloudProvider, result: SignInResult.SignedIn) {
    show(Connecting.Reading)
    if (host.states(result.account).load().joined) return accept(provider, result, shop = null)
    val preview = syncing.engine(provider, result.account, result.tokens).previewJoin()
    val rack = preview.rack
    val both =
      (preview.boardsHere > 0 && preview.boardsThere > 0) || (rack.here > 0 && rack.there > 0)
    if (both || preview.shopDifferences.isNotEmpty()) {
      signedIn = result
      show(Connecting.Asking(preview))
    } else {
      accept(provider, result, preview.shopChoice)
    }
  }

  /** The owner's yes to [Connecting.Asking]. */
  fun confirm(shop: ShopChoice) {
    val result = signedIn ?: return
    val provider = host.provider ?: return
    signedIn = null
    show(Connecting.Reading)
    attempt = scope.launch { orSayWhy { accept(provider, result, shop) } }
  }

  /** Gives up connecting; whatever was connected before stays so. */
  fun cancel() {
    attempt?.cancel()
    signedIn = null
    show(null)
  }

  /** @param shop how to join, or null when this device has joined this account before. */
  private suspend fun accept(
    provider: CloudProvider,
    result: SignInResult.SignedIn,
    shop: ShopChoice?,
  ) {
    // Stopping halfway would leave a sign-in that nothing uses.
    withContext(NonCancellable) {
      changing.withLock {
        val account = result.account
        val engine = syncing.engine(provider, account, result.tokens)
        // What can fail comes first, so a failure leaves the earlier account syncing.
        if (shop != null) engine.join(shop)
        result.refresh?.let { host.tokens.save(account, it) }
        host.save(StorageSettings(account, state.value.enteredName))
        syncing.stop()
        val old = state.value.account
        if (old != null && old != account) host.tokens.clear(old)
        val inFile = host.tokens.isInFile(account)
        mutableState.update {
          it.copy(account = account, connecting = null, signInInFile = inFile)
        }
        syncing.start(engine)
      }
    }
  }

  private suspend fun orSayWhy(action: suspend () -> Unit) {
    val why =
      try {
        action()
        null
      } catch (e: RemoteException) {
        failureOf(e.problem)
      } catch (_: LocalFilesException) {
        ConnectFailure.LOCAL
      } catch (_: IOException) {
        ConnectFailure.LOCAL
      }
    why?.let { show(Connecting.Failed(it)) }
  }

  /** Keeps data on this computer only. Nothing is deleted, here or in Google Drive. */
  fun disconnect() {
    cancel()
    scope.launch {
      changing.withLock {
        val account = state.value.account ?: return@withLock
        // Saved first, so a failure leaves the account syncing, as the card says it is.
        host.notices.attempt("disconnect from Google Drive") {
          host.save(StorageSettings(account = null, state.value.enteredName))
        } ?: return@withLock
        syncing.stop()
        mutableState.update { it.copy(account = null, signInInFile = false) }
        host.notices.attempt("remove the saved sign-in") { host.tokens.clear(account) }
      }
    }
  }

  fun rename(name: String) {
    mutableState.update { it.copy(enteredName = name) }
    scope.launch {
      changing.withLock {
        val now = state.value
        host.notices.attempt("save this device's name") {
          host.save(StorageSettings(now.account, now.enteredName?.trim()?.ifEmpty { null }))
        }
      }
    }
  }
}

private fun failureOf(problem: RemoteProblem): ConnectFailure =
  when (problem) {
    RemoteProblem.OFFLINE -> ConnectFailure.OFFLINE
    RemoteProblem.FULL -> ConnectFailure.FULL
    RemoteProblem.SIGN_IN -> ConnectFailure.REFUSED
    RemoteProblem.OTHER -> ConnectFailure.OTHER
  }
