package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.wood.WoodCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class WoodCodesTest {
  @Test
  fun catalogCodesArePinned() {
    assertEquals(
      mapOf(
        "hard-maple" to "MAP",
        "ambrosia-maple" to "AMB",
        "black-walnut" to "WAL",
        "american-cherry" to "CHE",
        "white-oak" to "WOK",
        "red-oak" to "ROK",
        "white-ash" to "ASH",
        "hickory" to "HIC",
        "european-beech" to "BEE",
        "yellow-birch" to "BIR",
        "purpleheart" to "PUR",
        "african-padauk" to "PAD",
        "yellowheart" to "YEL",
        "bloodwood" to "BLO",
        "zebrawood" to "ZEB",
        "wenge" to "WEN",
        "sapele" to "SAP",
        "jatoba" to "JAT",
        "teak" to "TEA",
        "bubinga" to "BUB",
        "osage-orange" to "OSA",
        "bocote" to "BOC",
        "eastern-white-pine" to "PIN",
        "western-red-cedar" to "CED",
        "spalted-maple" to "SPM",
        "cocobolo" to "COC",
        "poplar" to "POP",
      ),
      WoodCodes.catalog,
    )
  }

  @Test
  fun everyCatalogWoodHasADistinctThreeLetterCode() {
    val ids = WoodCatalog.builtIns.map { it.id }.toSet()
    assertEquals(ids, WoodCodes.catalog.keys)
    assertEquals(WoodCodes.catalog.size, WoodCodes.catalog.values.toSet().size)
    assertTrue(WoodCodes.catalog.values.all { it.length == 3 && it.all { c -> c in 'A'..'Z' } })
  }

  @Test
  fun customCodesAreTwoOrFourLetters() {
    assertTrue(WoodCodes.isValidCustom("OL"))
    assertTrue(WoodCodes.isValidCustom("OLIV"))
    listOf("OLV", "O", "OLIVE", "ol", "O1", "").forEach {
      assertFalse(WoodCodes.isValidCustom(it), it)
    }
  }

  @Test
  fun shortNamesPadToFourLetters() {
    assertEquals("OLIV", WoodCodes.propose("Olive", emptySet()))
    assertEquals("YEWX", WoodCodes.propose("Yew", emptySet()))
    assertEquals("ASHX", WoodCodes.propose("Ash 2", emptySet()))
    assertEquals("XXXX", WoodCodes.propose("42", emptySet()))
    val other = WoodCodes.propose("Olive", setOf("OLIV"))
    assertTrue(WoodCodes.isValidCustom(other) && other.length == 4, other)
    assertNotEquals("OLIV", other)
  }
}
