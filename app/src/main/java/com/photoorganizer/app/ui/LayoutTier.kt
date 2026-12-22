package com.photoorganizer.app.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 3-tier responsive breakpoints tuned for phones and 8.8" 16:10 tablets (e.g. REDMI K Pad:
 * 600dp x 960dp portrait, 960dp x 600dp landscape).
 */
enum class WindowLayoutTier {
    PHONE_PORTRAIT,
    TABLET_PORTRAIT,
    TABLET_LANDSCAPE;

    val isTabletLandscape: Boolean
        get() = this == TABLET_LANDSCAPE

    val isTabletPortrait: Boolean
        get() = this == TABLET_PORTRAIT

    val isTabletOrLarger: Boolean
        get() = this != PHONE_PORTRAIT
}

fun resolveLayoutTier(maxWidth: Dp): WindowLayoutTier = when {
    maxWidth >= 840.dp -> WindowLayoutTier.TABLET_LANDSCAPE
    maxWidth >= 560.dp -> WindowLayoutTier.TABLET_PORTRAIT
    else -> WindowLayoutTier.PHONE_PORTRAIT
}
