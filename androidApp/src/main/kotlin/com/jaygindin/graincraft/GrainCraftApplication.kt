package com.jaygindin.graincraft

import android.app.Application
import com.jaygindin.graincraft.app.AppGraph
import com.jaygindin.graincraft.app.androidAppGraph

/** Holds what outlives the activity, which Android builds again when the device is turned. */
class GrainCraftApplication : Application() {
  val graph: AppGraph by lazy { androidAppGraph(this) }
}
