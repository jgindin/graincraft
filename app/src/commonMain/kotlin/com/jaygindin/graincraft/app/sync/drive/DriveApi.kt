package com.jaygindin.graincraft.app.sync.drive

import com.jaygindin.graincraft.app.sync.RemoteException
import com.jaygindin.graincraft.app.sync.RemoteProblem
import com.jaygindin.graincraft.app.sync.auth.AccessTokens
import com.jaygindin.graincraft.app.sync.auth.answering
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

private const val FILES = "https://www.googleapis.com/drive/v3/files"
private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
private const val ITEM_FIELDS =
  "id,name,mimeType,parents,createdTime,modifiedTime,md5Checksum,trashed,appProperties"
private const val PAGE_SIZE = 1000
private const val MAX_RETRIES = 3
private const val JITTER_MILLIS = 1000

internal const val FOLDER_TYPE = "application/vnd.google-apps.folder"

/** A file or folder as Drive describes it. */
@Serializable
internal data class DriveItem(
  val id: String,
  val name: String,
  val mimeType: String = "",
  val parents: List<String> = emptyList(),
  val createdTime: String = "",
  val modifiedTime: String = "",
  val md5Checksum: String = "",
  val trashed: Boolean = false,
  val appProperties: Map<String, String> = emptyMap(),
) {
  val isFolder: Boolean
    get() = mimeType == FOLDER_TYPE
}

@Serializable private class DrivePage(val files: List<DriveItem>, val nextPageToken: String? = null)

@Serializable
private class DriveFailure(val error: Details) {
  @Serializable class Details(val errors: List<Reason> = emptyList())

  @Serializable class Reason(val reason: String = "")
}

/** Moves an item from one folder to another. */
internal class Move(val from: String, val to: String)

/**
 * The calls to Google Drive this app makes. Each throws [RemoteException] when it cannot be done,
 * and waits and tries again when Drive is only busy.
 */
internal class DriveApi(private val http: HttpClient, private val tokens: AccessTokens) {
  private val json = Json { ignoreUnknownKeys = true }

  /** Every item that matches [query] in Drive's search language. */
  suspend fun list(query: String): List<DriveItem> {
    val items = mutableListOf<DriveItem>()
    var page: String? = null
    do {
      val response =
        call(HttpMethod.Get, FILES) {
          parameter("q", query)
          parameter("pageSize", PAGE_SIZE)
          parameter("fields", "nextPageToken,files($ITEM_FIELDS)")
          page?.let { parameter("pageToken", it) }
        } ?: throw RemoteException(RemoteProblem.OTHER)
      val answer = decode<DrivePage>(response)
      items += answer.files
      page = answer.nextPageToken
    } while (page != null)
    return items
  }

  /** Null when there is no such item. */
  suspend fun get(id: String): DriveItem? =
    call(HttpMethod.Get, "$FILES/$id") { parameter("fields", ITEM_FIELDS) }?.let { decode(it) }

  suspend fun download(id: String): String? =
    call(HttpMethod.Get, "$FILES/$id") { parameter("alt", "media") }
      ?.let {
        answering { it.readRawBytes().decodeToString() }
      }

  /** Null when the folder to put it in is gone. Without [text], [about] describes a folder. */
  suspend fun create(about: JsonObject, text: String?): DriveItem? =
    send(HttpMethod.Post, "", about, text) {}

  /** Changes what [about] mentions, and the contents if there is [text]. Null when it is gone. */
  suspend fun update(
    id: String,
    about: JsonObject,
    text: String? = null,
    move: Move? = null,
  ): DriveItem? =
    send(HttpMethod.Patch, "/$id", about, text) {
      move?.let {
        parameter("addParents", it.to)
        parameter("removeParents", it.from)
      }
    }

  private suspend fun send(
    method: HttpMethod,
    path: String,
    about: JsonObject,
    text: String?,
    more: HttpRequestBuilder.() -> Unit,
  ): DriveItem? =
    call(method, (if (text == null) FILES else UPLOAD) + path) {
        parameter("fields", ITEM_FIELDS)
        more()
        if (text == null) {
          contentType(ContentType.Application.Json)
          setBody(about.toString())
        } else {
          parameter("uploadType", "multipart")
          setBoth(about, text)
        }
      }
      ?.let { decode(it) }

  /** Null when Drive says that the item does not exist. */
  private suspend fun call(
    method: HttpMethod,
    url: String,
    fill: HttpRequestBuilder.() -> Unit,
  ): HttpResponse? {
    var response = authorized(method, url, fill)
    var tries = 0
    while (!response.status.isSuccess() && response.status != HttpStatusCode.NotFound) {
      val failure = failureOf(response, changes = method != HttpMethod.Get)
      if (!failure.passes || tries == MAX_RETRIES) throw RemoteException(failure.problem)
      delay(backoff(tries++))
      response = authorized(method, url, fill)
    }
    return response.takeIf { it.status.isSuccess() }
  }

  private suspend fun authorized(
    method: HttpMethod,
    url: String,
    fill: HttpRequestBuilder.() -> Unit,
  ): HttpResponse {
    suspend fun ask(token: String) = answering {
      http.request(url) {
        this.method = method
        fill()
        bearerAuth(token)
      }
    }
    val token = tokens.current()
    val response = ask(token.value)
    return if (response.status == HttpStatusCode.Unauthorized) ask(tokens.insteadOf(token).value)
    else response
  }

  private suspend fun failureOf(response: HttpResponse, changes: Boolean): Failure {
    val reasons =
      if (response.status == HttpStatusCode.Forbidden)
        decode<DriveFailure>(response).error.errors.map { it.reason }
      else emptyList()
    return when {
      response.status == HttpStatusCode.Unauthorized || "insufficientPermissions" in reasons ->
        Failure(RemoteProblem.SIGN_IN)
      "storageQuotaExceeded" in reasons -> Failure(RemoteProblem.FULL)
      response.status == HttpStatusCode.TooManyRequests || reasons.any { it in BUSY } ->
        Failure(RemoteProblem.OTHER, passes = true)
      // Drive may have made the change before it failed, so only the next sync can tell.
      else -> Failure(RemoteProblem.OTHER, passes = !changes && response.isServerError)
    }
  }

  private suspend inline fun <reified T> decode(response: HttpResponse): T = answering {
    json.decodeFromString<T>(response.bodyAsText())
  }
}

private class Failure(val problem: RemoteProblem, val passes: Boolean = false)

private val BUSY = setOf("rateLimitExceeded", "userRateLimitExceeded")

private val HttpResponse.isServerError: Boolean
  get() = status.value >= HttpStatusCode.InternalServerError.value

private fun backoff(tries: Int): Duration =
  (1 shl tries).seconds + Random.nextInt(JITTER_MILLIS).milliseconds

/**
 * The description and the contents in one request, so that no device ever sees one without both.
 */
@OptIn(ExperimentalUuidApi::class)
private fun HttpRequestBuilder.setBoth(about: JsonObject, text: String) {
  val boundary = Uuid.random().toHexString()
  contentType(ContentType("multipart", "related").withParameter("boundary", boundary))
  setBody(
    listOf(
        "--$boundary",
        "Content-Type: application/json; charset=UTF-8",
        "",
        about.toString(),
        "--$boundary",
        "Content-Type: application/json",
        "",
        text,
        "--$boundary--",
      )
      .joinToString("\r\n")
      .encodeToByteArray(),
  )
}
