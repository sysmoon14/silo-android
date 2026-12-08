package org.siloserver.silo.kids.ui.grownups

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * The grown-ups' side looks nothing like the child's on purpose: plain, dark
 * and quiet, so a child who lands here finds nothing to play with and a
 * grown-up knows at a glance which side they are on.
 */
object GrownUpsColors {
    val Background = Color(0xFF000000)
    val Card = Color(0xFF1F1F22)
    val Line = Color(0xFF303035)
    val Text = Color(0xFFFFFFFF)
    val Secondary = Color(0xFFA8A8AE)
    val Pill = Color(0xFFEDEDED)
    val OnPill = Color(0xFF111113)
    val PillQuiet = Color(0xFF2C2C30)
    val ToggleOn = Color(0xFF30D158)
    val ToggleOff = Color(0xFF48484D)
    val Star = Color(0xFFFFD23F)
    val StarEmpty = Color(0xFF48484D)
    val Danger = Color(0xFFFF7A7A)
}

object GrownUpsType {
    private val family = FontFamily.Default
    val Brand = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp)
    val Title = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp)
    val Headline = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp)
    val Row = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 22.sp)
    val RowStrong = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp)
    val Section = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.8.sp)
    val Note = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp)
    val Button = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp)
}
