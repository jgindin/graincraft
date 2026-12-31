package com.gindin.graincraft.app.ui.rack

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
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

  @Test
  fun aThirdDecimalIsNotTaken() {
    val form = PieceForm(PieceDraft())
    for (typed in listOf("9", "9.", "9.5", "9.50")) {
      form.typePrice(typed)
      assertEquals(typed, form.price)
    }
    form.typePrice("9.505")
    assertEquals("9.50", form.price)
    form.typePrice(".505")
    assertEquals("9.50", form.price)
    form.typePrice("12.50")
    assertEquals("12.50", form.price)
  }

  @Test
  fun aFinishedPriceHasBothDecimals() {
    val form = PieceForm(PieceDraft())
    val finished =
      mapOf("9" to "9.00", "9." to "9.00", "9.5" to "9.50", ".5" to "0.50", "" to "", "x" to "x")
    for ((typed, shown) in finished) {
      form.typePrice(typed)
      form.finishPrice()
      assertEquals(shown, form.price, typed)
    }
  }

  @Test
  fun aPriceTooLongToCountWithIsRefused() {
    val form = PieceForm(PieceDraft())
    form.typePrice("999999999.99")
    assertEquals(99_999_999_999, form.priceHundredths)
    assertEquals(null, form.priceError)
    // A 17-digit one used as hundredths would be negative, and a 20-digit one is no Long at all.
    for (typed in listOf("1000000000", "9".repeat(17), "9".repeat(20))) {
      form.typePrice(typed)
      assertEquals(null, form.priceHundredths, typed)
      assertEquals("At most 999999999.99", form.priceError, typed)
      form.finishPrice()
      assertEquals(typed, form.price)
    }
  }
}

@OptIn(ExperimentalTestApi::class)
class PriceFieldTest {
  @Test
  fun aWholePriceGetsItsDecimalsOnLeavingTheField() = runComposeUiTest {
    val form = PieceForm(PieceDraft())
    setContent {
      Column {
        PriceField(form)
        TextEntry("Note", form.note, "piece-note") { form.note = it }
      }
    }
    val price = onNodeWithTag("piece-price")
    price.performTextInput("9")
    price.assertTextContains("9")
    onNodeWithTag("piece-note").performClick()
    price.assertTextContains("9.00")
    price.performTextReplacement("9.505")
    price.assertTextContains("9.00")
  }
}
