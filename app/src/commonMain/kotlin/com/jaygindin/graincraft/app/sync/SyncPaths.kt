package com.jaygindin.graincraft.app.sync

import com.jaygindin.graincraft.app.data.isValidDesignId
import com.jaygindin.graincraft.core.sync.SHOP_TABLES

/** Where the synced files are, in the data folder and at the provider alike. */
object SyncPaths {
  const val SHOP = "shop-profile.json"
  const val WOODS = "custom-woods.json"
  const val SETTINGS = "settings.json"
  const val RACK = "rack.json"

  private const val DESIGNS = "designs/"
  private const val TRASH = "trash/"
  private const val SUFFIX = ".graincraft.json"

  fun design(id: String) = "$DESIGNS$id$SUFFIX"

  fun trashed(id: String) = "$TRASH$id$SUFFIX"

  fun isLiveDesign(path: String) = path.startsWith(DESIGNS)

  /** The id of the design at [path], in the library or the trash; null for any other file. */
  fun designId(path: String): String? {
    val folder = listOf(DESIGNS, TRASH).firstOrNull { path.startsWith(it) }
    return if (folder == null || !path.endsWith(SUFFIX)) null
    else path.removePrefix(folder).removeSuffix(SUFFIX).takeIf(::isValidDesignId)
  }
}

/**
 * A file that is one JSON object of the app's own.
 *
 * @param tables the fields combined entry by entry.
 * @param listKey the field that holds a list of objects with ids, when that is what the file is.
 */
internal enum class SettingsKind(
  val path: String,
  val tables: Set<String> = emptySet(),
  val listKey: String? = null,
) {
  // First, because whether a deleted wood goes depends on the pieces in the combined rack.
  RACK(SyncPaths.RACK),
  SHOP(SyncPaths.SHOP, tables = SHOP_TABLES),
  WOODS(SyncPaths.WOODS, listKey = "woods"),
  SETTINGS(SyncPaths.SETTINGS),
}
