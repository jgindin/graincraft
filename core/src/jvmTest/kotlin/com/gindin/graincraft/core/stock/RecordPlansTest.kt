package com.gindin.graincraft.core.stock

import java.io.File
import kotlin.test.Test

/**
 * Writes `RecordedPlans.kt`, when asked to by `RECORD_PLANS`, and does nothing otherwise. That file
 * says how and when to ask.
 */
class RecordPlansTest {
  @Test
  fun recordThePlansWhenAsked() {
    if (System.getenv("RECORD_PLANS") == null) return
    val file = File("src/commonTest/kotlin/com/gindin/graincraft/core/stock/RecordedPlans.kt")
    val quotes = "\"\"\""
    val (before, _, after) = file.readText().split(quotes)
    val rows = REAL_PLANS.map { (case, found) -> PlanRow.of(case, found) }
    file.writeText("$before$quotes\n${PlanRow.tableOf(rows)}\n$quotes$after")
  }
}
