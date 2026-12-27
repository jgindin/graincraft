package com.jaygindin.graincraft.app.sync

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationRequest.Prompt
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.jaygindin.graincraft.app.sync.auth.AccountGrants
import com.jaygindin.graincraft.app.sync.auth.DRIVE_FILE_SCOPE
import com.jaygindin.graincraft.app.sync.auth.Secret
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val GOOGLE_ACCOUNT = "com.google"

/**
 * Google Play services' sign-in. It knows the app by its package name and signing key, so the app
 * holds no client id, and it keeps the accounts, so the app holds no lasting sign-in either.
 */
class GooglePlayGrants(context: Context) : AccountGrants {
  private val client = Identity.getAuthorizationClient(context.applicationContext)

  // Both are used on the main thread only.
  private var screen: ActivityResultLauncher<IntentSenderRequest>? = null
  private var asking: CompletableDeferred<Intent?>? = null

  /** Shows Google's page over [activity]. Call it from every `onCreate`, before it returns. */
  fun askOver(activity: ComponentActivity) {
    // An activity built again, as when the device is turned, gets the answer its forerunner
    // awaited.
    val launcher =
      activity.registerForActivityResult(StartIntentSenderForResult()) {
        asking?.complete(it.data)
      }
    screen = launcher
    activity.lifecycle.addObserver(
      object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) {
          if (screen === launcher) screen = null
        }
      },
    )
  }

  override suspend fun ask(): Secret? = orWhatWentWrong {
    // Without the prompt Google silently takes the account it was given last time.
    val result = client.authorize(request().setPrompt(Prompt.SELECT_ACCOUNT).build()).await()
    val page = result.pendingIntent
    if (page == null) allowed(result) else answerTo(page)?.let(::allowed)
  }

  private suspend fun answerTo(page: PendingIntent): AuthorizationResult? =
    withContext(Dispatchers.Main) {
      val launcher = screen ?: throw RemoteException(RemoteProblem.OTHER)
      val answer = CompletableDeferred<Intent?>()
      asking = answer
      launcher.launch(IntentSenderRequest.Builder(page).build())
      answer.await()?.let(client::getAuthorizationResultFromIntent)
    }

  override suspend fun quietly(account: String): Secret? = orWhatWentWrong {
    val request = request().setAccount(Account(account, GOOGLE_ACCOUNT)).build()
    client.authorize(request).await().takeUnless { it.hasResolution() }?.let(::allowed)
  }

  override suspend fun forget(token: Secret) {
    orWhatWentWrong {
      client.clearToken(ClearTokenRequest.builder().setToken(token.value).build()).await()
    }
  }

  private fun request() =
    AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))

  /** Null when the owner signed in without allowing the app to use its files. */
  private fun allowed(result: AuthorizationResult): Secret? =
    result.accessToken?.takeIf { DRIVE_FILE_SCOPE in result.grantedScopes }?.let(::Secret)

  /** Null when the owner said no or has to be asked. Nothing Google said is passed on. */
  private suspend fun <T> orWhatWentWrong(call: suspend () -> T?): T? =
    try {
      call()
    } catch (e: ApiException) {
      when (e.statusCode) {
        CommonStatusCodes.CANCELED,
        CommonStatusCodes.SIGN_IN_REQUIRED,
        CommonStatusCodes.INVALID_ACCOUNT,
        CommonStatusCodes.RESOLUTION_REQUIRED -> null
        CommonStatusCodes.NETWORK_ERROR,
        CommonStatusCodes.TIMEOUT -> throw RemoteException(RemoteProblem.OFFLINE)
        else -> throw RemoteException(RemoteProblem.OTHER)
      }
    }
}
