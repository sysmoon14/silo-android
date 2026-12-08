package org.siloserver.silo.kids.data

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime

/** One thing watched today, for the grown-ups' Today page. */
@Serializable
data class WatchedEntry(
    val itemId: String,
    val title: String,
    /** The episode's number as text, or empty for a film. */
    val detail: String,
    val seconds: Int,
    /** When it started, in minutes after midnight. */
    val startedAt: Int,
)

/** What one calendar day has used and been given. */
@Serializable
data class DayUsage(
    /** ISO date, e.g. 2026-12-08. */
    val day: String,
    val watchedSeconds: Int = 0,
    /** Minutes a grown-up added for today only. */
    val extraMinutes: Int = 0,
    /** A grown-up said that's enough for today. */
    val doneForToday: Boolean = false,
    val entries: List<WatchedEntry> = emptyList(),
)

/**
 * Counts what has been watched today. The server has no screen-time record, so
 * the tablet keeps its own; a new day starts a fresh one.
 */
class WatchLedger(
    private val prefs: SharedPreferences,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val state = MutableStateFlow(read())

    /** Today's usage. Call [refresh] when the screen wakes so midnight is noticed. */
    val today: StateFlow<DayUsage> = state.asStateFlow()

    /** Starts a new day's record if the date has changed. Returns today's usage. */
    fun refresh(): DayUsage = change { it }

    /**
     * Adds [seconds] of watching to the entry for [itemId], and to today's
     * total when [counts]. A film a grown-up let through with their PIN is
     * listed but doesn't use up the day's stars.
     */
    fun addWatched(itemId: String, title: String, detail: String, seconds: Int, counts: Boolean = true): DayUsage = change { usage ->
        if (seconds <= 0) return@change usage
        val last = usage.entries.lastOrNull()
        val entries = if (last != null && last.itemId == itemId) {
            usage.entries.dropLast(1) + last.copy(seconds = last.seconds + seconds)
        } else {
            val now = LocalTime.now(clock)
            usage.entries + WatchedEntry(itemId, title, detail, seconds, now.hour * 60 + now.minute)
        }
        usage.copy(watchedSeconds = usage.watchedSeconds + if (counts) seconds else 0, entries = entries.takeLast(MAX_ENTRIES))
    }

    /** Gives today [minutes] more, and undoes "done for today". */
    fun addExtra(minutes: Int): DayUsage = change {
        it.copy(extraMinutes = it.extraMinutes + minutes, doneForToday = false)
    }

    fun setDoneForToday(done: Boolean): DayUsage = change { it.copy(doneForToday = done) }

    private fun change(block: (DayUsage) -> DayUsage): DayUsage {
        val next = synchronized(this) {
            val day = LocalDate.now(clock).toString()
            val current = state.value.takeIf { it.day == day } ?: DayUsage(day)
            val changed = block(current)
            if (changed == state.value) return changed
            changed.also { state.value = it }
        }
        prefs.edit { putString(KEY, json.encodeToString(DayUsage.serializer(), next)) }
        return next
    }

    private fun read(): DayUsage {
        val day = LocalDate.now(clock).toString()
        val stored = prefs.getString(KEY, null) ?: return DayUsage(day)
        return runCatching { json.decodeFromString(DayUsage.serializer(), stored) }
            .getOrNull()
            ?.takeIf { it.day == day }
            ?: DayUsage(day)
    }

    private companion object {
        const val KEY = "today"
        const val MAX_ENTRIES = 40
    }
}
