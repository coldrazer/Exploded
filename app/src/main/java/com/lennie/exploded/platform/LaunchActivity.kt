package com.lennie.exploded.platform

import com.lennie.exploded.AppGraph
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity

class LaunchActivity : SpatialLaunchActivity() {
    override fun onStop() {
        AppGraph.get().store.pauseSong()
        super.onStop()
    }
}
