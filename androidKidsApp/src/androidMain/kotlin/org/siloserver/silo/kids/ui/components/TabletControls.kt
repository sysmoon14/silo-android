package org.siloserver.silo.kids.ui.components

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * What screens may ask of the tablet itself. The Activity provides the real
 * one; a screen drawn in a test gets [None].
 */
interface TabletControls {
    /** True when Android is holding Silo Kids on screen. */
    fun isPinned(): Boolean

    /** Pins or unpins the app. Android asks the grown-up to confirm a pin. */
    fun setPinned(pinned: Boolean)

    /** False on tablets that never let an app be the home screen (Fire tablets). */
    fun canBeHomeScreen(): Boolean

    fun isHomeScreen(): Boolean

    /** Opens Android's home-screen chooser with Silo Kids on offer. */
    fun offerAsHomeScreen()

    fun stopBeingHomeScreen()

    fun openAndroidSettings()

    object None : TabletControls {
        override fun isPinned() = false

        override fun setPinned(pinned: Boolean) = Unit

        override fun canBeHomeScreen() = false

        override fun isHomeScreen() = false

        override fun offerAsHomeScreen() = Unit

        override fun stopBeingHomeScreen() = Unit

        override fun openAndroidSettings() = Unit
    }
}

val LocalTabletControls = staticCompositionLocalOf<TabletControls> { TabletControls.None }
