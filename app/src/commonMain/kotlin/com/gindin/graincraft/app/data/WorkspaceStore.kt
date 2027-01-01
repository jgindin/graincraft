package com.gindin.graincraft.app.data

import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.wood.WoodSpecies
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** One file in the designs folder: a design, or the reason it cannot be opened. */
sealed interface StoredDesign {
  val fileName: String

  data class Readable(override val fileName: String, val design: BoardDesign) : StoredDesign

  data class Unreadable(override val fileName: String, val reason: String) : StoredDesign
}

private val SAFE_ID = Regex("[A-Za-z0-9][A-Za-z0-9._-]*")

/**
 * True when [id] can name a design's file: letters, digits, `.`, `_` and `-`, starting with a
 * letter or digit, so it can never leave the designs folder.
 */
fun isValidDesignId(id: String): Boolean = SAFE_ID.matches(id)

/** Notices for the user from the store, each shown once and then dismissed. */
class StoreNotices {
  private val state = MutableStateFlow(emptyList<String>())
  val pending: StateFlow<List<String>> = state.asStateFlow()

  fun add(notice: String) = state.update { it + notice }

  fun dismiss(notice: String) = state.update { it - notice }

  /** Says "Couldn't [what]: reason." and [after], with the reason [failure] gives. */
  fun failed(what: String, failure: Exception, after: String = "") {
    val reason = (failure.message ?: failure::class.simpleName).orEmpty().removeSuffix(".")
    add("Couldn't $what: $reason.$after")
  }

  /**
   * [action]'s result, or null when it failed, which a notice then says as [failed] does. Files
   * fail with platform exceptions (an IOException) that common code cannot name, so everything but
   * cancellation is caught.
   */
  @Suppress("TooGenericExceptionCaught")
  suspend fun <T> attempt(what: String, after: String = "", action: suspend () -> T): T? =
    try {
      action()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      failed(what, e, after)
      null
    }
}

/**
 * Everything the app keeps on disk. Files that cannot be understood are left untouched.
 *
 * A sync can change any file while a screen holds an older version of it. A save therefore says
 * what it is based on, so that it never undoes a change it has not seen.
 */
interface WorkspaceStore : RackStore {
  /** Where the data lives, for showing the user. */
  val rootDescription: String

  /**
   * Readable designs newest first, then unreadable files by name. A design is listed by its file
   * name, so a file whose id does not match its name (a copy made by hand) is unreadable, and no
   * two readable designs share an id.
   */
  suspend fun listDesigns(): List<StoredDesign>

  /**
   * Writes the design atomically.
   *
   * @param basedOn the version that was changed into [design]; null replaces whatever is there.
   * @return false, having written nothing, when the file holds another version than [basedOn]. A
   *   design that is gone is written again.
   * @throws IllegalStateException if the file on disk was made by a newer app version or holds
   *   another design.
   */
  suspend fun saveDesign(design: BoardDesign, basedOn: BoardDesign? = null): Boolean

  /**
   * Moves a design to the trash. Another version already there under this id, from before the
   * design was imported again, stays in the trash under an id of its own.
   *
   * @throws IllegalStateException if the trash holds a file with this id that can't be read.
   */
  suspend fun trashDesign(id: String)

  /**
   * Moves a design out of the trash.
   *
   * @throws IllegalStateException if a design with this id already exists.
   */
  suspend fun restoreDesign(id: String)

  /** Deletes trashed designs that have been in the trash for more than 30 days. */
  suspend fun purgeTrash(nowMillis: Long)

  suspend fun loadShopProfile(): ShopProfile

  /**
   * Writes the profile. If the file has changed since [basedOn], both changes are combined.
   *
   * @return what was written.
   */
  suspend fun saveShopProfile(p: ShopProfile, basedOn: ShopProfile? = null): ShopProfile

  suspend fun loadCustomWoods(): List<WoodSpecies>

  /** As [saveShopProfile], wood by wood. */
  suspend fun saveCustomWoods(
    w: List<WoodSpecies>,
    basedOn: List<WoodSpecies>? = null,
  ): List<WoodSpecies>

  suspend fun loadSettings(): AppSettings

  /** As [saveShopProfile]. */
  suspend fun saveSettings(s: AppSettings, basedOn: AppSettings? = null): AppSettings
}

/** What the library holds for this id, or null when it has no such file. */
suspend fun WorkspaceStore.findDesign(id: String): StoredDesign? =
  listDesigns().firstOrNull { it.fileName == "$id.graincraft.json" }

/** The design in the library with this id, or null when there is none that can be read. */
suspend fun WorkspaceStore.loadDesign(id: String): BoardDesign? =
  listDesigns().filterIsInstance<StoredDesign.Readable>().firstOrNull { it.design.id == id }?.design
