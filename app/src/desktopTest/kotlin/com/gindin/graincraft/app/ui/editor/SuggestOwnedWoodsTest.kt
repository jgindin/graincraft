@file:OptIn(ExperimentalTestApi::class)

package com.gindin.graincraft.app.ui.editor

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.testutil.stockPiece
import com.gindin.graincraft.app.testutil.surfaced
import com.gindin.graincraft.app.ui.lumber.HeldSearch
import com.gindin.graincraft.app.ui.lumber.LumberPlanner
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.storeWith
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewHost
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.DesignCompiler
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.withWoods
import com.gindin.graincraft.core.palette.SUGGESTIONS_PER_PAGE
import com.gindin.graincraft.core.palette.Suggestion
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.PieceSize
import com.gindin.graincraft.core.stock.PieceThickness
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.planStrips
import com.gindin.graincraft.core.stock.planStripsQuickly
import com.gindin.graincraft.core.stock.stripsOf
import com.gindin.graincraft.core.units.Nominal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val WIDE = 1400
private const val TALL = 1000
private const val WALNUT = "black-walnut"
private const val MAPLE = "hard-maple"

/** Walnut and maple enough for all of example A in those woods, and for nothing in any others. */
private val ENOUGH = PlanLumber.w + PlanLumber.map2

private fun scrapOf(wood: String) =
  stockPiece(wood, "ANY 1", wood, surfaced(inch(0, 3, 4), inch(1), inch(6)))

private fun ComposeUiTest.open() {
  onNodeWithTag("suggest-woods").performScrollTo().performClick()
  awaitTag("suggest-card-0")
}

private fun ComposeUiTest.count(tag: String) =
  onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size

private fun ComposeUiTest.cards() =
  (0 until 2 * SUGGESTIONS_PER_PAGE).count {
    count("suggest-card-$it") > 0
  }

/**
 * Waits until there are [expected] cards and each has its preview, and so its mark if it has one.
 */
private fun ComposeUiTest.awaitPreviews(expected: Int) = awaitUntil {
  cards() == expected && (0 until expected).all { count("suggest-preview-$it") == 1 }
}

private fun ComposeUiTest.marked() =
  (0 until cards()).filter {
    count("suggest-have-lumber-$it") > 0
  }

/** Opens the dialog for [design] over a rack of [pieces]. */
private fun dialog(
  pieces: List<StockPiece>,
  design: BoardDesign = PreviewExamples.a,
  profile: MutableStateFlow<ShopProfile> = MutableStateFlow(ShopProfile()),
  check: ComposeUiTest.(LiveEditor) -> Unit,
) =
  runDesktopComposeUiTest(WIDE, TALL) {
    withEditor(design, pieces = pieces, profile = profile) { editor ->
      open()
      check(editor)
    }
  }

/** The Suggest woods dialog with lumber in the rack. */
class SuggestOwnedWoodsTest {
  @Test
  fun onlyTheWoodsInTheRackAreSuggested() =
    dialog(ENOUGH) {
      awaitPreviews(SUGGESTIONS_PER_PAGE)
      onNodeWithTag("suggest-owned").performClick()
      awaitPreviews(1)
      val card = textOf("suggest-card-0")
      assertTrue("Black Walnut" in card && "Hard Maple" in card, card)
    }

  @Test
  fun aPieceOfAnySizeIsAWoodTheOwnerHas() =
    dialog(listOf(scrapOf(WALNUT), scrapOf("yellowheart"))) {
      onNodeWithTag("suggest-owned").performClick()
      awaitPreviews(1)
      assertTrue("Yellowheart" in textOf("suggest-card-0"))
      assertEquals(emptyList(), marked())
    }

  @Test
  fun aPinnedWoodTheOwnerLacksStays() =
    dialog(listOf(PlanLumber.map2)) {
      onNodeWithTag("suggest-pin-0").performClick()
      onNodeWithTag("suggest-owned").performClick()
      awaitPreviews(1)
      val card = textOf("suggest-card-0")
      assertTrue("Black Walnut" in card && "Hard Maple" in card, card)
    }

  @Test
  fun onlyABoardWithAllItsLumberIsMarked() =
    dialog(ENOUGH) {
      awaitPreviews(SUGGESTIONS_PER_PAGE)
      val walnutAndMaple =
        (0 until SUGGESTIONS_PER_PAGE).filter {
          val card = textOf("suggest-card-$it")
          "Black Walnut" in card && "Hard Maple" in card
        }
      assertEquals(1, walnutAndMaple.size)
      assertEquals(walnutAndMaple, marked())
      onNodeWithTag("suggest-have-lumber-${marked().single()}", useUnmergedTree = true)
        .assertTextEquals("You have the lumber")
    }

  @Test
  fun aBoardShortOfOneWoodIsNotMarked() =
    dialog(PlanLumber.w + PlanLumber.map1) {
      awaitPreviews(SUGGESTIONS_PER_PAGE)
      assertEquals(emptyList(), marked())
    }

  @Test
  fun withoutLumberThereIsNoSwitchAndNoMark() =
    dialog(emptyList()) {
      awaitPreviews(SUGGESTIONS_PER_PAGE)
      assertEquals(0, count("suggest-owned"))
      assertEquals(emptyList(), marked())
    }
}

/** What the dialog says when no wood fits, which must be something the owner can act on. */
class SuggestEmptyMessageTest {
  /** No wood goes with both of the first two woods, so pinning them leaves nothing to suggest. */
  private val clashing =
    PreviewExamples.b.copy(
      pattern =
        PreviewExamples.b.pattern.withWoods(listOf("bloodwood", "eastern-white-pine", WALNUT)),
    )

  private fun ComposeUiTest.awaitMessage(expected: String) {
    awaitUntil { count("suggest-empty") == 1 && textOf("suggest-empty") == expected }
    assertEquals(0, cards())
  }

  private fun ComposeUiTest.pinTheClash() {
    onNodeWithTag("suggest-pin-0").performClick()
    onNodeWithTag("suggest-pin-1").performClick()
  }

  @Test
  fun tooFewWoodsWithNothingPinnedSaysToTurnTheSwitchOff() =
    dialog(listOf(PlanLumber.wal14)) {
      onNodeWithTag("suggest-owned").performClick()
      awaitMessage("Your woods don't make a board here. Turn off Only woods I have.")
    }

  @Test
  fun tooFewWoodsWithAPinSaysItCanBeUnpinned() =
    dialog(listOf(PlanLumber.wal14)) {
      onNodeWithTag("suggest-owned").performClick()
      onNodeWithTag("suggest-pin-0").performClick()
      awaitMessage(
        "Your woods don't make a board here. Turn off Only woods I have, or unpin a wood.",
      )
    }

  @Test
  fun withTheSwitchOffOnlyThePinsAreNamed() =
    dialog(ENOUGH, clashing) {
      pinTheClash()
      awaitMessage("No wood fits the woods you pinned — unpin one")
    }

  @Test
  fun aRackThatEmptiesWithTheSwitchOnLeavesOnlyThePinsNamed() =
    dialog(ENOUGH, clashing) { editor ->
      onNodeWithTag("suggest-owned").performClick()
      pinTheClash()
      awaitMessage(
        "Your woods don't make a board here. Turn off Only woods I have, or unpin a wood.",
      )

      runOnIdle {
        ENOUGH.forEach { piece ->
          editor.rack.update { it.remove(piece.id, RemovalReason.USED, "", 1) }
        }
      }

      awaitMessage("No wood fits the woods you pinned — unpin one")
    }
}

/** The dialog while the rack or the shop profile changes under it. */
class SuggestLumberChangesTest {
  @Test
  fun marksAndWoodsFollowTheRack() =
    dialog(ENOUGH) { editor ->
      onNodeWithTag("suggest-owned").performClick()
      awaitPreviews(1)
      assertEquals(listOf(0), marked())

      runOnIdle { editor.rack.update { it.remove("wal14", RemovalReason.USED, "", 1) } }
      awaitUntil { marked().isEmpty() }
      awaitPreviews(1)
      assertEquals(emptyList(), marked())

      runOnIdle { editor.rack.update { it.restore("wal14") } }
      awaitUntil { marked() == listOf(0) }

      runOnIdle { editor.rack.update { it.remove("map2", RemovalReason.USED, "", 1) } }
      awaitTag("suggest-empty")
    }

  @Test
  fun anEmptiedRackHidesTheSwitchAndStopsLimiting() =
    dialog(ENOUGH) { editor ->
      onNodeWithTag("suggest-owned").performClick()
      awaitPreviews(1)

      runOnIdle {
        ENOUGH.forEach { piece ->
          editor.rack.update { it.remove(piece.id, RemovalReason.USED, "", 1) }
        }
      }

      awaitPreviews(SUGGESTIONS_PER_PAGE)
      assertEquals(0, count("suggest-owned"))
      assertEquals(emptyList(), marked())
    }

  @Test
  fun aRackThatLocksHidesTheSwitchAndStopsLimiting() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val editor = LiveEditor(PreviewExamples.a, store = storeWith(ENOUGH))
      val locked = mutableStateOf(false)
      try {
        setContent {
          val lumber by editor.lumber.state.collectAsState()
          EditorHost(editor.viewModel, lumber = lumber.takeUnless { locked.value })
        }
        awaitUntil {
          onAllNodes(hasTestTag("suggest-woods") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        open()
        awaitTag("suggest-owned")
        onNodeWithTag("suggest-owned").performClick()
        awaitPreviews(1)

        locked.value = true
        awaitPreviews(SUGGESTIONS_PER_PAGE)
        assertEquals(0, count("suggest-owned"))

        locked.value = false
        awaitPreviews(1)
        onNodeWithTag("suggest-owned").assertIsOn()
      } finally {
        editor.close()
      }
    }

  @Test
  fun marksFollowTheShopProfile() {
    val rough = PieceSize(PieceThickness.Rough(Nominal.EIGHT_QUARTER), inch(8), inch(60))
    val pieces =
      listOf(
        stockPiece("w", "WAL 1", WALNUT, rough),
        stockPiece("m", "MAP 1", MAPLE, rough),
      )
    val profile = MutableStateFlow(ShopProfile())
    dialog(pieces, profile = profile) {
      awaitPreviews(SUGGESTIONS_PER_PAGE)
      assertEquals(1, marked().size)

      profile.value = ShopProfile(roughEdgeAllowance = inch(7))
      awaitUntil { marked().isEmpty() }
      awaitPreviews(SUGGESTIONS_PER_PAGE)
      assertEquals(emptyList(), marked())
    }
  }
}

/** A card's mark while what it was made from is changing. */
class SuggestionCardTest {
  @Test
  fun aMarkMadeFromEarlierInputsGoesBeforeTheNextIsReady() =
    runDesktopComposeUiTest(WIDE, TALL) {
      val board = PreviewExamples.compile(PreviewExamples.a)
      val first = SuggestInputs(board, ShopProfile(), ENOUGH)
      val inputs = mutableStateOf(first)
      // Only the first inputs' preview is ever ready.
      val never = CompletableDeferred<SuggestionPreview>()
      val suggestion =
        Suggestion(listOf(WALNUT, MAPLE), 0.0, 0.0, 0.0, lowContrast = false, "", agingNote = null)
      setContent {
        PreviewHost {
          val now = inputs.value
          SuggestWoodsDialog(
            inputs = now,
            current = suggestion.woods,
            woods = PreviewExamples.woods,
            suggest = { _, _, _, _ -> listOf(suggestion) },
            previews = {
              flow {
                emit(
                  if (now == first) SuggestionPreview(PatternThumbnail.Board(board.layout), true)
                  else never.await(),
                )
              }
            },
            onApply = {},
            onDismiss = {},
          )
        }
      }
      val changes =
        listOf(
          first.copy(profile = ShopProfile(roughEdgeAllowance = inch(4))),
          first.copy(pieces = PlanLumber.w),
          first.copy(board = PreviewExamples.compile(PreviewExamples.b)),
        )
      for (change in changes) {
        inputs.value = first
        awaitUntil { marked() == listOf(0) }
        inputs.value = change
        waitForIdle()
        assertEquals(emptyList(), marked())
      }
    }
}

/** A suggestion's lumber is judged as the library would judge the board once it has those woods. */
class SuggestionLumberTest {
  @Test
  fun agreesWithTheLibraryUnderTheShopProfileOfTheMoment() = runTest {
    val inputs = EditorInputs()
    val vm = editor(PreviewExamples.a, inputs)
    val profiles = listOf(ShopProfile(), ShopProfile(roughEdgeAllowance = inch(4)))
    val judged = profiles.map { profile ->
      inputs.profile.value = profile
      listOf(listOf(WALNUT, MAPLE), listOf(MAPLE, WALNUT), listOf(WALNUT, "yellowheart")).map {
        val preview = vm.woodSuggester.previews(it, ENOUGH).last()
        assertIs<PatternThumbnail.Board>(preview.board)
        assertEquals(libraryCanBuild(it, profile), preview.haveLumber, "$it")
        preview.haveLumber
      }
    }
    assertTrue(judged[0][0])
    assertFalse(judged[1][0])
    assertFalse(judged[0][2])
  }

  private suspend fun libraryCanBuild(woods: List<String>, profile: ShopProfile): Boolean {
    val a = PreviewExamples.a
    val design = a.copy(pattern = a.pattern.withWoods(woods))
    val result = DesignCompiler.compile(design, PreviewExamples.woods, profile, inchFormatter)
    val parts = stripsOf(assertIs<CompileResult.Ok>(result).compiled.cutList)
    return planStrips(parts, ENOUGH, profile).shopping.nothingToBuy
  }

  /** The board shows at once, and its mark once the longer search has found the lumber. */
  @Test
  fun theMarkWaitsForTheLongerSearchButTheBoardDoesNot() = runTest {
    val search = HeldSearch()
    val blind =
      LumberPlanner(
        quick = { parts, _, shop ->
          planStripsQuickly(parts, emptyList(), shop).copy(isBest = false)
        },
        full = { parts, pieces, shop, trying -> search.planner.plan(parts, pieces, shop, trying) },
      )
    val vm = editor(PreviewExamples.a, lumberPlanner = blind)
    val made = mutableListOf<SuggestionPreview>()
    val previews = launch {
      vm.woodSuggester.previews(listOf(WALNUT, MAPLE), ENOUGH).collect { made += it }
    }
    runCurrent()
    assertEquals(listOf(false), made.map { it.haveLumber })
    assertIs<PatternThumbnail.Board>(made.single().board)

    search.goOn(ENOUGH.size)
    previews.join()

    assertEquals(listOf(false, true), made.map { it.haveLumber })
  }

  @Test
  fun aBoardThatCannotBeBuiltHasNoLumber() = runTest {
    val vm = editor(PreviewExamples.a)
    val preview = vm.woodSuggester.previews(listOf("no-such-wood", MAPLE), ENOUGH).last()
    assertIs<PatternThumbnail.Unavailable>(preview.board)
    assertFalse(preview.haveLumber)
  }
}

/** What the dialog asks for, and which answers it takes. */
@OptIn(ExperimentalCoroutinesApi::class)
class SuggestWoodsStateTest {
  private class Asked(val only: Set<String>?, val page: Int) {
    val answer = CompletableDeferred<List<Suggestion>>()
  }

  private val asked = mutableListOf<Asked>()

  private fun model(owned: Set<String> = setOf(WALNUT)) =
    SuggestWoodsState(listOf(WALNUT, MAPLE), owned) { _, _, page, only ->
      Asked(only, page).also { asked += it }.answer.await()
    }

  private fun page(name: String) =
    List(SUGGESTIONS_PER_PAGE) {
      Suggestion(listOf(name), 0.0, 0.0, 0.0, lowContrast = false, reason = "", agingNote = null)
    }

  private fun TestScope.answer(model: SuggestWoodsState, suggestions: List<Suggestion>) {
    backgroundScope.launch { model.load() }
    runCurrent()
    asked.last().answer.complete(suggestions)
    runCurrent()
  }

  @Test
  fun turningTheSwitchOnStartsAgainFromTheFirstPage() = runTest {
    val model = model()
    answer(model, page("a"))
    model.more()
    answer(model, page("b"))
    model.selected = 5
    assertEquals(2 * SUGGESTIONS_PER_PAGE, model.shown.size)

    model.limitToOwned(true)

    assertEquals(emptyList(), model.shown)
    assertEquals(0, model.selected)
    assertFalse(model.loaded)
    answer(model, page("c"))
    assertEquals(setOf(WALNUT), asked.last().only)
    assertEquals(0, asked.last().page)
    assertEquals(page("c"), model.shown)
  }

  @Test
  fun ownedWoodsThatChangeStartAgainOnlyWhileTheyLimit() = runTest {
    val model = model()
    answer(model, page("a"))

    model.updateOwned(setOf(MAPLE))
    assertEquals(page("a"), model.shown)
    assertNull(asked.last().only)

    model.limitToOwned(true)
    answer(model, page("b"))
    val key = model.key
    model.updateOwned(setOf(MAPLE))
    assertEquals(page("b"), model.shown)
    assertEquals(key, model.key)

    model.updateOwned(setOf(MAPLE, WALNUT))
    assertEquals(emptyList(), model.shown)
    answer(model, page("c"))
    assertEquals(setOf(MAPLE, WALNUT), asked.last().only)

    model.updateOwned(emptySet())
    answer(model, page("d"))
    assertNull(asked.last().only)
  }

  @Test
  fun anAnswerToAnEarlierQuestionIsNotShown() = runTest {
    val model = model()
    backgroundScope.launch { model.load() }
    runCurrent()

    model.limitToOwned(true)
    asked.single().answer.complete(page("old"))
    runCurrent()

    assertEquals(emptyList(), model.shown)
    assertFalse(model.loaded)
  }
}
