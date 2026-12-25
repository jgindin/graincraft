package com.jaygindin.graincraft.app.sync.drive

import com.jaygindin.graincraft.app.sync.RemoteFile
import com.jaygindin.graincraft.app.sync.WriteInfo
import kotlin.time.Instant
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

private const val FOLDER = "folder"
private const val HISTORY = "history"
private const val DEVICE = "device"

/** Drive's limit for the name and value of one property together. */
private const val PROPERTY_BYTES = 124

/** The app's own folder, and the ones in it, by the path that starts every file in them. */
internal const val ROOT = ""
private val INNER = listOf("designs/", "trash/")

/**
 * The app's files among [items], which are all the items of the app's in Drive.
 *
 * Folders are known by a mark the app gives them and not by their names, so the owner can rename or
 * move the app's folder. Drive lets two items have one name, which happens when two devices make
 * the same one at the same moment; then the oldest folder is the main one and the rest are spare.
 */
internal class DriveTree(val items: List<DriveItem>, private val rootName: String) {
  private val folders: Map<String, List<DriveItem>> = run {
    val marked = items.filter { it.isFolder }.sortedWith(compareBy({ it.created }, { it.id }))
    val roots = marked.filter { it.appProperties[FOLDER] == rootName }
    val rootIds = roots.map { it.id }.toSet()
    val inner = INNER.associateWith { place ->
      marked.filter { it.appProperties[FOLDER] == place && it.parents.any(rootIds::contains) }
    }
    inner + (ROOT to roots)
  }

  private val placeOf: Map<String, String> =
    folders.flatMap { (place, all) -> all.map { it.id to place } }.toMap()

  /** The items at each path, the one that counts first. */
  private val byPath: Map<String, List<DriveItem>> =
    items
      .filter { !it.isFolder }
      .mapNotNull { item -> pathOf(item)?.let { it to item } }
      .groupBy({ it.first }, { it.second })
      .mapValues { (_, same) -> same.sortedWith(::byPrecedence) }

  private fun pathOf(item: DriveItem): String? =
    item.parents.firstNotNullOfOrNull(placeOf::get)?.let { it + item.name }

  fun mainFolder(place: String): DriveItem? = folders.getValue(place).firstOrNull()

  fun file(path: String): DriveItem? = byPath[path]?.first()

  fun files(): List<RemoteFile> = byPath.map { (path, same) -> same.first().toRemoteFile(path) }

  /** Files that another one at the same path stands for. The device that made one notices. */
  fun spareFiles(): List<DriveItem> = byPath.values.flatMap { it.drop(1) }

  /** What has to move so that everything is in the main folders. */
  fun moves(): List<Pair<DriveItem, Move>> = items.mapNotNull { item ->
    val from = item.parents.firstOrNull { it in placeOf }
    val to = from?.let { mainFolder(placeOf.getValue(it))?.id }
    if (from == null || to == null || to == from) null else item to Move(from, to)
  }

  fun spareFolders(): List<DriveItem> = folders.values.flatMap { it.drop(1) }

  fun isEmpty(folder: DriveItem): Boolean = items.none { folder.id in it.parents }
}

/** A version that was made from the other one counts; otherwise the older, like for folders. */
private fun byPrecedence(a: DriveItem, b: DriveItem): Int {
  val aFromB = b.history.firstOrNull()?.let { it in a.history.drop(1) } == true
  val bFromA = a.history.firstOrNull()?.let { it in b.history.drop(1) } == true
  return when {
    aFromB != bFromA -> if (aFromB) -1 else 1
    else -> compareValuesBy(a, b, { it.created }, { it.id })
  }
}

internal val DriveItem.created: Instant?
  get() = Instant.parseOrNull(createdTime)

private val DriveItem.history: List<String>
  get() = appProperties[HISTORY]?.split(',')?.filter { it.isNotEmpty() }.orEmpty()

internal fun DriveItem.toRemoteFile(path: String) =
  RemoteFile(
    path = path,
    // The write it came from, and the contents in case someone replaced them by hand. Drive's own
    // version also counts changes that nobody made.
    version = "${history.firstOrNull().orEmpty()}:$md5Checksum",
    changedAtMillis = Instant.parseOrNull(modifiedTime)?.toEpochMilliseconds() ?: 0,
    history = history,
    device = appProperties[DEVICE],
  )

/** A new folder; [mark] is how the app finds it again. */
internal fun aboutFolder(name: String, mark: String, parent: String?): JsonObject =
  buildJsonObject {
    put("name", name)
    put("mimeType", FOLDER_TYPE)
    parent?.let { putJsonArray("parents") { add(it) } }
    putJsonObject("appProperties") { put(FOLDER, mark) }
  }

/** What Drive keeps beside a file's contents; [name] and [parent] only for a new file. */
internal fun aboutFile(info: WriteInfo, name: String? = null, parent: String? = null): JsonObject =
  buildJsonObject {
    name?.let { put("name", it) }
    parent?.let { putJsonArray("parents") { add(it) } }
    put("modifiedTime", Instant.fromEpochMilliseconds(info.changedAtMillis).toString())
    putJsonObject("appProperties") {
      put(HISTORY, info.history.joinToString(","))
      put(DEVICE, fitting(DEVICE, info.device))
    }
  }

private fun fitting(name: String, value: String): String {
  var fit = value
  while ((name + fit).encodeToByteArray().size > PROPERTY_BYTES) fit = fit.dropLast(1)
  return fit
}
