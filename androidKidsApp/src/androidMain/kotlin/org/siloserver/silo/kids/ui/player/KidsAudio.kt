package org.siloserver.silo.kids.ui.player

import org.siloserver.silo.playback.canonicalSubtitleLanguage

/**
 * The soundtrack to hear.
 *
 * A file played as it is carries every soundtrack, and Media3 would otherwise
 * play whichever the file flags as its default, which can be a dub. A
 * converted stream carries only the one the server was asked for.
 */
data class KidsAudio(
    /** Its place among the file's soundtracks as Silo lists them; null when unknown (a saved download). */
    val ordinal: Int?,
    /** Its language, as Silo lists it. */
    val language: String?,
    /** How many soundtracks Silo lists for the file. */
    val trackCount: Int,
    /** The language to look for when the pick itself can't be found. */
    val preferredLanguage: String?,
)

/**
 * Which of the [mounted] soundtracks (their languages, in the player's order)
 * to play, or null to leave the player's own choice.
 */
internal fun pickAudioGroup(mounted: List<String?>, audio: KidsAudio): Int? {
    if (mounted.size < 2) return null
    val ordinal = audio.ordinal
    if (ordinal != null && mounted.size == audio.trackCount && ordinal in mounted.indices) {
        // Same tracks in the same order, unless the languages say otherwise.
        val expected = canonicalSubtitleLanguage(audio.language)
        val actual = canonicalSubtitleLanguage(mounted[ordinal])
        if (expected == null || actual == null || expected == actual) return ordinal
    }
    listOfNotNull(audio.language, audio.preferredLanguage, "en")
        .mapNotNull(::canonicalSubtitleLanguage)
        .distinct()
        .forEach { language ->
            val found = mounted.indexOfFirst { canonicalSubtitleLanguage(it) == language }
            if (found >= 0) return found
        }
    return null
}
