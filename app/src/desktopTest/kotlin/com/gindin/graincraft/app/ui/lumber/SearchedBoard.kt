package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.ui.preview.PreviewExamples
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler

/**
 * A board whose search says nothing for [silent] milliseconds and then stays [each] at every piece,
 * [rounds] times over.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class SearchedBoard(
  var each: Long,
  rounds: Int = 1,
  rack: Boolean = true,
  var silent: Long = 0,
) {
  val time = TestCoroutineScheduler()
  val scope = CoroutineScope(StandardTestDispatcher(time) + Job())
  var tried = mutableListOf<String>()
  val board =
    PlannedBoard(
      a,
      storeWith(if (rack) pieces else emptyList()),
      StandardTestDispatcher(time),
      LumberPlanner(
        full = { parts, pieces, shop, trying ->
          delay(silent)
          repeat(rounds) {
            for (piece in pieces) {
              tried += piece.label.toString()
              trying(piece)
              delay(each)
            }
          }
          planWhileWanted(parts, pieces, shop) {}
        },
      ),
      scope,
    )

  /** Every state shown, with the piece that was being tried when it came. */
  val shown = mutableListOf<Pair<LumberOfBoard, String?>>()

  init {
    CoroutineScope(Dispatchers.Unconfined).launch {
      board.lumber.state.collect { state -> state?.let { shown += it to tried.lastOrNull() } }
    }
  }

  fun names() = shown.mapNotNull { (state) -> (state as? CheckingLumber)?.trying?.toString() }

  fun after(millis: Long) {
    time.advanceTimeBy(millis)
    time.runCurrent()
  }

  companion object {
    private val a = PreviewExamples.compile(PreviewExamples.a)

    /** In the order of the rack, which is that of the labels. */
    val pieces = with(PlanLumber) { listOf(map1, map2, wal9, wal14) }
  }
}
