package com.example.joggingapp

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/** jog_prefs key for the Options-pane "Voice coaching" switch (default off). */
const val PREF_VOICE_COACH = "voice_coach"

/**
 * Pure cue decisions for voice coaching (JVM-tested in CoachCuesTest): which kilometre was
 * just completed, and the spoken sentence for it.
 */
object CoachCues {
    /** The whole kilometre crossed going from [prevM] to [newM] metres, or null if none. */
    fun kmCrossed(prevM: Double, newM: Double): Int? = unitCrossed(prevM, newM, 1000.0)

    /** The whole unit ([unitM] metres: a km or a mile) crossed from [prevM] to [newM], or null. */
    fun unitCrossed(prevM: Double, newM: Double, unitM: Double): Int? {
        val before = (prevM / unitM).toInt()
        val after = (newM / unitM).toInt()
        return if (after > before && after >= 1) after else null
    }

    /** "6 minutes 10 seconds" / "1 hour 5 minutes" in the app language. */
    fun spokenDuration(S: AppStrings, totalSec: Long): String {
        val h = totalSec / 3600; val m = (totalSec % 3600) / 60; val s = totalSec % 60
        return if (h > 0) S.coachHoursMinutes(h.toInt(), m.toInt()) else S.coachMinutesSeconds(m.toInt(), s.toInt())
    }

    /** The full cue for completing kilometre [km] after [elapsedSec], with [splitSec] for that km. */
    fun kmCue(S: AppStrings, km: Int, elapsedSec: Long, splitSec: Long): String =
        S.coachKmCue(km, spokenDuration(S, elapsedSec), spokenDuration(S, splitSec))

    /** The cue for completing whole unit [n] (mile or km, per [unit]). */
    fun unitCue(S: AppStrings, unit: DistanceUnit, n: Int, elapsedSec: Long, splitSec: Long): String =
        if (unit == DistanceUnit.MILES) S.coachMileCue(n, spokenDuration(S, elapsedSec), spokenDuration(S, splitSec))
        else kmCue(S, n, elapsedSec, splitSec)
}

/**
 * Thin TextToSpeech wrapper used by ForegroundLocationService. Speaks in the app language
 * when the engine supports it, else falls back to English text + voice. Ducks other audio
 * (music) for the length of each cue via transient audio focus. A cue asked for while the
 * engine is still starting is spoken once it is ready.
 */
class VoiceCoach(private val context: Context, private val language: Language) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var waiting: ((AppStrings) -> String)? = null
    /** Cues queued but not finished yet; music focus is held while this is above zero. */
    private val pending = AtomicInteger(0)
    private val cueId = AtomicInteger(0)
    /** Strings actually used for cues — English if the engine lacks the app language. */
    var strings: AppStrings = stringsFor(language); private set
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focusRequest: AudioFocusRequest? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs).build()
        else null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            val engine = tts ?: return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) {
                AppLogger.log(context, LogCategory.SERVICE, "Voice coach: TTS init failed ($status)")
                return@TextToSpeech
            }
            val wanted = if (language == Language.GREEK) Locale("el", "GR") else Locale.UK
            val result = engine.setLanguage(wanted)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.UK)
                strings = stringsFor(Language.ENGLISH)
                AppLogger.log(context, LogCategory.SERVICE, "Voice coach: ${wanted.language} voice unavailable — using English")
            }
            engine.setAudioAttributes(attrs)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) = cueFinished()
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = cueFinished()
            })
            ready = true
            waiting?.let { speak(it(strings)) }
            waiting = null
        }
    }

    /** Speaks now, or as soon as the engine is ready, worded in the language it can speak. */
    fun speakWhenReady(text: (AppStrings) -> String) {
        if (ready) speak(text(strings)) else waiting = text
    }

    fun speak(text: String) {
        val engine = tts
        if (!ready || engine == null) {
            AppLogger.log(context, LogCategory.SERVICE, "Voice coach: cue skipped (TTS not ready)")
            return
        }
        // Keep the music ducked until the LAST queued cue ends: a km cue is often followed
        // straight away by the route-compare cue, and dropping focus after the first one
        // let the music swell back over the second.
        if (pending.getAndIncrement() == 0) requestFocus()
        if (engine.speak(text, TextToSpeech.QUEUE_ADD, null, "cue-${cueId.incrementAndGet()}") == TextToSpeech.ERROR)
            cueFinished() // rejected: no callback will come, so don't leave the music ducked
    }

    private fun cueFinished() {
        if (pending.decrementAndGet() <= 0) { pending.set(0); abandonFocus() }
    }

    fun shutdown() {
        pending.set(0)
        abandonFocus()
        tts?.stop(); tts?.shutdown()
        tts = null; ready = false; waiting = null
    }

    private fun requestFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) focusRequest?.let { audioManager.requestAudioFocus(it) }
        else @Suppress("DEPRECATION") audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC,
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
    }

    private fun abandonFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        else @Suppress("DEPRECATION") audioManager.abandonAudioFocus(null)
    }
}
