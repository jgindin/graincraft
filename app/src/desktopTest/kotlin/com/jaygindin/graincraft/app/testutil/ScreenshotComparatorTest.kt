package com.jaygindin.graincraft.app.testutil

import com.dropbox.differ.Color
import com.dropbox.differ.Image
import kotlin.test.Test
import kotlin.test.assertEquals

class ScreenshotComparatorTest {
  private val blank = TestImage { _, _ -> WHITE }

  private fun differences(changed: Image) =
    ScreenshotComparator.compare(blank, changed).pixelDifferences

  /** The first [count] pixels, row by row, in [color]. */
  private fun changedPixels(count: Int, color: Color) = TestImage { x, y ->
    if (y * WIDTH + x < count) color else WHITE
  }

  @Test fun identicalImagesHaveNoDifferences() = assertEquals(0, differences(blank))

  @Test
  fun aBadgeSizedElementIsADifferenceInAnEditorWindow() {
    val badge = TestImage { x, y -> if (x in 1350..1379 && y in 70..85) RED else WHITE }
    assertEquals(480, differences(badge))
  }

  @Test
  fun clearlyChangedPixelsAreNoiseUpToTheirLimit() {
    val limit = ScreenshotComparator.MAX_CLEARLY_CHANGED_PIXELS
    assertEquals(0, differences(changedPixels(limit, RED)))
    assertEquals(limit + 1, differences(changedPixels(limit + 1, RED)))
  }

  @Test
  fun faintlyChangedPixelsAreNoiseUpToAShareOfTheWindow() {
    val limit = 1260
    assertEquals(0, differences(changedPixels(limit, FAINT)))
    assertEquals(limit + 1, differences(changedPixels(limit + 1, FAINT)))
  }

  private class TestImage(private val pixel: (Int, Int) -> Color) : Image {
    override val width = WIDTH
    override val height = HEIGHT

    override fun getPixel(x: Int, y: Int) = pixel(x, y)
  }

  private companion object {
    /** The editor's screenshot window. */
    const val WIDTH = 1400
    const val HEIGHT = 900
    val WHITE = Color(255, 255, 255)
    val RED = Color(186, 26, 26)

    /** Ten levels off white in each channel, as at the edge of a shadow. */
    val FAINT = Color(245, 245, 245)
  }
}
