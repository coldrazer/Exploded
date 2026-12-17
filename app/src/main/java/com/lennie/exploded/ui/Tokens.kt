package com.lennie.exploded.ui

import androidx.compose.ui.unit.dp

/** Spacing, sizes and radii on a 4/8 grid. Colors come only from PicoTheme.colorScheme. */
object Space {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

object Radius {
    /** Attachment panel content roots (SpatialUI design guidance). */
    val panel = 32.dp
    val row = 16.dp
}

object Sizes {
    /** Minimum ray target; comfortably above the 44dp floor at panel distance. */
    val target = 56.dp
    val partCardWidth = 480.dp
    val controlsWidth = 1090.dp
    val onboardingWidth = 520.dp
    val skeletonRow = 56.dp
    val scaleCardWidth = 320.dp
    val stageCardWidth = 460.dp
}
