package com.lennie.exploded

import com.lennie.exploded.ui.ENVIRONMENT_STAGE
import com.lennie.exploded.ui.EnvironmentStage
import com.lennie.exploded.ui.ExplodedApp
import com.lennie.exploded.ui.TABLETOP_STAGE
import com.lennie.exploded.ui.TabletopStage
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.Stage

/**
 * Spatial entry point: the volumetric window container (configured in AndroidManifest.xml) and the
 * Mixed stage used by tabletop mode, opened from the window with openStage(TABLETOP_STAGE).
 */
fun mainApp(scope: SpatialAppScope) = with(scope) {
    DefaultWindowContainer {
        PicoTheme {
            ExplodedApp(AppGraph.get().store, AppGraph.get().songPlayer)
        }
    }
    Stage(ENVIRONMENT_STAGE, null, null, null, null) {
        EnvironmentStage(AppGraph.get().store, AppGraph.get().songPlayer)
    }
    Stage(TABLETOP_STAGE, null, null, null, null) {
        PicoTheme {
            TabletopStage(AppGraph.get().store)
        }
    }
}
