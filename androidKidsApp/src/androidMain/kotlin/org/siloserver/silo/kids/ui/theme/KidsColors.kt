package org.siloserver.silo.kids.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import org.siloserver.silo.kids.data.KidsColour

/**
 * The colours one theme changes. Everything else (the yellow that marks the
 * one thing to press, white, raspberry, orange) is the same in every theme.
 */
data class KidsPalette(
    val ground: Color,
    val rail: Color,
    val night: Color,
    val panel: Color,
    val panelRaised: Color,
    val indigo: Color,
    val soft: Color,
    val muted: Color,
    val paperTint: Color,
)

object KidsPalettes {
    val Blue = KidsPalette(
        ground = Color(0xFF010D9F), rail = Color(0xFF000A7C), night = Color(0xFF05063F),
        panel = Color(0xFF1C28A8), panelRaised = Color(0xFF2A37BD), indigo = Color(0xFF3B45D6),
        soft = Color(0xFFDDE2FF), muted = Color(0xFFAEB6F5), paperTint = Color(0xFFE6E8FF),
    )
    val Pink = KidsPalette(
        ground = Color(0xFFD4157A), rail = Color(0xFFA80F60), night = Color(0xFF45052A),
        panel = Color(0xFFE0378D), panelRaised = Color(0xFFEA57A2), indigo = Color(0xFFF070B0),
        soft = Color(0xFFFFE3F0), muted = Color(0xFFFFC6E0), paperTint = Color(0xFFFFE8F3),
    )
    val Purple = KidsPalette(
        ground = Color(0xFF5A1FC2), rail = Color(0xFF44169A), night = Color(0xFF1E0845),
        panel = Color(0xFF6D38D2), panelRaised = Color(0xFF8050DD), indigo = Color(0xFF9468E6),
        soft = Color(0xFFEDE5FF), muted = Color(0xFFD2C2F5), paperTint = Color(0xFFF0EAFF),
    )
    val Green = KidsPalette(
        ground = Color(0xFF0B7A47), rail = Color(0xFF075F37), night = Color(0xFF03301B),
        panel = Color(0xFF1E8E58), panelRaised = Color(0xFF33A169), indigo = Color(0xFF4BB37E),
        soft = Color(0xFFE0F5EA), muted = Color(0xFFBFE8D2), paperTint = Color(0xFFE6F7EE),
    )
    val Red = KidsPalette(
        ground = Color(0xFFC81E2B), rail = Color(0xFFA0141F), night = Color(0xFF4A070C),
        panel = Color(0xFFD53A46), panelRaised = Color(0xFFE05661), indigo = Color(0xFFE8737C),
        soft = Color(0xFFFFE5E7), muted = Color(0xFFFFC9CD), paperTint = Color(0xFFFFEBEC),
    )
    val Sea = KidsPalette(
        ground = Color(0xFF007C89), rail = Color(0xFF00626D), night = Color(0xFF002E33),
        panel = Color(0xFF17909C), panelRaised = Color(0xFF2DA3AE), indigo = Color(0xFF47B5BF),
        soft = Color(0xFFDDF4F6), muted = Color(0xFFB8E6EA), paperTint = Color(0xFFE3F6F8),
    )

    fun of(colour: KidsColour): KidsPalette = when (colour) {
        KidsColour.Blue -> Blue
        KidsColour.Pink -> Pink
        KidsColour.Purple -> Purple
        KidsColour.Green -> Green
        KidsColour.Red -> Red
        KidsColour.Sea -> Sea
    }
}

/**
 * Silo Kids' palette. It is Silo's own (cobalt, blue, raspberry, orange) plus
 * a yellow that marks the one thing to press on each screen.
 *
 * The ground and the colours drawn on it follow the theme a grown-up picked.
 * They are read from Compose state, so a screen redraws when the theme changes.
 */
object KidsColors {
    /** The theme in use; set from the grown-ups' choice by [KidsTheme]. */
    var palette: KidsPalette by mutableStateOf(KidsPalettes.Blue)

    val Ground: Color get() = palette.ground
    val Rail: Color get() = palette.rail
    val Night: Color get() = palette.night

    /** Cards and quiet buttons on [Ground]. */
    val Panel: Color get() = palette.panel
    val PanelRaised: Color get() = palette.panelRaised
    val Indigo: Color get() = palette.indigo

    val Blue = Color(0xFF2F7BFF)
    val BlueDeep = Color(0xFF1257F0)
    val Raspberry = Color(0xFFE8335F)
    val RaspberryDeep = Color(0xFFC8103E)
    val Orange = Color(0xFFFF8A1F)

    /** Play and "next": the primary action. */
    val Yellow = Color(0xFFFFD23F)
    val OnYellow: Color get() = palette.ground

    val White = Color(0xFFFFFFFF)
    val Soft: Color get() = palette.soft
    val Muted: Color get() = palette.muted
    val PaperTint: Color get() = palette.paperTint

    /** Profile tiles without artwork cycle through these. */
    val Avatars = listOf(Yellow, Orange, Raspberry, Blue)
}
