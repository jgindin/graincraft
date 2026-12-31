package com.gindin.graincraft.app.ui.rack

import kotlin.test.Test
import kotlin.test.assertEquals

class PieceFormTest {
  @Test
  fun aPriceNeedsNoDigitBeforeThePoint() {
    val form = PieceForm(PieceDraft())
    val prices = mapOf("9.50" to 950L, "9" to 900L, ".5" to 50L, ".05" to 5L, "." to null)
    for ((typed, hundredths) in prices) {
      form.price = typed
      assertEquals(hundredths, form.priceHundredths, typed)
      assertEquals(hundredths == null, form.priceError != null, typed)
    }
  }
}
