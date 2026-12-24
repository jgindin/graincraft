package com.jaygindin.graincraft.core.sync

import com.jaygindin.graincraft.core.design.WorkspaceJson
import com.jaygindin.graincraft.core.shop.ShopProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

class ShopTablesTest {
  @Test
  fun everyTableInTheShopProfileIsCombinedByEntry() {
    val saved =
      WorkspaceJson.json.encodeToJsonElement(ShopProfile.serializer(), ShopProfile()).jsonObject
    assertEquals(saved.filterValues { it is JsonObject }.keys, SHOP_TABLES)
  }
}
