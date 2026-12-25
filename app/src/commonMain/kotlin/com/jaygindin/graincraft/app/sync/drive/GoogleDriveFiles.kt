package com.jaygindin.graincraft.app.sync.drive

import com.jaygindin.graincraft.app.sync.Listing
import com.jaygindin.graincraft.app.sync.RemoteException
import com.jaygindin.graincraft.app.sync.RemoteFile
import com.jaygindin.graincraft.app.sync.RemoteFiles
import com.jaygindin.graincraft.app.sync.RemoteProblem
import com.jaygindin.graincraft.app.sync.WriteInfo
import com.jaygindin.graincraft.app.sync.WriteResult
import com.jaygindin.graincraft.app.sync.auth.AccessTokens
import io.ktor.client.HttpClient
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The folder the owner sees in their Drive. */
const val DRIVE_FOLDER = "GrainCraft Studio"

// Longer than any sync that still uses a folder it saw before.
private val SPARE_FOLDER_AGE = 10.minutes

private val IN_TRASH = buildJsonObject { put("trashed", true) }

/**
 * The app's folder in the owner's Google Drive. Drive never refuses a write over a changed file, so
 * every write is checked just before and carries its history for the check afterwards.
 *
 * @param folder the folder's name when it is made; the owner can rename it later.
 */
class GoogleDriveFiles(
  http: HttpClient,
  tokens: AccessTokens,
  private val clock: () -> Long,
  private val folder: String = DRIVE_FOLDER,
) : RemoteFiles {
  private val api = DriveApi(http, tokens)

  // Drive knows files by id, so each listing is kept to find them by path.
  private var tree = DriveTree(emptyList(), folder)

  override suspend fun list(): Listing {
    // The app is only shown what it made itself, so this is its own folder and no more.
    look()
    tidy()
    return Listing(tree.files(), folderExists = tree.mainFolder(ROOT) != null)
  }

  private suspend fun look() {
    tree = DriveTree(api.list("trashed = false"), folder)
  }

  /** Puts together what two devices made twice by starting at the same moment. */
  private suspend fun tidy() {
    for (file in tree.spareFiles()) api.update(file.id, IN_TRASH)
    for ((item, move) in tree.moves()) api.update(item.id, buildJsonObject {}, move = move)
    val old = Instant.fromEpochMilliseconds(clock()) - SPARE_FOLDER_AGE
    for (spare in tree.spareFolders()) {
      val made = spare.created
      if (tree.isEmpty(spare) && made != null && made < old) api.update(spare.id, IN_TRASH)
    }
  }

  override suspend fun read(file: RemoteFile): String =
    tree.file(file.path)?.let { api.download(it.id) } ?: throw RemoteException(RemoteProblem.OTHER)

  override suspend fun write(
    path: String,
    text: String,
    expected: RemoteFile?,
    info: WriteInfo,
  ): WriteResult {
    val written =
      if (expected == null) create(path, text, info)
      else unchanged(expected)?.let { api.update(it.id, aboutFile(info), text) }
    if (written == null) return WriteResult.ChangedMeanwhile
    remember(written)
    return WriteResult.Written(written.toRemoteFile(path))
  }

  private suspend fun create(path: String, text: String, info: WriteInfo): DriveItem? {
    val name = path.substringAfterLast('/')
    val parent = folderFor(path.removeSuffix(name))
    val query = "trashed = false and '${parent.id}' in parents and name = '${escaped(name)}'"
    val free = tree.file(path) == null && api.list(query).isEmpty()
    return if (free) api.create(aboutFile(info, name, parent.id), text) else null
  }

  override suspend fun delete(file: RemoteFile): Boolean =
    unchanged(file)?.let { api.update(it.id, IN_TRASH) } != null

  /** The item behind [expected], if it is still in its place and says the same. */
  private suspend fun unchanged(expected: RemoteFile): DriveItem? {
    val known = tree.file(expected.path) ?: return null
    return api.get(known.id)?.takeIf {
      !it.trashed &&
        it.name == known.name &&
        it.parents == known.parents &&
        it.toRemoteFile(expected.path).version == expected.version
    }
  }

  /** The folder that files whose path starts with [place] go in, made when it is missing. */
  private suspend fun folderFor(place: String): DriveItem {
    // Another device may have made it since the listing.
    if (tree.mainFolder(place) == null) look()
    return tree.mainFolder(place)
      ?: makeFolder(place, parent = if (place == ROOT) null else folderFor(ROOT).id)
  }

  private suspend fun makeFolder(place: String, parent: String?): DriveItem {
    val about =
      if (place == ROOT) aboutFolder(folder, folder, parent)
      else aboutFolder(place.removeSuffix("/"), place, parent)
    val made = api.create(about, text = null) ?: throw RemoteException(RemoteProblem.OTHER)
    remember(made)
    return made
  }

  private fun remember(item: DriveItem) {
    tree = DriveTree(tree.items.filter { it.id != item.id } + item, folder)
  }
}

private fun escaped(name: String) = name.replace("\\", "\\\\").replace("'", "\\'")
