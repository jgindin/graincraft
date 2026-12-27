package com.jaygindin.graincraft.app.viewer

import com.jaygindin.graincraft.app.ui.editor.customWood
import com.jaygindin.graincraft.app.ui.editor.inchFormatter
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.compile.DesignCompiler
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.FractionPrecision
import com.jaygindin.graincraft.core.units.LengthUnit
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** Holds what is dispatched to it until [release], so a test can look before the work is done. */
private class HeldDispatcher : CoroutineDispatcher() {
  private val held = mutableListOf<Runnable>()

  override fun dispatch(context: CoroutineContext, block: Runnable) {
    held += block
  }

  fun release() = held.toList().forEach { it.run() }
}

@OptIn(ExperimentalCoroutinesApi::class)
abstract class BoardViewModelBase {
  protected val woods = MutableStateFlow(Woods(emptyList()))
  protected val profile = MutableStateFlow(ShopProfile())
  protected val formatter = MutableStateFlow(inchFormatter)
  protected val outsideChanges = MutableStateFlow(0)
  protected var stored: BoardDesign? = null
  protected val profilesCompiled = mutableListOf<ShopProfile>()
  protected val formattersCompiled = mutableListOf<UnitFormatter>()

  protected fun TestScope.viewer(
    design: BoardDesign?,
    compiler: CoroutineDispatcher = StandardTestDispatcher(testScheduler),
  ): BoardViewModel {
    stored = design
    val vm =
      BoardViewModel(
        load = { stored },
        outsideChanges = outsideChanges,
        woods = woods,
        profile = profile,
        formatter = formatter,
        compileDispatcher = compiler,
        scope = backgroundScope,
        compile = { d, w, p, f ->
          profilesCompiled += p
          formattersCompiled += f
          DesignCompiler.compile(d, w, p, f)
        },
      )
    runCurrent()
    return vm
  }

  protected fun BoardViewModel.ready() = assertIs<BoardUiState.Ready>(state.value)
}

@OptIn(ExperimentalCoroutinesApi::class)
class BoardViewModelTest : BoardViewModelBase() {
  @Test
  fun aDesignIsCompiledForViewing() = runTest {
    val ready = viewer(PreviewExamples.a).ready()
    assertEquals(PreviewExamples.a, ready.design)
    assertIs<CompileResult.Ok>(ready.compile)
  }

  @Test
  fun compilingRunsOnTheGivenDispatcher() = runTest {
    val compiler = HeldDispatcher()
    val vm = viewer(PreviewExamples.a, compiler)
    assertEquals(BoardUiState.Loading, vm.state.value)
    compiler.release()
    runCurrent()
    vm.ready()
  }

  @Test
  fun aMissingDesignIsGone() = runTest {
    assertEquals(BoardUiState.Gone, viewer(null).state.value)
  }

  @Test
  fun aDesignThatCannotBeBuiltKeepsItsErrors() = runTest {
    val broken = PreviewExamples.a.copy(finished = Dimensions(inch(0), inch(12), inch(1)))
    assertIs<CompileResult.Failed>(viewer(broken).ready().compile)
  }

  @Test
  fun aChangedShopProfileCompilesAgain() = runTest {
    viewer(PreviewExamples.a)
    val changed = ShopProfile(kerf = inch(0, 1, 4))
    profile.value = changed
    runCurrent()
    assertEquals(listOf(ShopProfile(), changed), profilesCompiled)
  }

  @Test
  fun changedUnitsCompileAgain() = runTest {
    viewer(PreviewExamples.a)
    val metric = UnitFormatter(LengthUnit.MILLIMETRE, FractionPrecision.SIXTEENTH)
    formatter.value = metric
    runCurrent()
    assertEquals(listOf(inchFormatter, metric), formattersCompiled)
  }

  @Test
  fun changedWoodsShowInTheBoard() = runTest {
    val vm = viewer(PreviewExamples.a)
    woods.value = Woods(listOf(customWood("mystery")))
    runCurrent()
    assertNotNull(vm.ready().woods.byId("mystery"))
  }

  @Test
  fun theDesignsOwnCustomWoodsAreKnown() = runTest {
    val design = PreviewExamples.a.copy(embeddedCustomWoods = listOf(customWood("mystery")))
    assertNotNull(viewer(design).ready().woods.byId("mystery"))
  }
}

/** An open board while syncs change the files. */
@OptIn(ExperimentalCoroutinesApi::class)
class BoardViewModelSyncTest : BoardViewModelBase() {
  @Test
  fun aBoardChangedByASyncShowsTheChange() = runTest {
    val vm = viewer(PreviewExamples.a)
    stored = PreviewExamples.a.copy(name = "Renamed on the desktop")
    outsideChanges.value++
    runCurrent()
    assertEquals("Renamed on the desktop", vm.ready().design.name)
  }

  @Test
  fun aSyncOfSomethingElseDoesNotCompileTheBoardAgain() = runTest {
    viewer(PreviewExamples.a)
    outsideChanges.value++
    runCurrent()
    assertEquals(1, profilesCompiled.size)
  }

  @Test
  fun aBoardTrashedByASyncIsGone() = runTest {
    val vm = viewer(PreviewExamples.a)
    stored = null
    outsideChanges.value++
    runCurrent()
    assertEquals(BoardUiState.Gone, vm.state.value)
  }
}
