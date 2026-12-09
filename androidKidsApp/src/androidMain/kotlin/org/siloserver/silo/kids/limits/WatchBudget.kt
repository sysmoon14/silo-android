package org.siloserver.silo.kids.limits

import org.siloserver.silo.kids.data.DayUsage
import org.siloserver.silo.kids.data.KidsSettings
import java.time.DayOfWeek
import java.time.LocalDateTime

/** Why watching has to stop. */
enum class StopReason { OutOfTime, Bedtime, DoneForToday }

/**
 * Where today stands: how much time there is, how the stars look, and whether
 * watching is over.
 */
data class BudgetStatus(
    /** False when the grown-up chose no daily limit. */
    val limited: Boolean,
    /** Today's allowance in seconds, extra time included. Zero when not [limited]. */
    val allowanceSeconds: Int,
    /** Seconds left of the allowance. Negative once an episode has run over. */
    val leftSeconds: Int,
    /** One entry per star, each from 0 (empty) to 1 (full). Empty when not [limited]. */
    val stars: List<Float>,
    /** Seconds until goodnight, or null when bedtime is off. Zero during bedtime. */
    val secondsUntilGoodnight: Int?,
    /** Set when nothing more may start. */
    val stop: StopReason?,
) {
    /** Whole minutes left today, never below zero. */
    val minutesLeft: Int get() = (leftSeconds.coerceAtLeast(0) + 59) / 60
}

/**
 * The watching rules. A grown-up sets minutes; the child sees stars that drain
 * as they watch, so a short episode costs less than a long one.
 */
object WatchBudget {
    private const val MINUTES_IN_DAY = 24 * 60

    fun status(settings: KidsSettings, usage: DayUsage, now: LocalDateTime): BudgetStatus {
        val weekend = now.dayOfWeek == DayOfWeek.SATURDAY || now.dayOfWeek == DayOfWeek.SUNDAY
        val dailyMinutes = if (weekend) settings.weekendMinutes else settings.weekdayMinutes
        val limited = dailyMinutes != KidsSettings.NO_LIMIT
        val allowance = if (limited) (dailyMinutes + usage.extraMinutes) * 60 else 0
        val left = if (limited) allowance - usage.watchedSeconds else Int.MAX_VALUE

        val untilGoodnight = if (settings.bedtimeEnabled) {
            secondsUntilGoodnight(settings, now)
        } else {
            null
        }

        val stop = when {
            usage.doneForToday -> StopReason.DoneForToday
            untilGoodnight == 0 -> StopReason.Bedtime
            limited && left <= 0 -> StopReason.OutOfTime
            else -> null
        }
        return BudgetStatus(
            limited = limited,
            allowanceSeconds = allowance,
            leftSeconds = if (limited) left else 0,
            stars = if (limited) stars(allowance, left, settings.starMinutes) else emptyList(),
            secondsUntilGoodnight = untilGoodnight,
            stop = stop,
        )
    }

    /**
     * Whether something [runtimeSeconds] long may start now. It may when it
     * would finish inside the time left, or run over by no more than the
     * grown-up allows. A null result means go ahead; otherwise why not.
     * With [useStars] false only bedtime and "done for today" can refuse.
     */
    fun refusalToStart(
        settings: KidsSettings,
        status: BudgetStatus,
        runtimeSeconds: Int?,
        useStars: Boolean = true,
    ): StopReason? {
        status.stop?.takeIf { useStars || it != StopReason.OutOfTime }?.let { return it }
        val overrun = overrunSeconds(settings)
        if (status.limited && useStars) {
            if (runtimeSeconds != null && runtimeSeconds - status.leftSeconds > overrun) return StopReason.OutOfTime
        }
        val untilGoodnight = status.secondsUntilGoodnight
        if (untilGoodnight != null && runtimeSeconds != null && runtimeSeconds - untilGoodnight > overrun) {
            return StopReason.Bedtime
        }
        return null
    }

    /**
     * Whether something already playing has to stop now. An episode that was
     * allowed to start may finish, but not run on past the allowed overrun:
     * that catches rewinding and replaying to stretch the day.
     *
     * Something that doesn't use stars ([useStars] false, such as a film a
     * grown-up made free to watch) still stops for bedtime.
     */
    fun refusalToContinue(settings: KidsSettings, usage: DayUsage, now: LocalDateTime, useStars: Boolean = true): StopReason? {
        val status = status(settings, usage, now)
        val overrun = overrunSeconds(settings)
        if (useStars && status.limited && status.leftSeconds < -overrun) return StopReason.OutOfTime
        if (settings.bedtimeEnabled && secondsSinceGoodnight(settings, now) > overrun) return StopReason.Bedtime
        return null
    }

    private fun overrunSeconds(settings: KidsSettings): Int =
        if (settings.letLastEpisodeFinish) settings.overrunMinutes * 60 else 0

    /** Stars fill from the first: 13 minutes left of 45 is most of one star and two empty. */
    private fun stars(allowanceSeconds: Int, leftSeconds: Int, starMinutes: Int): List<Float> {
        val star = (starMinutes.coerceAtLeast(1)) * 60
        val count = ((allowanceSeconds + star - 1) / star).coerceIn(1, 12)
        return List(count) { index ->
            ((leftSeconds - star * index).toFloat() / star).coerceIn(0f, 1f)
        }
    }

    private fun inBedtime(settings: KidsSettings, minuteOfDay: Int): Boolean {
        val goodnight = settings.goodnightAt
        val morning = settings.goodMorningAt
        return if (goodnight > morning) {
            minuteOfDay >= goodnight || minuteOfDay < morning
        } else {
            minuteOfDay in goodnight until morning
        }
    }

    private fun secondsUntilGoodnight(settings: KidsSettings, now: LocalDateTime): Int {
        val minute = now.hour * 60 + now.minute
        if (inBedtime(settings, minute)) return 0
        val minutes = Math.floorMod(settings.goodnightAt - minute, MINUTES_IN_DAY)
        return (minutes * 60 - now.second).coerceAtLeast(1)
    }

    /** Seconds since goodnight began, or 0 outside bedtime. */
    private fun secondsSinceGoodnight(settings: KidsSettings, now: LocalDateTime): Int {
        val minute = now.hour * 60 + now.minute
        if (!inBedtime(settings, minute)) return 0
        return Math.floorMod(minute - settings.goodnightAt, MINUTES_IN_DAY) * 60 + now.second
    }
}
