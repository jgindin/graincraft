package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.Strip
import kotlin.test.Test

private const val WIDE = 1400
private const val TALL = 900

/** The Issues tab's badge counts every card it lists, so one is seen with Build open first. */
@OptIn(ExperimentalTestApi::class)
class IssuesBadgeTest {
  private fun stripes(vararg species: String) =
    PreviewExamples.a.copy(
      grainMode = GrainMode.EDGE_GRAIN,
      finished = Dimensions(inch(16), inch(10, 1, 2), inch(1, 1, 4)),
      pattern = PatternSpec.Stripes(species.map { Strip(it, inch(1, 1, 2)) }),
    )

  @Test
  fun aWarningShowsTheCountOnTheIssuesTab() =
    runDesktopComposeUiTest(WIDE, TALL) {
      // End grain red oak is the one avoid issue; the badge opens with Build showing.
      val endGrainRedOak =
        stripes("black-walnut", "red-oak", "hard-maple").copy(grainMode = GrainMode.END_GRAIN)
      withEditor(endGrainRedOak) {
        awaitUntil { badge().fetchSemanticsNodes().isNotEmpty() }
        badge().assertCountEquals(1)
        onNodeWithTag("tab-issues").assertTextEquals("Issues", "1")
        onNodeWithTag("tab-issues").performClick()
        awaitTag("issue-SPECIES_NOT_SUITABLE")
      }
    }

  @Test
  fun theBadgeCountsTheErrorsListedNotTheLastGoodCompilesWarnings() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val endGrainRedOak =
        stripes("black-walnut", "red-oak", "hard-maple").copy(grainMode = GrainMode.END_GRAIN)
      withEditor(endGrainRedOak) {
        awaitUntil { badge().fetchSemanticsNodes().isNotEmpty() }
        // A length the board cannot be built at: the stale red oak warning must not count.
        onNodeWithTag("dim-length").performTextReplacement("40")
        onNodeWithTag("tab-issues").performClick()
        awaitTag("issue-error-0")
        val listed =
          onAllNodes(hasTestTag("issue-error-0") or hasTestTag("issue-error-1"))
            .fetchSemanticsNodes()
            .size
        onNodeWithTag("issue-SPECIES_NOT_SUITABLE").assertDoesNotExist()
        onNodeWithTag("tab-issues").assertTextEquals("Issues", listed.toString())
      }
    }

  @Test
  fun aCleanDesignShowsNoBadge() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(PreviewExamples.a) {
        onNodeWithTag("tab-issues").performClick()
        awaitTag("issues-none")
        onNodeWithTag("tab-issues-badge", useUnmergedTree = true).assertDoesNotExist()
      }
    }

  @Test
  fun anInfoOnlyDesignShowsAQuietBadgeWithItsCount() =
    runDesktopComposeUiTest(WIDE, TALL) {
      withEditor(stripes("african-padauk", "hard-maple", "african-padauk")) {
        awaitUntil { badge().fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("tab-issues").performClick()
        awaitTag("issue-COLOR_BLEED")
        // Every card the tab lists counts, the notes as much as the warnings.
        val listed =
          onAllNodes(hasTestTag("issue-COLOR_BLEED") or hasTestTag("fit-note-0"))
            .fetchSemanticsNodes()
            .size
        onNodeWithTag("tab-issues").assertTextEquals("Issues", listed.toString())
        badge().assertCountEquals(1)
        onNodeWithTag("tab-issues-badge", useUnmergedTree = true)
          .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "note"))
      }
    }

  @Test
  fun aWarningBadgeSaysWarning() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val endGrainRedOak =
        stripes("black-walnut", "red-oak", "hard-maple").copy(grainMode = GrainMode.END_GRAIN)
      withEditor(endGrainRedOak) {
        awaitUntil { badge().fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("tab-issues-badge", useUnmergedTree = true)
          .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "warning"))
      }
    }
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.badge() = onAllNodesWithTag("tab-issues-badge", useUnmergedTree = true)
