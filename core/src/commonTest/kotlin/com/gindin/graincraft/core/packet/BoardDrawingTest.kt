package com.gindin.graincraft.core.packet

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.geometry.Affine2
import com.gindin.graincraft.core.layout.BoardLayout
import com.gindin.graincraft.core.layout.Fibre
import com.gindin.graincraft.core.layout.Piece
import com.gindin.graincraft.core.layout.Point
import com.gindin.graincraft.core.recipe.StripRole
import com.gindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BoardDrawingTest {
  private val inch = Length.inches(1)

  private fun piece(vararg points: Point) =
    Piece(
      polygon = points.toList(),
      speciesId = "hard-maple",
      fibre = Fibre.Z,
      sourceStrip = 0,
      seedIndex = 0,
      laminationIndex = 0,
      sliceIndex = 0,
      role = StripRole.PLAIN,
      woodRole = 0,
      transform = Affine2.IDENTITY,
      panelName = "1",
    )

  @Test
  fun aPieceThatIsNotARectangleIsDrawnAsItsPolygon() {
    val o = Length.ZERO
    val two = inch * 2
    // A 2" square cut corner to corner into two triangles: 480 px wide, so 240 px to the inch.
    val layout =
      BoardLayout(
        Dimensions(two, two, inch),
        listOf(
          piece(Point(o, o), Point(two, o), Point(o, two)),
          piece(Point(two, o), Point(two, two), Point(o, two)),
        ),
      )
    val svg = boardDrawingSvg(layout, Length.ZERO, Examples.fmt) { "#123456" }
    assertEquals(0, svg.split("<rect").size - 1)
    assertEquals(2, svg.split("<polygon").size - 1)
    assertTrue("points=\"0,0 480,0 0,480\"" in svg, svg)
  }
}
