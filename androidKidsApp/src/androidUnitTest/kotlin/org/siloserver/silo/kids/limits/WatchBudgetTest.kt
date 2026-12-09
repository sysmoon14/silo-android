package org.siloserver.silo.kids.limits

import org.siloserver.silo.kids.data.DayUsage
import org.siloserver.silo.kids.data.KidsSettings
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WatchBudgetTest {
    // Tuesday 8 December 2026, mid-morning: a weekday, well before goodnight.
    private val tuesday = LocalDateTime.of(2026, 12, 8, 10, 0)
    private val saturday = LocalDateTime.of(2026, 12, 12, 10, 0)
    private val settings = KidsSettings(weekdayMinutes = 45, weekendMinutes = 60)

    private fun usage(watchedMinutes: Int, extra: Int = 0, done: Boolean = false) =
        DayUsage(day = "2026-12-08", watchedSeconds = watchedMinutes * 60, extraMinutes = extra, doneForToday = done)

    private fun refusal(leftMinutes: Int, runtimeMinutes: Int?, rules: KidsSettings = settings): StopReason? {
        val status = WatchBudget.status(rules, usage(rules.weekdayMinutes - leftMinutes), tuesday)
        return WatchBudget.refusalToStart(rules, status, runtimeMinutes?.times(60))
    }

    @Test
    fun starsDrainFromTheLast() {
        val status = WatchBudget.status(settings, usage(watchedMinutes = 32), tuesday)
        assertEquals(13, status.minutesLeft)
        assertEquals(3, status.stars.size)
        assertEquals(13f / 15f, status.stars[0], 0.001f)
        assertEquals(0f, status.stars[1])
        assertEquals(0f, status.stars[2])
    }

    @Test
    fun aShortEpisodeCostsLessThanALongOne() {
        val afterShort = WatchBudget.status(settings, usage(watchedMinutes = 5), tuesday)
        val afterLong = WatchBudget.status(settings, usage(watchedMinutes = 20), tuesday)
        assertEquals(listOf(1f, 1f, 10f / 15f), afterShort.stars)
        assertEquals(listOf(1f, 10f / 15f, 0f), afterLong.stars)
    }

    @Test
    fun weekendsUseTheirOwnAllowance() {
        val status = WatchBudget.status(settings, usage(watchedMinutes = 0), saturday)
        assertEquals(60 * 60, status.allowanceSeconds)
        assertEquals(4, status.stars.size)
    }

    @Test
    fun anEpisodeThatFitsMayStart() {
        assertNull(refusal(leftMinutes = 13, runtimeMinutes = 7))
    }

    @Test
    fun anEpisodeMayRunOverByUpToTenMinutes() {
        assertNull(refusal(leftMinutes = 13, runtimeMinutes = 23))
    }

    @Test
    fun anEpisodeThatWouldRunOverByMoreThanTenMinutesIsRefused() {
        assertEquals(StopReason.OutOfTime, refusal(leftMinutes = 13, runtimeMinutes = 24))
    }

    @Test
    fun withFinishingOffAnEpisodeMustFitExactly() {
        val strict = settings.copy(letLastEpisodeFinish = false)
        assertNull(refusal(leftMinutes = 13, runtimeMinutes = 13, rules = strict))
        assertEquals(StopReason.OutOfTime, refusal(leftMinutes = 13, runtimeMinutes = 14, rules = strict))
    }

    @Test
    fun nothingStartsOnceTheTimeIsGone() {
        assertEquals(StopReason.OutOfTime, refusal(leftMinutes = 0, runtimeMinutes = 5))
        assertEquals(StopReason.OutOfTime, refusal(leftMinutes = 0, runtimeMinutes = null))
    }

    @Test
    fun anUnknownLengthMayStartWhileThereIsTime() {
        assertNull(refusal(leftMinutes = 2, runtimeMinutes = null))
    }

    @Test
    fun addingFifteenMinutesGivesAnotherStar() {
        val status = WatchBudget.status(settings, usage(watchedMinutes = 45, extra = 15), tuesday)
        assertNull(status.stop)
        assertEquals(15, status.minutesLeft)
        assertEquals(4, status.stars.size)
    }

    @Test
    fun doneForTodayStopsEvenWithTimeLeft() {
        val status = WatchBudget.status(settings, usage(watchedMinutes = 5, done = true), tuesday)
        assertEquals(StopReason.DoneForToday, status.stop)
    }

    @Test
    fun noLimitMeansNoStarsAndNoRefusal() {
        val free = settings.copy(weekdayMinutes = KidsSettings.NO_LIMIT, bedtimeEnabled = false)
        val status = WatchBudget.status(free, usage(watchedMinutes = 300), tuesday)
        assertEquals(false, status.limited)
        assertEquals(emptyList(), status.stars)
        assertNull(WatchBudget.refusalToStart(free, status, 90 * 60))
    }

    @Test
    fun bedtimeRunsOverMidnightUntilMorning() {
        val evening = WatchBudget.status(settings, usage(0), LocalDateTime.of(2026, 12, 8, 18, 30))
        val night = WatchBudget.status(settings, usage(0), LocalDateTime.of(2026, 12, 8, 2, 0))
        val morning = WatchBudget.status(settings, usage(0), LocalDateTime.of(2026, 12, 8, 7, 0))
        assertEquals(StopReason.Bedtime, evening.stop)
        assertEquals(StopReason.Bedtime, night.stop)
        assertNull(morning.stop)
    }

    @Test
    fun anEpisodeMayNotRunFarPastGoodnight() {
        val sixPm = LocalDateTime.of(2026, 12, 8, 18, 0)
        val status = WatchBudget.status(settings, usage(0), sixPm)
        assertEquals(30 * 60, status.secondsUntilGoodnight)
        assertNull(WatchBudget.refusalToStart(settings, status, 40 * 60))
        assertEquals(StopReason.Bedtime, WatchBudget.refusalToStart(settings, status, 41 * 60))
    }

    @Test
    fun aPlayingEpisodeMayFinishButNotRunOnPastTheOverrun() {
        assertNull(WatchBudget.refusalToContinue(settings, usage(watchedMinutes = 50), tuesday))
        assertEquals(StopReason.OutOfTime, WatchBudget.refusalToContinue(settings, usage(watchedMinutes = 56), tuesday))
    }

    @Test
    fun aPlayingEpisodeStopsTenMinutesAfterGoodnight() {
        val justAfter = LocalDateTime.of(2026, 12, 8, 18, 35)
        val wellAfter = LocalDateTime.of(2026, 12, 8, 18, 41)
        assertNull(WatchBudget.refusalToContinue(settings, usage(0), justAfter))
        assertEquals(StopReason.Bedtime, WatchBudget.refusalToContinue(settings, usage(0), wellAfter))
    }

    @Test
    fun aFreeFilmIgnoresStarsButNotBedtime() {
        // No stars left, but a free film doesn't use them.
        val spent = WatchBudget.status(settings, usage(watchedMinutes = 45), tuesday)
        assertEquals(StopReason.OutOfTime, WatchBudget.refusalToStart(settings, spent, 80 * 60))
        assertNull(WatchBudget.refusalToStart(settings, spent, 80 * 60, useStars = false))
        assertNull(WatchBudget.refusalToContinue(settings, usage(watchedMinutes = 90), tuesday, useStars = false))

        // An hour before goodnight, an 80-minute film would run well past it.
        val evening = LocalDateTime.of(2026, 12, 8, 17, 30)
        val status = WatchBudget.status(settings, usage(0), evening)
        assertEquals(StopReason.Bedtime, WatchBudget.refusalToStart(settings, status, 80 * 60, useStars = false))
        val wellAfter = LocalDateTime.of(2026, 12, 8, 18, 41)
        assertEquals(StopReason.Bedtime, WatchBudget.refusalToContinue(settings, usage(0), wellAfter, useStars = false))
    }

    @Test
    fun doneForTodayStopsEvenAFreeFilm() {
        val status = WatchBudget.status(settings, usage(0, done = true), tuesday)
        assertEquals(StopReason.DoneForToday, WatchBudget.refusalToStart(settings, status, 60, useStars = false))
    }
}
