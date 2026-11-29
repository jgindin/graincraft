package com.jaygindin.graincraft.core.design

import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.wood.WoodCatalog
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs

class DesignJsonTest {
  private val inch = Length.inches(1)
  private val half = Length.inches(0, 1, 2)

  private val custom =
    WoodCatalog.builtIns.first().copy(id = "custom-1", name = "Backyard oak", custom = true)

  private fun design(pattern: PatternSpec, edges: EdgeTreatments = EdgeTreatments()) =
    BoardDesign(
      id = "11111111-2222-3333-4444-555555555555",
      name = "Test",
      revision = 3,
      updatedAtMillis = 1_700_000_000_000,
      grainMode = GrainMode.END_GRAIN,
      finished = Dimensions(Length.inches(18), Length.inches(12), Length.inches(1, 1, 2)),
      pattern = pattern,
      edges = edges,
      embeddedCustomWoods = listOf(custom),
    )

  @Test
  fun roundTripsEveryPattern() {
    val edges =
      EdgeTreatments(
        cornerRadius = half,
        edgeProfile = EdgeProfile.ROUNDOVER,
        edgeProfileSize = Length.inches(0, 1, 4),
        juiceGroove = JuiceGroove(half, Length.inches(0, 1, 4), inch),
        fingerGrips = true,
        feet = true,
      )
    val patterns =
      listOf(
        PatternSpec.Stripes(listOf(Strip("walnut", inch), Strip("custom-1", half))),
        PatternSpec.Checkerboard("walnut", "hard-maple", Length.inches(1, 1, 2)),
        PatternSpec.Brick(
          "cherry",
          "hard-maple",
          Length.inches(3),
          Length.inches(1, 1, 2),
          Length.inches(0, 1, 4),
        ),
        PatternSpec.Basketweave(listOf("walnut", "custom-1", "walnut"), Length.inches(1, 1, 2)),
        PatternSpec.PixelGrid(2, 2, listOf("walnut", "custom-1"), listOf(0, 1, 1, 0)),
        PatternSpec.Chaotic(
          listOf("walnut", "custom-1"),
          Length.inches(0, 1, 2),
          Length.inches(1, 1, 2),
          Length.inches(1),
          Length.inches(1, 1, 2),
          seed = Long.MIN_VALUE,
        ),
        PatternSpec.Chevron(
          listOf(Strip("walnut", half), Strip("custom-1", half)),
          Length.inches(1, 1, 2),
          angleDegrees = 31,
        ),
        PatternSpec.TumblingCubes("walnut", "custom-1", "walnut", half),
      )
    for (p in patterns) {
      val d = design(p, edges)
      assertEquals(DesignDecode.Ok(d), DesignJson.decode(DesignJson.encode(d)))
    }
  }

  @Test
  fun patternsCarryATypeDiscriminator() {
    val text = DesignJson.encode(design(PatternSpec.Checkerboard("a", "b", inch)))
    assertContains(text, "\"type\": \"checkerboard\"")
  }

  @Test
  fun basketweaveIsStoredByItsName() {
    val text = DesignJson.encode(design(PatternSpec.Basketweave(listOf("a", "b"), inch)))
    assertContains(text, "\"type\": \"basketweave\"")
    assertContains(text, "\"cellStrips\"")
  }

  @Test
  fun pixelGridIsStoredByItsName() {
    val text = DesignJson.encode(design(PatternSpec.PixelGrid(1, 1, listOf("a"), listOf(0))))
    assertContains(text, "\"type\": \"pixelGrid\"")
    assertContains(text, "\"cells\"")
  }

  @Test
  fun chaoticIsStoredByItsNameWithItsSeed() {
    val chaotic =
      PatternSpec.Chaotic(listOf("a", "b"), inch, inch, inch, inch, seed = -9_000_000_000_000L)
    val text = DesignJson.encode(design(chaotic))
    assertContains(text, "\"type\": \"chaotic\"")
    assertContains(text, "\"seed\": -9000000000000")
  }

  @Test
  fun chevronIsStoredByItsNameWithItsAngle() {
    val text = DesignJson.encode(design(PatternSpec.Chevron(listOf(Strip("a", inch)), inch)))
    assertContains(text, "\"type\": \"chevron\"")
    assertContains(text, "\"angleDegrees\": 45")
  }

  @Test
  fun tumblingCubesAreStoredByTheirName() {
    val text = DesignJson.encode(design(PatternSpec.TumblingCubes("a", "b", "c", inch)))
    assertContains(text, "\"type\": \"tumblingCubes\"")
    assertContains(text, "\"targetEdge\"")
  }

  @Test
  fun newerSchemaIsRefusedEvenWhenTheShapeDiffers() {
    assertEquals(
      DesignDecode.NewerSchema(3),
      DesignJson.decode("""{"schemaVersion": 3, "somethingNew": [1, 2]}"""),
    )
  }

  @Test
  fun savesSchemaTwo() {
    val text = DesignJson.encode(design(PatternSpec.Checkerboard("a", "b", inch)))
    assertContains(text, "\"schemaVersion\": 2")
  }

  @Test
  fun readsSchemaOneAndSavesItAsTwo() {
    val d = design(PatternSpec.Checkerboard("a", "b", inch))
    val v1 = DesignJson.encode(d).replace("\"schemaVersion\": 2", "\"schemaVersion\": 1")
    val decoded = assertIs<DesignDecode.Ok>(DesignJson.decode(v1))
    assertEquals(d, decoded.design)
    assertContains(DesignJson.encode(decoded.design), "\"schemaVersion\": 2")
  }

  @Test
  fun aFileWithoutAVersionReadsAsSchemaOne() {
    val d = design(PatternSpec.Checkerboard("a", "b", inch))
    val text = DesignJson.encode(d).lines().filterNot { "schemaVersion" in it }.joinToString("\n")
    assertEquals(DesignDecode.Ok(d), DesignJson.decode(text))
  }

  @Test
  fun garbageIsInvalid() {
    assertIs<DesignDecode.Invalid>(DesignJson.decode("{"))
    assertIs<DesignDecode.Invalid>(DesignJson.decode("[]"))
    assertIs<DesignDecode.Invalid>(DesignJson.decode("""{"schemaVersion": 1}"""))
  }

  @Test
  fun lengthsAreStoredAsNanometres() {
    val text = DesignJson.encode(design(PatternSpec.Checkerboard("a", "b", inch)))
    assertContains(text, "25400000")
  }
}
