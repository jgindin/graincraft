package com.gindin.graincraft.app.ui.library

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.gindin.graincraft.app.ui.theme.GrainCraftTheme
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.DesignCompiler
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.EdgeTreatments
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.PatternKind
import com.gindin.graincraft.core.design.modes
import com.gindin.graincraft.core.design.startingPattern
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.FractionPrecision
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.LengthUnit
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals

private val FORMATTER = UnitFormatter(LengthUnit.INCH, FractionPrecision.SIXTEENTH)

/** The new-design dialog's three grains and the patterns each allows. */
@OptIn(ExperimentalTestApi::class)
class NewDesignDialogTest {
  @Test
  fun faceGrainOffersStripesAndBookmatch() = runComposeUiTest {
    val created = mutableListOf<Pair<GrainMode, PatternKind>>()
    setContent {
      GrainCraftTheme(false) {
        NewDesignDialog(onCreate = { _, mode, kind, _ -> created += mode to kind }, onDismiss = {})
      }
    }
    onNodeWithTag("new-pattern-bookmatch").assertIsNotEnabled()
    onNodeWithTag("new-grain-face").performClick()
    // The checkerboard can't be face grain, so the choice moves to stripes.
    onNodeWithTag("new-pattern-stripes").assertIsEnabled().assertIsSelected()
    onNodeWithTag("new-pattern-bookmatch").assertIsEnabled()
    PatternKind.entries
      .filter { it != PatternKind.STRIPES && it != PatternKind.BOOKMATCH }
      .forEach { onNodeWithTag("new-pattern-${it.name.lowercase()}").assertIsNotEnabled() }

    onNodeWithTag("new-pattern-bookmatch").performClick()
    onNodeWithTag("new-name").performTextInput("Serving board")
    onNodeWithTag("new-create").performClick()
    assertEquals(listOf(GrainMode.FACE_GRAIN to PatternKind.BOOKMATCH), created)

    // Back to end grain, the bookmatch can't stay chosen.
    onNodeWithTag("new-grain-end").performClick()
    onNodeWithTag("new-pattern-bookmatch").assertIsNotEnabled()
    onNodeWithTag("new-create").performClick()
    assertEquals(GrainMode.END_GRAIN to PatternKind.STRIPES, created.last())
  }

  @Test
  fun theCustomSizeIsOneRowOfFullHeightFields() =
    runDesktopComposeUiTest(1280, 800) {
      setContent { GrainCraftTheme(false) { NewDesignDialog({ _, _, _, _ -> }, {}) } }
      onNodeWithTag("new-size-custom").performClick()
      val (length, width, thickness) =
        listOf("length", "width", "thickness").map {
          onNodeWithTag("new-custom-$it").getUnclippedBoundsInRoot()
        }
      assertEquals(length.top, thickness.top)
      assertEquals(length.top, width.top)
      onNodeWithTag("new-custom-thickness").assertIsDisplayed().assertHeightIsAtLeast(56.dp)
    }

  @Test
  fun aShortWindowScrollsToTheCustomSizeInsteadOfSquashingIt() =
    runDesktopComposeUiTest(1280, 480) {
      setContent { GrainCraftTheme(false) { NewDesignDialog({ _, _, _, _ -> }, {}) } }
      onNodeWithTag("new-size-custom").performScrollTo().performClick()
      onNodeWithTag("new-custom-thickness")
        .performScrollTo()
        .assertIsDisplayed()
        .assertHeightIsAtLeast(56.dp)
    }

  @Test
  fun theSizesSitSideBySide() =
    runDesktopComposeUiTest(1280, 800) {
      setContent { GrainCraftTheme(false) { NewDesignDialog({ _, _, _, _ -> }, {}) } }
      val tops =
        sizePresets(GrainMode.END_GRAIN)
          .filter { it.size != null }
          .map {
            onNodeWithTag("new-size-${it.tag}").getUnclippedBoundsInRoot().top
          }
      assertEquals(1, tops.distinct().size, "tops were $tops")
    }

  /** A preset is a board the default shop can build, whatever the dialog lets the user pick. */
  @Test
  fun everyPresetBuildsInEveryPatternOfItsGrain() {
    val woods = Woods(emptyList())
    val failures = mutableListOf<String>()
    for (mode in GrainMode.entries) {
      val sizes = sizePresets(mode).mapNotNull { it.size }
      assertEquals(3, sizes.size, "$mode")
      for (size in sizes) {
        for (kind in PatternKind.entries.filter { mode in it.modes }) {
          val design =
            BoardDesign(
              id = "preset",
              name = "Preset",
              revision = 1,
              updatedAtMillis = 0,
              grainMode = mode,
              finished = size,
              pattern = startingPattern(kind),
              edges = EdgeTreatments(),
            )
          val result = DesignCompiler.compile(design, woods, ShopProfile(), FORMATTER)
          if (result is CompileResult.Failed) {
            failures +=
              "$mode $kind ${size.length.inches} x ${size.width.inches} x " +
                "${size.thickness.inches}: ${result.errors}"
          }
        }
      }
    }
    assertEquals(emptyList(), failures)
  }

  @Test
  fun aPresetKeepsItsPlaceWhenTheGrainChanges() = runComposeUiTest {
    val created = mutableListOf<Dimensions>()
    setContent {
      GrainCraftTheme(false) {
        NewDesignDialog(onCreate = { _, _, _, size -> created += size }, onDismiss = {})
      }
    }
    onNodeWithTag("new-name").performTextInput("Serving board")
    onNodeWithTag("new-grain-face").performClick()
    onNodeWithTag("new-size-18x11").assertIsSelected()
    onNodeWithTag("new-create").performClick()
    onNodeWithTag("new-size-12x8").performClick()
    onNodeWithTag("new-create").performClick()
    onNodeWithTag("new-grain-end").performClick()
    onNodeWithTag("new-size-24x16").assertIsSelected()
    onNodeWithTag("new-create").performClick()
    assertEquals(
      listOf(
        Dimensions(Length.inches(18), Length.inches(11), Length.inches(0, 3, 4)),
        Dimensions(Length.inches(12), Length.inches(8), Length.inches(0, 5, 8)),
        Dimensions(Length.inches(24), Length.inches(16), Length.inches(1, 3, 4)),
      ),
      created,
    )
  }

  @Test
  fun halfInchCustomThicknessOnlyForFaceGrain() = runComposeUiTest {
    val created = mutableListOf<Pair<GrainMode, Dimensions>>()
    setContent {
      GrainCraftTheme(false) {
        NewDesignDialog(onCreate = { _, mode, _, size -> created += mode to size }, onDismiss = {})
      }
    }
    onNodeWithTag("new-name").performTextInput("Cheese board")
    onNodeWithTag("new-size-custom").performClick()
    onNodeWithTag("new-custom-length").performTextInput("12")
    onNodeWithTag("new-custom-width").performTextInput("8")
    onNodeWithTag("new-custom-thickness").performTextInput("1/2")

    // End grain, the default, starts at 3/4".
    onNodeWithText("Use 3/4\" to 3\"").assertExists()
    onNodeWithTag("new-create").assertIsNotEnabled()

    onNodeWithTag("new-grain-face").performClick()
    onNodeWithText("Use 3/4\" to 3\"").assertDoesNotExist()
    onNodeWithTag("new-create").assertIsEnabled().performClick()
    assertEquals(
      listOf(
        GrainMode.FACE_GRAIN to
          Dimensions(Length.inches(12), Length.inches(8), Length.inches(0, 1, 2)),
      ),
      created,
    )
  }
}
