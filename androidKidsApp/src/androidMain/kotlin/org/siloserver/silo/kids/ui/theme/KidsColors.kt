package org.siloserver.silo.kids.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Silo Kids' palette. It is Silo's own (cobalt, blue, raspberry, orange) plus
 * a yellow that marks the one thing to press on each screen.
 */
object KidsColors {
    val Ground = Color(0xFF010D9F)
    val Rail = Color(0xFF000A7C)
    val Night = Color(0xFF05063F)

    /** Cards and quiet buttons on [Ground]. */
    val Panel = Color(0xFF1C28A8)
    val PanelRaised = Color(0xFF2A37BD)
    val Indigo = Color(0xFF3B45D6)

    val Blue = Color(0xFF2F7BFF)
    val BlueDeep = Color(0xFF1257F0)
    val Raspberry = Color(0xFFE8335F)
    val RaspberryDeep = Color(0xFFC8103E)
    val Orange = Color(0xFFFF8A1F)

    /** Play and "next": the primary action. */
    val Yellow = Color(0xFFFFD23F)
    val OnYellow = Color(0xFF010D9F)

    val White = Color(0xFFFFFFFF)
    val Soft = Color(0xFFDDE2FF)
    val Muted = Color(0xFFAEB6F5)
    val PaperTint = Color(0xFFE6E8FF)

    /** Profile tiles without artwork cycle through these. */
    val Avatars = listOf(Yellow, Orange, Raspberry, Blue)
}
