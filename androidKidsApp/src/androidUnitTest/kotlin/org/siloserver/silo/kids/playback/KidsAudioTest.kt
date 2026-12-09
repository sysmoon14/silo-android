package org.siloserver.silo.kids.playback

import org.siloserver.silo.kids.ui.player.KidsAudio
import org.siloserver.silo.kids.ui.player.pickAudioGroup
import org.siloserver.silo.model.catalog.AudioTrack
import org.siloserver.silo.model.playback.ClientCodecCapabilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KidsAudioTest {
    private val canPlay = ClientCodecCapabilities(codecsAudio = listOf("aac", "ac3", "eac3"))

    // A European disc: the German dub is first and flagged as the default.
    private val alice = listOf(
        AudioTrack(codec = "ac3", channels = 6, language = "ger", isDefault = true),
        AudioTrack(codec = "ac3", channels = 6, language = "eng"),
        AudioTrack(codec = "ac3", channels = 2, language = "fre"),
    )

    @Test
    fun aDubFlaggedAsTheDefaultLosesToTheirLanguage() {
        assertEquals(1, preferSpokenLanguage(chosen = 0, alice, "en", canPlay))
        assertEquals(1, preferSpokenLanguage(chosen = null, alice, null, canPlay))
    }

    @Test
    fun aPickInTheirLanguageStays() {
        assertEquals(2, preferSpokenLanguage(chosen = 2, alice, "fr", canPlay))
        assertEquals(1, preferSpokenLanguage(chosen = 1, alice, "en", canPlay))
    }

    @Test
    fun withNoTrackInTheirLanguageThePickStays() {
        val dubsOnly = alice.filter { it.language != "eng" }
        assertEquals(0, preferSpokenLanguage(chosen = 0, dubsOnly, "en", canPlay))
    }

    @Test
    fun aGrownUpsChoiceIsNotOverruled() {
        assertEquals(
            2,
            resolveKidsInitialAudioTrackIndex(
                requestedAudioIndex = 2,
                carriedAudioIndex = null,
                unresolvedCarriedChoice = false,
                tracks = alice,
                durableAudioFingerprint = null,
                preferredAudioLanguage = "en",
                capabilities = canPlay,
                serverAudioTrackIndex = 0,
            ),
        )
    }

    @Test
    fun theServersDefaultDubIsReplacedAtTheStart() {
        assertEquals(
            1,
            resolveKidsInitialAudioTrackIndex(
                requestedAudioIndex = null,
                carriedAudioIndex = null,
                unresolvedCarriedChoice = false,
                tracks = alice,
                durableAudioFingerprint = null,
                preferredAudioLanguage = "en",
                capabilities = canPlay,
                serverAudioTrackIndex = 0,
            ),
        )
    }

    @Test
    fun theWholeFileSwitchesToThePickedSoundtrack() {
        val pick = KidsAudio(ordinal = 1, language = "eng", trackCount = 3, preferredLanguage = "en")
        // Media3 names languages with two letters.
        assertEquals(1, pickAudioGroup(listOf("de", "en", "fr"), pick))
        // Listed in another order: the language finds it.
        assertEquals(2, pickAudioGroup(listOf("de", "fr", "en"), pick))
    }

    @Test
    fun aSavedDownloadFindsTheirLanguage() {
        val saved = KidsAudio(ordinal = null, language = null, trackCount = 0, preferredLanguage = "en")
        assertEquals(1, pickAudioGroup(listOf("de", "en"), saved))
        assertNull(pickAudioGroup(listOf("de", "fr"), saved))
    }

    @Test
    fun aConvertedStreamWithOneSoundtrackIsLeftAlone() {
        val pick = KidsAudio(ordinal = 1, language = "eng", trackCount = 3, preferredLanguage = "en")
        assertNull(pickAudioGroup(listOf("en"), pick))
    }
}
