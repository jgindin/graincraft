package com.gindin.graincraft.core.audit

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.Examples.inch
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.EdgeProfile
import com.gindin.graincraft.core.design.EdgeTreatments
import com.gindin.graincraft.core.design.JuiceGroove
import com.gindin.graincraft.core.design.fitsOn
import com.gindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EdgeAuditorTest {
  private val board = Dimensions(inch(16), inch(4), inch(1, 1, 2))

  private fun groove(width: Int, inset: Int = 0, d: Int = 8) =
    JuiceGroove(inch(0, width, d), inch(0, 1, 4), inch(0, inset, d))

  @Test
  fun aGrooveFitsWhileWoodIsLeftInsideIt() {
    // 4" wide: 1/2" in and 1/2" wide leaves 2" inside.
    assertTrue(groove(width = 4, inset = 4).fitsOn(board.length, board.width))
    // 1/2" in and 3" wide meets in the middle, with nothing left inside.
    assertFalse(JuiceGroove(inch(3), inch(0, 1, 4), inch(0, 1, 2)).fitsOn(inch(16), inch(4)))
    assertFalse(JuiceGroove(inch(1, 1, 2), inch(0, 1, 4), inch(0, 1, 2)).fitsOn(inch(16), inch(4)))
  }

  @Test
  fun aGrooveThatDoesNotFitIsReported() {
    val edges = EdgeTreatments(juiceGroove = JuiceGroove(inch(3), inch(0, 1, 4), inch(0, 1, 2)))
    val issues = auditEdges(edges, board, Examples.fmt)
    val issue = issues.single()
    assertEquals(IssueCode.JUICE_GROOVE_DOES_NOT_FIT, issue.code)
    assertEquals(Severity.WARNING, issue.severity)
    assertEquals("The juice groove doesn't fit.", issue.title)
    assertTrue("4\"" in issue.detail && "7\"" in issue.detail, issue.detail)
  }

  @Test
  fun aFittingOrMissingGrooveIsNotReported() {
    assertTrue(auditEdges(EdgeTreatments(), board, Examples.fmt).isEmpty())
    val fits = EdgeTreatments(juiceGroove = groove(width = 4, inset = 4))
    assertTrue(auditEdges(fits, board, Examples.fmt).isEmpty())
  }

  private fun deep(depth: Length) =
    auditEdges(
      EdgeTreatments(juiceGroove = JuiceGroove(inch(0, 3, 8), depth, inch(0, 1, 2))),
      board,
      Examples.fmt,
    )

  @Test
  fun aGrooveDeeperThanHalfTheBoardIsReported() {
    assertTrue(deep(inch(0, 3, 4)).isEmpty())
    val weak = deep(inch(1)).single()
    assertEquals(IssueCode.JUICE_GROOVE_TOO_DEEP, weak.code)
    assertEquals(Severity.WARNING, weak.severity)
    assertEquals("The juice groove is too deep.", weak.title)
    assertTrue("leaves only 1/2\" of the board's 1-1/2\"" in weak.detail, weak.detail)
    for (through in listOf(inch(1, 1, 2), inch(3))) {
      assertEquals("The juice groove cuts through the board.", deep(through).single().title)
    }
  }

  private fun profile(kind: EdgeProfile, size: Length) =
    auditEdges(EdgeTreatments(edgeProfile = kind, edgeProfileSize = size), board, Examples.fmt)

  @Test
  fun anEdgeProfileOverHalfTheThicknessIsReported() {
    // It is routed along the top and the bottom, so at 3/4" the two just meet.
    assertTrue(profile(EdgeProfile.ROUNDOVER, inch(0, 3, 4)).isEmpty())
    val issue = profile(EdgeProfile.ROUNDOVER, inch(5)).single()
    assertEquals(IssueCode.EDGE_PROFILE_TOO_BIG, issue.code)
    assertEquals(Severity.WARNING, issue.severity)
    assertEquals("The roundover is too big for the board.", issue.title)
    assertTrue("up to 3/4\"" in issue.detail, issue.detail)
    assertEquals(
      "The chamfer is too big for the board.",
      profile(EdgeProfile.CHAMFER, inch(1)).single().title,
    )
    // A size kept from before the profile was turned off is not one.
    assertTrue(profile(EdgeProfile.NONE, inch(5)).isEmpty())
  }
}
