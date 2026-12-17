package com.lennie.exploded.platform

import android.app.Application
import com.lennie.exploded.AppGraph
import com.lennie.exploded.mainApp
import com.pico.spatial.ui.foundation.dsl.launch

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
        launch(::mainApp)
    }
}
