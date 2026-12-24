package com.jaygindin.graincraft.core.sync

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/** One device's list of objects that each have an `id`, and when it was last changed there. */
data class ItemsSide(val items: List<JsonObject>, val changedAtMillis: Long)

/** The combined list; each choice's path starts with the item's id. */
data class CombinedItems(val items: List<JsonObject>, val choices: List<FieldChoice>)

/**
 * Combines two lists that started from [base], item by item and then field by field. An item is
 * removed only if one side deleted it, the other left it alone, and its id is not [inUse]. When one
 * side is still the base, the other's order is kept, so passing a list on never reorders it.
 * Otherwise the result has the base's order, then new items by id, whichever side is [a].
 */
fun combineItems(
  base: List<JsonObject>,
  a: ItemsSide,
  b: ItemsSide,
  inUse: Set<String> = emptySet(),
): CombinedItems {
  val agreed = base.associateBy { it.id }
  val left = a.items.associateBy { it.id }
  val right = b.items.associateBy { it.id }
  val choices = mutableListOf<FieldChoice>()
  val ids =
    when (base) {
      a.items -> right.keys + agreed.keys
      b.items -> left.keys + agreed.keys
      else -> agreed.keys + (left.keys + right.keys - agreed.keys).sorted()
    }
  val items = ids.mapNotNull { id ->
    val before = agreed[id]
    val mine = left[id]
    val theirs = right[id]
    if (mine != null && theirs != null) {
      val combined =
        combineFields(before, Side(mine, a.changedAtMillis), Side(theirs, b.changedAtMillis))
      choices += combined.choices.map { it.copy(path = listOf(id) + it.path) }
      combined.value
    } else {
      val survivor = mine ?: theirs
      when {
        survivor != null && survivor != before -> survivor
        id in inUse -> before
        else -> null
      }
    }
  }
  return CombinedItems(items, choices)
}

private val JsonObject.id: String
  get() = getValue("id").jsonPrimitive.content
