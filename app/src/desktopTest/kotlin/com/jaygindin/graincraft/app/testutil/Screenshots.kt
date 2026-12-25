package com.jaygindin.graincraft.app.testutil

import com.dropbox.differ.Image
import com.dropbox.differ.ImageComparator
import com.dropbox.differ.Mask
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions

/** The default window size, which every golden is taken at. */
const val SCREENSHOT_WIDTH = 1280
const val SCREENSHOT_HEIGHT = 800

/** A version that never changes, so goldens do not move with every release. */
const val SCREENSHOT_VERSION = "1.0"

/**
 * Tells rendering noise from a changed screen, and reports no differences for noise.
 *
 * A share of the window alone cannot do this: 0.1% of a 1400 × 900 editor is 1260 pixels, and a
 * whole count badge is about 570. Noise and content differ in strength instead. A shadow or an
 * anti-aliased edge moves many pixels a little, while an element that comes or goes changes its
 * pixels a lot, so clearly changed pixels have a small limit of their own, a count that does not
 * grow with the window. The share still catches a faint change over a wide area.
 */
object ScreenshotComparator : ImageComparator {
  /** The colour distance (0 to 2) past which a pixel has changed at all; Roborazzi's default. */
  private const val ANY_CHANGE = 0.007f

  /** The colour distance past which a pixel has clearly changed, about 25 of 255 levels. */
  private const val CLEAR_CHANGE = 0.1f

  /** The share of the window that may change at all. */
  const val MAX_CHANGED_SHARE = 0.001f

  /** Twice the clear changes that shadow noise makes, and a tenth of those a badge makes. */
  const val MAX_CLEARLY_CHANGED_PIXELS = 50

  private val anyChange = SimpleImageComparator(maxDistance = ANY_CHANGE)
  private val clearChange = SimpleImageComparator(maxDistance = CLEAR_CHANGE)

  override fun compare(left: Image, right: Image, diff: Mask?): ImageComparator.ComparisonResult {
    val changed = anyChange.compare(left, right, diff)
    val clearlyChanged = clearChange.compare(left, right).pixelDifferences
    val isNoise =
      changed.pixelDifferences <= changed.pixelCount * MAX_CHANGED_SHARE &&
        clearlyChanged <= MAX_CLEARLY_CHANGED_PIXELS
    return if (isNoise) changed.copy(pixelDifferences = 0) else changed
  }
}

/** Any difference that [ScreenshotComparator] reports fails the screenshot. */
@OptIn(ExperimentalRoborazziApi::class)
val screenshotOptions =
  RoborazziOptions(
    compareOptions =
      RoborazziOptions.CompareOptions(
        changeThreshold = 0f,
        imageComparator = ScreenshotComparator,
      ),
  )
