package com.jaygindin.graincraft.app.testutil

import com.jaygindin.graincraft.app.sync.RemoteFiles

/** A provider in memory that several devices share and that can be made to misbehave. */
interface TestProvider {
  /** The number of the call from now that fails, counting from 1. */
  var failAt: Int?

  /** Runs once, in the gap between the next change's check and its effect. */
  var inTheGap: (suspend () -> Unit)?

  /** Another device's connection to the same files. */
  fun connect(): RemoteFiles
}
