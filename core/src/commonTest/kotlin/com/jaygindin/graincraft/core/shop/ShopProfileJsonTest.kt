package com.jaygindin.graincraft.core.shop

import com.jaygindin.graincraft.core.design.WorkspaceJson
import com.jaygindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShopProfileJsonTest {
  @Test
  fun missingBandsawKeysTakeDefaults() {
    val old = """{"kerf": 1587500, "glue": "Hide glue"}"""
    val p = WorkspaceJson.json.decodeFromString(ShopProfile.serializer(), old)
    assertEquals(Length.inches(6), p.resawMaxHeight)
    assertEquals(Length.inches(0, 1, 16), p.bandsawKerf)
    assertEquals(Length.inches(0, 1, 32), p.resawCleanup)
    assertEquals("Hide glue", p.glue)
  }

  @Test
  fun bandsawRoundTrips() {
    for (resaw in listOf(Length.inches(12), null)) {
      val p =
        ShopProfile(
          resawMaxHeight = resaw,
          bandsawKerf = Length.inches(0, 3, 32),
          resawCleanup = Length.inches(0, 1, 16),
        )
      val text = WorkspaceJson.json.encodeToString(ShopProfile.serializer(), p)
      val back = WorkspaceJson.json.decodeFromString(ShopProfile.serializer(), text)
      assertEquals(p, back)
      if (resaw == null) assertNull(back.resawMaxHeight)
    }
  }
}
