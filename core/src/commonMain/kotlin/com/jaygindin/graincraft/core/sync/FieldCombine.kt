package com.jaygindin.graincraft.core.sync

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** One device's version of a file, and when it was last changed there. */
data class Side(val value: JsonObject, val changedAtMillis: Long)

/** Both sides changed the field at [path], differently; [kept] is the newer side's value. */
data class FieldChoice(val path: List<String>, val kept: JsonElement, val dropped: JsonElement)

data class CombinedFields(val value: JsonObject, val choices: List<FieldChoice>)

/** The shop profile's fields that are tables, combined entry by entry. */
val SHOP_TABLES = setOf("endGrainFlattenAllowance", "surfacedThickness")

/**
 * Combines two versions of a file that started from [base], or from nothing agreed when it is null.
 * Changes to different fields are both kept; for one field the newer side wins and is reported.
 *
 * A field that is absent is never a change: an older app drops the fields it does not know when it
 * saves. A field set to null is one. The result does not depend on which side is [a].
 *
 * @param tables the fields combined entry by entry. Every other field is one whole value, so an
 *   object whose fields belong together is never mixed from two devices.
 */
fun combineFields(
  base: JsonObject?,
  a: Side,
  b: Side,
  tables: Set<String> = emptySet(),
): CombinedFields = FieldCombiner(aIsNewer = isNewer(a, b)).combine(base, a.value, b.value, tables)

/** Equal times are split by the contents, which are the same whichever device is asking. */
private fun isNewer(a: Side, b: Side): Boolean =
  if (a.changedAtMillis != b.changedAtMillis) a.changedAtMillis > b.changedAtMillis
  else canonical(a.value) > canonical(b.value)

/** The text of [element] with its fields in name order. */
private fun canonical(element: JsonElement): String =
  if (element is JsonObject)
    element.entries
      .sortedBy { it.key }
      .joinToString(",", "{", "}") { "${it.key}:${canonical(it.value)}" }
  else element.toString()

private class FieldCombiner(private val aIsNewer: Boolean) {
  private val choices = mutableListOf<FieldChoice>()

  fun combine(
    base: JsonObject?,
    a: JsonObject,
    b: JsonObject,
    tables: Set<String>,
  ): CombinedFields {
    val value = merge(base, a, b, tables, path = emptyList())
    return CombinedFields(value, choices)
  }

  private fun merge(
    base: JsonObject?,
    a: JsonObject,
    b: JsonObject,
    tables: Set<String>,
    path: List<String>,
  ): JsonObject {
    // In name order, so the choices come out the same from either side.
    val names = (base.orEmpty().keys + a.keys + b.keys).sorted()
    return JsonObject(
      names.associateWith { name ->
        val agreed = base?.get(name)
        val left = a[name] ?: agreed
        val right = b[name] ?: agreed
        when {
          left == null -> checkNotNull(right)
          right == null || left == right -> left
          left == agreed -> right
          right == agreed -> left
          name in tables && left is JsonObject && right is JsonObject ->
            merge(agreed as? JsonObject, left, right, emptySet(), path + name)
          else -> choose(left, right, path + name)
        }
      },
    )
  }

  private fun choose(a: JsonElement, b: JsonElement, path: List<String>): JsonElement {
    val kept = if (aIsNewer) a else b
    choices += FieldChoice(path, kept, dropped = if (aIsNewer) b else a)
    return kept
  }
}
