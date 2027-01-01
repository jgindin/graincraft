package com.gindin.graincraft.app.ui.library

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import com.gindin.graincraft.app.data.SharedRack
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.ui.editor.awaitUntil
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.rack.sharedRack
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.EdgeTreatments
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.PatternKind
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.design.Strip
import com.gindin.graincraft.core.design.startingPattern
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.wood.Woods

/** A saved design of the given kind at 18 × 12 × 1-1/2, as the library would hold it. */
fun sampleDesign(
  id: String,
  name: String,
  kind: PatternKind = PatternKind.CHECKERBOARD,
  updatedAtMillis: Long = 1_700_000_000_000L,
): BoardDesign =
  BoardDesign(
    id = id,
    name = name,
    revision = 1,
    updatedAtMillis = updatedAtMillis,
    grainMode = if (kind == PatternKind.STRIPES) GrainMode.EDGE_GRAIN else GrainMode.END_GRAIN,
    finished = Dimensions(Length.inches(18), Length.inches(12), Length.inches(1, 1, 2)),
    pattern = startingPattern(kind),
    edges = EdgeTreatments(),
  )

internal fun libraryViewModel(
  platform: FakePlatform,
  rack: SharedRack = sharedRack(platform.store),
) = LibraryViewModel(platform.graph, rack.load, { Woods(emptyList()) }, { ShopProfile() })

/** A narrow end-grain board of nothing but walnut, which `PlanLumber.w` has enough of. */
internal fun walnutBoard(): BoardDesign =
  PreviewExamples.a.copy(
    id = "walnut",
    name = "Walnut Bread Board",
    finished = Dimensions(Length.inches(18), Length.inches(6), Length.inches(1, 1, 2)),
    pattern = PatternSpec.Stripes(List(4) { Strip("black-walnut", Length.inches(1, 1, 2)) }),
  )

/** Waits for the card of design [id] to say whether there is lumber for it. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.awaitLumber(id: String) = awaitUntil {
  onAllNodesWithTag("design-lumber-$id", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
}
