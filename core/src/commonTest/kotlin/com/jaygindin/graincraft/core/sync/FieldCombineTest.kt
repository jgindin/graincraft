package com.jaygindin.graincraft.core.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

internal fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

class FieldCombineTest {
  private val base = json("""{"kerf": 8, "planer": 13, "glue": "I"}""")

  /** Combines with the sides both ways round, which must agree, and returns the result. */
  private fun combined(
    base: JsonObject?,
    older: String,
    newer: String,
    newerAt: Long = 2,
    tables: Set<String> = emptySet(),
  ): CombinedFields {
    val a = Side(json(older), 1)
    val b = Side(json(newer), newerAt)
    val result = combineFields(base, a, b, tables)
    assertEquals(result, combineFields(base, b, a, tables), "the sides swapped")
    return result
  }

  @Test
  fun changesToDifferentFieldsAreBothKept() {
    val result =
      combined(
        base,
        """{"kerf": 6, "planer": 13, "glue": "I"}""",
        """{"kerf": 8, "planer": 20, "glue": "I"}""",
      )
    assertEquals(json("""{"kerf": 6, "planer": 20, "glue": "I"}"""), result.value)
    assertEquals(emptyList(), result.choices)
  }

  @Test
  fun theNewerChangeToOneFieldWinsAndBothAreReported() {
    val result =
      combined(
        base,
        """{"kerf": 6, "planer": 13, "glue": "I"}""",
        """{"kerf": 7, "planer": 13, "glue": "I"}""",
      )
    assertEquals(json("""{"kerf": 7, "planer": 13, "glue": "I"}"""), result.value)
    assertEquals(
      listOf(FieldChoice(listOf("kerf"), kept = JsonPrimitive(7), dropped = JsonPrimitive(6))),
      result.choices,
    )
  }

  @Test
  fun theSameChangeOnBothSidesIsNoChoice() {
    val same = """{"kerf": 6, "planer": 13, "glue": "I"}"""
    assertEquals(CombinedFields(json(same), emptyList()), combined(base, same, same))
  }

  @Test
  fun equalTimesPickTheSameValueFromEitherSide() {
    val result = combined(base, """{"kerf": 6}""", """{"kerf": 7}""", newerAt = 1)
    assertEquals(1, result.choices.size)
  }

  @Test
  fun anAbsentFieldIsNeverAChange() {
    // The newer side is an older app that knows neither glue nor resaw.
    val result =
      combined(
        base,
        """{"kerf": 8, "planer": 13, "glue": "I", "resaw": 6}""",
        """{"kerf": 7, "planer": 13}""",
      )
    assertEquals(json("""{"kerf": 7, "planer": 13, "glue": "I", "resaw": 6}"""), result.value)
    assertEquals(emptyList(), result.choices)
  }

  @Test
  fun aFieldBothSidesDroppedKeepsTheAgreedValue() {
    val result = combined(base, """{"kerf": 6}""", """{"kerf": 8, "planer": 20}""")
    assertEquals(json("""{"kerf": 6, "planer": 20, "glue": "I"}"""), result.value)
  }

  @Test
  fun aFieldSetToNullIsAChange() {
    val result =
      combined(
        base,
        """{"kerf": 8, "planer": null, "glue": "I"}""",
        """{"kerf": 6, "planer": 13, "glue": "I"}""",
      )
    assertEquals(json("""{"kerf": 6, "planer": null, "glue": "I"}"""), result.value)
  }

  @Test
  fun tableEntriesAreCombinedOneByOne() {
    val result =
      combined(
        json("""{"surfaced": {"4": 1, "8": 2}}"""),
        """{"surfaced": {"4": 10, "8": 2}}""",
        """{"surfaced": {"4": 11, "8": 20}}""",
        tables = setOf("surfaced"),
      )
    assertEquals(json("""{"surfaced": {"4": 11, "8": 20}}"""), result.value)
    assertEquals(listOf(listOf("surfaced", "4")), result.choices.map { it.path })
  }

  @Test
  fun anObjectThatIsNotATableIsTakenWhole() {
    val result =
      combined(
        json("""{"size": {"type": "rough", "quarters": 4}}"""),
        """{"size": {"type": "rough", "quarters": 8}}""",
        """{"size": {"type": "surfaced", "thickness": 9}}""",
      )
    assertEquals(json("""{"size": {"type": "surfaced", "thickness": 9}}"""), result.value)
  }

  @Test
  fun withNothingAgreedTheNewerSideWins() {
    val result = combined(null, """{"kerf": 6, "glue": "I"}""", """{"kerf": 7, "glue": "I"}""")
    assertEquals(json("""{"kerf": 7, "glue": "I"}"""), result.value)
    assertEquals(1, result.choices.size)
  }
}
