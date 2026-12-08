package org.siloserver.silo.kids.ui.components

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * What a child's tap can do besides its action: a click sound, and the name of
 * the thing said out loud for a child who cannot read yet. Each is a grown-up's
 * choice in settings.
 */
interface KidsFeedback {
    fun tap()

    fun say(text: String)

    object None : KidsFeedback {
        override fun tap() = Unit

        override fun say(text: String) = Unit
    }
}

val LocalKidsFeedback = staticCompositionLocalOf<KidsFeedback> { KidsFeedback.None }
