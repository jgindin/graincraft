package com.jaygindin.graincraft.app.sync.drive

import com.jaygindin.graincraft.app.sync.auth.FakeGoogle
import com.jaygindin.graincraft.app.sync.auth.FakeTokenStore
import com.jaygindin.graincraft.app.sync.auth.RefreshedTokens
import com.jaygindin.graincraft.app.sync.auth.Secret
import com.jaygindin.graincraft.app.testutil.TestProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import java.io.IOException
import java.security.MessageDigest
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** An answer that is not a success, as Drive words it. */
class Refusal(val status: Int, val reason: String = "")

/** The files and folders in one person's Drive, and what that person can do with them by hand. */
class DriveContents(private val clock: () -> Long) {
  internal val items = linkedMapOf<String, DriveItem>()
  private val texts = mutableMapOf<String, String>()
  private var made = 0

  /** Everything inside a folder in the trash is in the trash too. */
  private fun seen(item: DriveItem): DriveItem =
    item.copy(
      trashed = item.trashed || item.parents.any { p -> items[p]?.let(::seen)?.trashed == true },
    )

  internal fun item(id: String): DriveItem? = items[id]?.let(::seen)

  fun text(id: String): String? = texts[id].takeIf { id in items }

  internal fun all(): List<DriveItem> = items.values.map(::seen).filter { !it.trashed }

  /** Null when [parents] are not there. */
  internal fun create(about: JsonObject, text: String?): DriveItem? {
    val parents = about["parents"]?.jsonArray?.map { it.jsonPrimitive.content }
    val new = DriveItem("item${++made}", "Untitled", createdTime = time(), modifiedTime = time())
    return if (parents.orEmpty().any { it !in items }) null
    else put(new.with(about).copy(parents = parents ?: listOf("drive")), text)
  }

  private fun time() = Instant.ofEpochMilli(clock()).toString()

  internal fun put(item: DriveItem, text: String? = null): DriveItem {
    text?.let { texts[item.id] = it }
    val now = item.copy(md5Checksum = text?.let(::md5) ?: item.md5Checksum)
    items[item.id] = now
    return now
  }

  internal fun named(name: String): List<DriveItem> = all().filter { it.name == name }

  fun textOf(name: String): String? = named(name).singleOrNull()?.let { texts[it.id] }

  fun replaceByHand(name: String, text: String) {
    put(named(name).single().copy(modifiedTime = time()), text)
  }

  fun trashByHand(name: String) {
    named(name).forEach { put(items.getValue(it.id).copy(trashed = true)) }
  }
}

private fun md5(text: String) =
  MessageDigest.getInstance("MD5").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

/** This item with what [about] mentions; a property that is null is removed. */
private fun DriveItem.with(about: JsonObject): DriveItem {
  fun said(name: String) = about[name]?.jsonPrimitive?.content
  val given = about["appProperties"]?.jsonObject.orEmpty()
  val properties =
    given.filterValues { it !is JsonNull }.mapValues { it.value.jsonPrimitive.content }
  check(properties.all { (name, value) -> (name + value).toByteArray().size <= 124 })
  return copy(
    name = said("name") ?: name,
    mimeType = said("mimeType") ?: mimeType,
    trashed = said("trashed")?.toBoolean() ?: trashed,
    modifiedTime = said("modifiedTime") ?: modifiedTime,
    appProperties = appProperties - given.keys + properties,
  )
}

/** Google Drive's documented behaviour, as far as this app uses it, in memory. */
class FakeDrive(private val clock: () -> Long) : TestProvider {
  val contents = DriveContents(clock)

  override var failAt: Int? = null
  override var inTheGap: (suspend () -> Unit)? = null

  /** The answers to the next requests, in order; a null lets that request through. */
  val refusals = ArrayDeque<Refusal?>()

  /** Access tokens that have stopped working. */
  val expired = mutableSetOf<String>()

  /** Each request as its method and path, and what the uploads said about their files. */
  val requests = mutableListOf<String>()
  val uploads = mutableListOf<String>()
  var pageSize = 1000

  private val google = FakeGoogle(clock)

  private val http =
    HttpClient(MockEngine) {
      engine {
        dispatcher = Dispatchers.Unconfined
        addHandler { request ->
          requests += "${request.method.value} ${request.url.encodedPath}"
          val refusal = refusalOf(request)
          val answer = if (refusal == null) answer(request) else null
          answer?.let { respond(it) } ?: refuse(refusal ?: Refusal(404))
        }
      }
    }

  override fun connect() = connect(DRIVE_FOLDER)

  fun connect(folder: String): GoogleDriveFiles {
    val store = FakeTokenStore().apply { saved["me"] = Secret("refresh-1") }
    return GoogleDriveFiles(http, RefreshedTokens(google.auth, store, "me", clock), clock, folder)
  }

  private fun refusalOf(request: HttpRequestData): Refusal? {
    val fails = failAt == 1
    failAt = failAt?.minus(1)?.takeIf { it > 0 }
    if (fails) throw IOException("offline")
    val token = request.headers[HttpHeaders.Authorization].orEmpty().removePrefix("Bearer ")
    return if (token in expired || !token.startsWith("access-")) Refusal(401)
    else refusals.removeFirstOrNull()
  }

  private fun MockRequestHandleScope.refuse(refusal: Refusal): HttpResponseData =
    respond(
      """{"error": {"code": ${refusal.status}, "message": "x",
        "errors": [{"domain": "global", "reason": "${refusal.reason}"}]}}""",
      HttpStatusCode.fromValue(refusal.status),
    )

  /** Null when there is no such item. */
  private suspend fun answer(request: HttpRequestData): String? {
    val id = request.url.encodedPath.substringAfter("/drive/v3/files").removePrefix("/")
    return when {
      request.method != HttpMethod.Get -> {
        inTheGap?.also { inTheGap = null }?.invoke()
        change(id, request)?.let(::encode)
      }
      id.isEmpty() -> page(request)
      request.url.parameters["alt"] == "media" -> contents.text(id)
      else -> contents.item(id)?.let(::encode)
    }
  }

  private fun page(request: HttpRequestData): String {
    val query = request.url.parameters["q"].orEmpty()
    check("trashed = false" in query)
    val parent = Regex("""'([^']+)' in parents""").find(query)?.groupValues?.get(1)
    val name = Regex("""name = '((?:[^'\\]|\\.)*)'""").find(query)?.groupValues?.get(1)
    val found =
      contents
        .all()
        .filter { parent == null || parent in it.parents }
        .filter { name == null || it.name == name.replace("\\'", "'").replace("\\\\", "\\") }
    val start = request.url.parameters["pageToken"]?.toInt() ?: 0
    val next = (start + pageSize).takeIf { it < found.size }
    val files = found.drop(start).take(pageSize).joinToString(transform = ::encode)
    return """{"files": [$files]${next?.let { """, "nextPageToken": "$it"""" }.orEmpty()}}"""
  }

  private fun encode(item: DriveItem) = Json.encodeToString(DriveItem.serializer(), item)

  private suspend fun change(id: String, request: HttpRequestData): DriveItem? {
    val body = request.body.toByteArray().decodeToString()
    val type = request.body.contentType
    val boundary = type?.parameter("boundary")
    val parts = boundary?.let { body.split("--$it") }?.map { it.substringAfter("\r\n\r\n") }
    if (parts != null) {
      check(request.url.encodedPath.startsWith("/upload/") && type.match("multipart/related"))
      uploads += parts[1].trim()
    }
    val about = Json.parseToJsonElement(parts?.get(1) ?: body).jsonObject
    val text = parts?.get(2)?.removeSuffix("\r\n")
    return if (id.isEmpty()) contents.create(about, text)
    else contents.items[id]?.let { contents.put(moved(it.with(about), request), text) }
  }

  private fun moved(item: DriveItem, request: HttpRequestData): DriveItem {
    val from = request.url.parameters["removeParents"]
    val to = request.url.parameters["addParents"]
    return item.copy(parents = item.parents.filter { it != from } + listOfNotNull(to))
  }
}
