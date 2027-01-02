package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.data.RackStore
import com.gindin.graincraft.app.ui.editor.inchFormatter
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.rack.sharedRack
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.shop.ShopProfile
import kotlin.test.assertIs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/** A board's plan from [store]'s rack, with every input a test can change. */
internal class PlannedBoard(
  design: CompiledDesign,
  store: RackStore = storeWith(PlanLumber.w),
  compute: CoroutineDispatcher = Dispatchers.Unconfined,
  planner: LumberPlanner = LumberPlanner(),
  scope: CoroutineScope? = null,
  newId: () -> String = { "new" },
) {
  val rack = sharedRack(store, newId)
  val compiled = MutableSharedFlow<CompiledDesign?>(replay = 1).also { it.tryEmit(design) }
  val profile = MutableStateFlow(ShopProfile())
  val woods = MutableStateFlow(PreviewExamples.woods)
  val formatter = MutableStateFlow(inchFormatter)
  val others = MutableStateFlow(emptyMap<String, List<String>>())
  val names = MutableStateFlow(emptyMap<String, String>())
  val lumber =
    BoardLumber(
      rack,
      compiled,
      profile,
      woods,
      formatter,
      compute,
      scope = scope,
      alsoPlannedBy = others,
      names = names,
      planner = planner,
    )

  fun ready(): BoardLumberState = assertIs(lumber.state.value)
}
