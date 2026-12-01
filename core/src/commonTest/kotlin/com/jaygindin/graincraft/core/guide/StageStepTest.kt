package com.jaygindin.graincraft.core.guide

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class StageStepTest {
  @Test
  fun tableRejectsRaggedRows() {
    assertFailsWith<IllegalArgumentException> {
      StageStep.Table("x", listOf("A", "B"), listOf(listOf("1")))
    }
  }

  @Test
  fun plainTextOfTable() {
    val table =
      StageStep.Table(
        "Glue these.",
        listOf("Strip", "Wood"),
        listOf(listOf("1", "Maple"), listOf("2", "Walnut")),
      )
    assertEquals("Glue these. Strip: 1, Wood: Maple; Strip: 2, Wood: Walnut", table.plainText())
  }

  @Test
  fun plainTextOfTableWithoutRowsHasNoTrailingSpace() {
    assertEquals(
      "Glue these.",
      StageStep.Table("Glue these.", listOf("A"), emptyList()).plainText(),
    )
  }

  @Test
  fun plainTextOfText() {
    assertEquals("Cut it.", StageStep.Text("Cut it.").plainText())
  }
}

/** The stage's steps as plain strings, for tests that check wording rather than structure. */
internal val Stage.stepTexts: List<String>
  get() = steps.map { it.plainText() }
