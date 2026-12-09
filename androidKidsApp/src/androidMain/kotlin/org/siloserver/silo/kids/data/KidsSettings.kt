package org.siloserver.silo.kids.data

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Everything a grown-up chooses on this tablet. It never leaves the device:
 * the Silo server decides what a profile may watch, and this decides how much,
 * when, and how the tablet behaves.
 *
 * Times of day are minutes after midnight.
 */
@Serializable
data class KidsSettings(
    /** True once a grown-up has finished set-up and handed the tablet over. */
    val setupComplete: Boolean = false,
    val pinSalt: String? = null,
    val pinHash: String? = null,
    /** Minutes a day, Monday to Friday. [NO_LIMIT] means watch until goodnight. */
    val weekdayMinutes: Int = 45,
    /** Minutes a day, Saturday and Sunday. */
    val weekendMinutes: Int = 60,
    /** How many minutes one star stands for. */
    val starMinutes: Int = 15,
    val films: FilmRule = FilmRule.Free,
    val bedtimeEnabled: Boolean = true,
    val goodnightAt: Int = 18 * 60 + 30,
    val goodMorningAt: Int = 7 * 60,
    val letLastEpisodeFinish: Boolean = true,
    /** How far past the limit an episode may run when [letLastEpisodeFinish] is on. */
    val overrunMinutes: Int = 10,
    val showStarsWhileWatching: Boolean = true,
    val autoPlayNext: Boolean = false,
    val lockScreenWhileWatching: Boolean = false,
    val maxVolumePercent: Int = 70,
    val buttonSounds: Boolean = true,
    val sayNames: Boolean = true,
    val showFilms: Boolean = true,
    val showSongs: Boolean = true,
    val showStories: Boolean = true,
    val pinApp: Boolean = true,
    val onlyShowDownloads: Boolean = false,
    /** The child's side of the app is drawn in this colour. */
    val colour: KidsColour = KidsColour.Blue,
) {
    val hasPin: Boolean get() = pinHash != null && pinSalt != null

    companion object {
        const val NO_LIMIT = 0
    }
}

/** How films are treated. */
@Serializable
enum class FilmRule {
    /** A grown-up enters the PIN to start one; an approved film doesn't use stars. */
    AskGrownUp,

    /** No PIN and no stars, but it still stops at bedtime. */
    Free,

    /** Uses stars like a show, and only starts when the whole film fits in what is left. */
    UseStars,
}

/** The colours the child's side can be drawn in. */
@Serializable
enum class KidsColour { Blue, Pink, Purple, Green, Red, Sea }

/** Keeps [KidsSettings] on the tablet and tells screens when they change. */
class KidsSettingsStore(private val prefs: SharedPreferences) {
    // A value this version doesn't know falls back to its default rather than losing the PIN.
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val state = MutableStateFlow(read())

    val settings: StateFlow<KidsSettings> = state.asStateFlow()

    fun update(change: (KidsSettings) -> KidsSettings) {
        val next = synchronized(this) {
            change(state.value).also { state.value = it }
        }
        prefs.edit { putString(KEY, json.encodeToString(KidsSettings.serializer(), next)) }
    }

    /** Stores the grown-ups PIN as a salted hash; the digits themselves are never kept. */
    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.toHex()
        update { it.copy(pinSalt = salt, pinHash = hash(salt, pin)) }
    }

    fun isPin(pin: String): Boolean {
        val current = state.value
        val salt = current.pinSalt ?: return false
        val expected = current.pinHash ?: return false
        return MessageDigest.isEqual(hash(salt, pin).toByteArray(), expected.toByteArray())
    }

    private fun read(): KidsSettings {
        val stored = prefs.getString(KEY, null) ?: return KidsSettings()
        return runCatching { json.decodeFromString(KidsSettings.serializer(), stored) }.getOrDefault(KidsSettings())
    }

    private fun hash(salt: String, pin: String): String =
        MessageDigest.getInstance("SHA-256").digest("$salt:$pin".toByteArray()).toHex()

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private companion object {
        const val KEY = "settings"
    }
}
