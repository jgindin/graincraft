package com.jaygindin.graincraft.app.sync.auth

import com.jaygindin.graincraft.app.sync.RemoteException
import com.jaygindin.graincraft.app.sync.RemoteProblem
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLBuilder
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import kotlinx.io.IOException
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val AUTHORIZE = "https://accounts.google.com/o/oauth2/v2/auth"
private const val TOKEN = "https://oauth2.googleapis.com/token"
private const val ABOUT = "https://www.googleapis.com/drive/v3/about"

/** Access to the files GrainCraft made, and to no others. */
internal const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"

private const val MILLIS = 1000L

private val JSON = Json { ignoreUnknownKeys = true }

@Serializable
private class TokenResponse(
  @SerialName("access_token") val access: String,
  @SerialName("refresh_token") val refresh: String? = null,
  @SerialName("expires_in") val expiresInSeconds: Long,
  val scope: String = "",
)

@Serializable private class ErrorResponse(val error: String = "")

@Serializable private class AboutResponse(val user: User)

@Serializable private class User(val emailAddress: String)

/**
 * Google's side of signing in. Every call throws [RemoteException], which never carries what Google
 * answered.
 */
class GoogleAuth(
  private val http: HttpClient,
  private val client: OAuthClient,
  private val clock: () -> Long,
) {
  /** The page that asks the owner, and then sends the browser to [redirect] with [state]. */
  fun signInPage(redirect: String, state: String, challenge: String): String =
    URLBuilder(AUTHORIZE)
      .apply {
        parameters.append("client_id", client.id.value)
        parameters.append("redirect_uri", redirect)
        parameters.append("response_type", "code")
        parameters.append("scope", DRIVE_FILE_SCOPE)
        parameters.append("state", state)
        parameters.append("code_challenge", challenge)
        parameters.append("code_challenge_method", "S256")
      }
      .buildString()

  suspend fun account(access: Secret): String = accountOf(http, access)

  /** Null when the owner signed in without allowing the app to use its files. */
  suspend fun exchange(code: Secret, verifier: Secret, redirect: String): Tokens? {
    val response =
      askForTokens(
        "grant_type" to "authorization_code",
        "code" to code.value,
        "code_verifier" to verifier.value,
        "redirect_uri" to redirect,
      )
    return response.takeIf { DRIVE_FILE_SCOPE in it.scope.split(" ") }?.toTokens()
  }

  /** Throws [RemoteProblem.SIGN_IN] when Google no longer accepts [refresh]. */
  suspend fun refresh(refresh: Secret): Tokens =
    askForTokens("grant_type" to "refresh_token", "refresh_token" to refresh.value).toTokens()

  private suspend fun askForTokens(vararg fields: Pair<String, String>): TokenResponse = answering {
    val form = parameters {
      append("client_id", client.id.value)
      append("client_secret", client.secret.value)
      fields.forEach { (name, value) -> append(name, value) }
    }
    val response = http.submitForm(TOKEN, form)
    if (!response.status.isSuccess()) throw RemoteException(problemOf(response))
    decode(TokenResponse.serializer(), response)
  }

  private suspend fun problemOf(response: HttpResponse): RemoteProblem {
    val refused =
      response.status == HttpStatusCode.BadRequest &&
        decode(ErrorResponse.serializer(), response).error == "invalid_grant"
    return if (refused) RemoteProblem.SIGN_IN else RemoteProblem.OTHER
  }

  private suspend fun <T> decode(type: DeserializationStrategy<T>, response: HttpResponse): T =
    JSON.decodeFromString(type, response.bodyAsText())

  private fun TokenResponse.toTokens() =
    Tokens(Secret(access), refresh?.let(::Secret), clock() + expiresInSeconds * MILLIS)
}

/** The address of the account that [access] belongs to. */
internal suspend fun accountOf(http: HttpClient, access: Secret): String = answering {
  val response =
    http.get(ABOUT) {
      parameter("fields", "user(emailAddress)")
      bearerAuth(access.value)
    }
  if (!response.status.isSuccess()) throw RemoteException(RemoteProblem.OTHER)
  JSON.decodeFromString(AboutResponse.serializer(), response.bodyAsText()).user.emailAddress
}

/** Turns what a call can fail with into a [RemoteException] that says nothing of the answer. */
internal suspend fun <T> answering(call: suspend () -> T): T =
  try {
    call()
  } catch (_: IOException) {
    throw RemoteException(RemoteProblem.OFFLINE)
  } catch (_: SerializationException) {
    throw RemoteException(RemoteProblem.OTHER)
  }
