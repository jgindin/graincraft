package com.jaygindin.graincraft.app.sync

import com.jaygindin.graincraft.core.design.WorkspaceJson
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.stock.Rack
import com.jaygindin.graincraft.core.stock.inRack
import com.jaygindin.graincraft.core.sync.FieldChoice
import com.jaygindin.graincraft.core.sync.RackSide
import com.jaygindin.graincraft.core.sync.SHOP_TABLES
import com.jaygindin.graincraft.core.sync.Side
import com.jaygindin.graincraft.core.sync.combineFields
import com.jaygindin.graincraft.core.sync.combineRacks
import kotlinx.serialization.json.jsonObject

/**
 * What joining would combine, for the owner to confirm.
 *
 * @param shopDifferences the shop settings that differ, each with this device's value as `kept` and
 *   the remote one as `dropped`; empty when there is nothing to ask.
 * @param shopChoice the profile to keep when there is nothing to ask.
 */
data class JoinPreview(
  val boardsHere: Int,
  val boardsThere: Int,
  val shopDifferences: List<FieldChoice>,
  val shopChoice: ShopChoice,
  val rack: RackPreview = RackPreview(0, 0, 0),
)

/**
 * What joining would do to the lumber rack.
 *
 * @param here the pieces in this device's rack, and [there] in the remote one.
 * @param relabelled how many pieces in the combined rack would need a new label.
 */
data class RackPreview(val here: Int, val there: Int, val relabelled: Int)

internal fun previewRack(here: String?, there: String?): RackPreview {
  fun rack(text: String?) = text?.let { rackOf(SettingsKind.RACK.parse(it)) } ?: Rack()
  val mine = rack(here)
  val theirs = rack(there)
  val combined = combineRacks(base = null, RackSide(mine, 0), RackSide(theirs, 0))
  return RackPreview(
    mine.inRack().size,
    theirs.inRack().size,
    combined.relabelled.count { it.removed == null },
  )
}

/**
 * The settings that differ between two shop profiles, by what they mean, not how they are written.
 */
internal fun shopDifferences(here: String, there: String): List<FieldChoice> =
  combineFields(
      base = null,
      Side(shopFields(here), changedAtMillis = 1),
      Side(shopFields(there), changedAtMillis = 0),
      SHOP_TABLES,
    )
    .choices

/** The profile with every field, those the file lacks at their defaults. */
private fun shopFields(text: String) =
  WorkspaceJson.json.encodeToJsonElement(ShopProfile.serializer(), shopProfile(text)).jsonObject

private fun shopProfile(text: String): ShopProfile =
  WorkspaceJson.json.decodeFromString(ShopProfile.serializer(), text)

/** True when every setting still has its default. */
internal fun isUntouchedShop(text: String): Boolean = shopProfile(text) == ShopProfile()

/** A profile nobody has edited gives way to the other without asking. */
internal fun previewShop(here: String?, there: String?): Pair<List<FieldChoice>, ShopChoice> =
  when {
    there == null -> emptyList<FieldChoice>() to ShopChoice.THIS_DEVICE
    here == null || isUntouchedShop(here) -> emptyList<FieldChoice>() to ShopChoice.REMOTE
    isUntouchedShop(there) -> emptyList<FieldChoice>() to ShopChoice.THIS_DEVICE
    else -> shopDifferences(here, there) to ShopChoice.REMOTE
  }
