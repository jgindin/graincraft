package com.jaygindin.graincraft.core.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonObject

class ListCombineTest {
  private fun wood(id: String, name: String = id) = json("""{"id": "$id", "name": "$name"}""")

  private fun combined(
    base: List<JsonObject>,
    older: List<JsonObject>,
    newer: List<JsonObject>,
    inUse: Set<String> = emptySet(),
  ): CombinedItems {
    val a = ItemsSide(older, 1)
    val b = ItemsSide(newer, 2)
    val result = combineItems(base, a, b, inUse)
    assertEquals(result, combineItems(base, b, a, inUse), "the sides swapped")
    return result
  }

  @Test
  fun itemsAddedOnEitherSideAreKeptAfterTheAgreedOnes() {
    val result =
      combined(
        listOf(wood("m"), wood("k")),
        listOf(wood("m"), wood("k"), wood("z")),
        listOf(wood("a"), wood("m"), wood("k")),
      )
    assertEquals(listOf("m", "k", "a", "z").map { wood(it) }, result.items)
  }

  @Test
  fun aListOnlyOneSideChangedKeepsThatSidesOrder() {
    val agreed = listOf(wood("a"), wood("m"))
    val changed = listOf(wood("m"), wood("z"), wood("b"), wood("a"))
    assertEquals(changed, combined(agreed, agreed, changed).items)
    assertEquals(changed, combined(agreed, changed, agreed).items)
  }

  @Test
  fun anItemDeletedOnOneSideAndUntouchedOnTheOtherIsRemoved() {
    val both = listOf(wood("a"), wood("b"))
    assertEquals(listOf(wood("b")), combined(both, listOf(wood("b")), both).items)
  }

  @Test
  fun anItemDeletedOnOneSideAndEditedOnTheOtherStays() {
    val edited = wood("a", "Olive")
    assertEquals(
      listOf(edited),
      combined(listOf(wood("a")), listOf(edited), emptyList()).items,
    )
  }

  @Test
  fun anItemStillInUseIsNotRemoved() {
    val agreed = listOf(wood("a"), wood("b"))
    assertEquals(
      listOf(wood("a")),
      combined(agreed, emptyList(), agreed, inUse = setOf("a")).items,
    )
    assertEquals(
      listOf(wood("a")),
      combined(agreed, emptyList(), emptyList(), inUse = setOf("a")).items,
    )
  }

  @Test
  fun oneItemEditedOnBothSidesIsCombinedByField() {
    val result =
      combined(
        listOf(json("""{"id": "a", "name": "A", "janka": 1}""")),
        listOf(json("""{"id": "a", "name": "B", "janka": 2}""")),
        listOf(json("""{"id": "a", "name": "C", "janka": 1}""")),
      )
    assertEquals(listOf(json("""{"id": "a", "name": "C", "janka": 2}""")), result.items)
    assertEquals(listOf(listOf("a", "name")), result.choices.map { it.path })
  }
}
