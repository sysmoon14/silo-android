package org.siloserver.silo.kids.device

import android.content.Context
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import org.siloserver.silo.kids.data.KidsSettingsStore
import org.siloserver.silo.kids.ui.components.KidsFeedback
import java.util.Locale

/**
 * The tablet's click sound and speaking voice, each used only when the
 * grown-up has left it on. The voice is the tablet's own text-to-speech; on a
 * tablet without one, names are simply not spoken.
 */
class KidsVoice(
    private val context: Context,
    private val settings: KidsSettingsStore,
) : KidsFeedback {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var speech: TextToSpeech? = null
    private var ready = false
    private var waiting: String? = null

    override fun tap() {
        if (!settings.settings.value.buttonSounds) return
        // The explicit volume plays the click even when the tablet's own
        // touch sounds are off: this is the app's setting, not the system's.
        runCatching { audio?.playSoundEffect(AudioManager.FX_KEY_CLICK, CLICK_VOLUME) }
    }

    override fun say(text: String) {
        if (!settings.settings.value.sayNames || text.isBlank()) return
        val engine = speech
        if (engine == null) {
            waiting = text
            speech = runCatching { TextToSpeech(context.applicationContext, ::onReady) }.getOrNull()
            return
        }
        if (!ready) {
            waiting = text
            return
        }
        runCatching { engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "name") }
    }

    /** Stops anything being said, for when a video starts. */
    fun hush() {
        waiting = null
        runCatching { speech?.stop() }
    }

    private fun onReady(status: Int) {
        val engine = speech ?: return
        if (status != TextToSpeech.SUCCESS) return
        runCatching {
            engine.language = Locale.getDefault()
            engine.setSpeechRate(SPEECH_RATE)
        }
        ready = true
        waiting?.let { text ->
            waiting = null
            say(text)
        }
    }

    private companion object {
        const val CLICK_VOLUME = 0.6f

        // A little slower than the default, for a small listener.
        const val SPEECH_RATE = 0.9f
    }
}
