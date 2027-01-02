package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.RackStore
import com.gindin.graincraft.app.data.SharedRack
import com.gindin.graincraft.app.testutil.FakeFileDialogs
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.ui.editor.EditorInputs
import com.gindin.graincraft.app.ui.editor.EditorViewModel
import com.gindin.graincraft.app.ui.editor.advance
import com.gindin.graincraft.app.ui.editor.editor
import com.gindin.graincraft.app.ui.editor.exportPacket
import com.gindin.graincraft.app.ui.editor.inchFormatter
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.rack.sharedRack
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.packet.PacketLumber
import com.gindin.graincraft.core.packet.ShopPacketExporter
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.inRack
import com.gindin.graincraft.core.stock.leftoversOf
import com.gindin.graincraft.core.stock.notPlannedText
import com.gindin.graincraft.core.stock.planLumber
import com.gindin.graincraft.core.stock.shoppingFor
import com.gindin.graincraft.core.stock.stripsOf
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** The editor's packet plans the design, the rack and the shop as they are when it is made. */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorPacketLumberTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  private val wider =
    PreviewExamples.a.let { it.copy(finished = it.finished.copy(width = inch(14))) }

  private fun packet(
    design: BoardDesign,
    pieces: List<StockPiece>,
    profile: ShopProfile = ShopProfile(),
  ): String {
    val compiled = PreviewExamples.compile(design)
    val plan = planLumber(stripsOf(compiled.cutList), pieces, profile)
    val lumber =
      PacketLumber(
        plan,
        Rack(pieces).leftoversOf(plan, profile),
        shoppingFor(plan.unplaced, profile),
        held = false,
        offer = null,
        notPlannedText(plan.unplaced, pieces.map { it.woodId }.toSet(), PreviewExamples.woods),
      )
    return ShopPacketExporter.html(compiled, PreviewExamples.woods, profile, inchFormatter, lumber)
  }

  private suspend fun TestScope.export(vm: EditorViewModel, rack: SharedRack): String {
    val dialogs = FakeFileDialogs()
    val export = async { vm.exportPacket(rack, dialogs) }
    advance(1_000)
    export.await()
    return dialogs.saves.single().contents
  }

  @Test
  fun aDesignJustChangedIsPlannedAsItIsNow() = runTest {
    val vm = editor(PreviewExamples.a)
    val rack = sharedRack(storeWith(PlanLumber.w))

    vm.edit { wider.copy(id = it.id, name = it.name) }

    assertEquals(packet(wider, PlanLumber.w), export(vm, rack))
  }

  @Test
  fun aPieceJustRemovedIsNotPlanned() = runTest {
    val vm = editor(PreviewExamples.a)
    val rack = sharedRack(storeWith(PlanLumber.w))

    rack.update { it.remove("wal9", RemovalReason.USED, "", 42L) }

    assertEquals(packet(PreviewExamples.a, listOf(PlanLumber.wal14)), export(vm, rack))
  }

  @Test
  fun theShopProfileIsTheOneFollowed() = runTest {
    val inputs = EditorInputs()
    val thick = ShopProfile(roughEdgeAllowance = inch(1))
    inputs.profile.value = thick
    val vm = editor(PreviewExamples.a, inputs)

    val page = export(vm, sharedRack(storeWith(PlanLumber.w)))

    assertEquals(packet(PreviewExamples.a, PlanLumber.w, thick), page)
  }

  @Test
  fun aRackStillLoadingIsWaitedFor() = runTest {
    val reading = CompletableDeferred<Unit>()
    val inner = storeWith(PlanLumber.w)
    val store =
      object : RackStore by inner {
        override suspend fun loadRack(): RackLoad {
          reading.await()
          return inner.loadRack()
        }
      }
    val vm = editor(PreviewExamples.a)
    val dialogs = FakeFileDialogs()
    val export = async { vm.exportPacket(sharedRack(store), dialogs) }
    runCurrent()
    assertTrue(dialogs.saves.isEmpty())

    reading.complete(Unit)
    export.await()

    assertEquals(packet(PreviewExamples.a, PlanLumber.w), dialogs.saves.single().contents)
  }

  /** Nobody should print a plan that is about to change, and the one search serves both. */
  @Test
  fun thePacketWaitsForThePlanTheLumberTabIsWaitingFor() = runTest {
    val search = HeldSearch()
    val inputs = EditorInputs()
    val vm = editor(PreviewExamples.a, inputs, lumberPlanner = search.planner)
    val rack = sharedRack(storeWith(PlanLumber.w))
    val parts = stripsOf(PreviewExamples.compile(PreviewExamples.a).cutList)
    val pieces = Rack(PlanLumber.w).inRack()
    val tab = async { search.planner.plan(parts, pieces, ShopProfile()) }
    runCurrent()
    val dialogs = FakeFileDialogs()
    val export = async { vm.exportPacket(rack, dialogs) }
    advance(1_000)
    assertTrue(dialogs.saves.isEmpty())

    search.goOn(PlanLumber.w.size)
    export.await()

    assertEquals(packet(PreviewExamples.a, PlanLumber.w), dialogs.saves.single().contents)
    assertEquals(1, search.searches)
    tab.await()
  }
}
