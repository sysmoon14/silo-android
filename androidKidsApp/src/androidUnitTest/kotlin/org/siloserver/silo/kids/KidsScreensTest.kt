package org.siloserver.silo.kids

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.siloserver.silo.kids.data.DayUsage
import org.siloserver.silo.kids.data.KeepWatching
import org.siloserver.silo.kids.data.KidsEpisode
import org.siloserver.silo.kids.data.KidsSection
import org.siloserver.silo.kids.data.KidsSettings
import org.siloserver.silo.kids.data.KidsShow
import org.siloserver.silo.kids.data.KidsTile
import org.siloserver.silo.kids.data.SavedItem
import org.siloserver.silo.kids.data.SavedState
import org.siloserver.silo.kids.data.WatchedEntry
import org.siloserver.silo.kids.limits.BudgetStatus
import org.siloserver.silo.kids.limits.StopReason
import org.siloserver.silo.kids.limits.WatchBudget
import org.siloserver.silo.kids.ui.grownups.DownloadsActions
import org.siloserver.silo.kids.ui.grownups.DownloadsContent
import org.siloserver.silo.kids.ui.grownups.DownloadsUiState
import org.siloserver.silo.kids.ui.grownups.GrownUpsActions
import org.siloserver.silo.kids.ui.grownups.GrownUpsContent
import org.siloserver.silo.kids.ui.grownups.GrownUpsGate
import org.siloserver.silo.kids.ui.grownups.GrownUpsPage
import org.siloserver.silo.kids.ui.grownups.GrownUpsUiState
import org.siloserver.silo.kids.ui.grownups.TabletState
import org.siloserver.silo.kids.ui.home.HomeContent
import org.siloserver.silo.kids.ui.home.HomeProblem
import org.siloserver.silo.kids.ui.home.HomeUiState
import org.siloserver.silo.kids.ui.limits.TimesUpContent
import org.siloserver.silo.kids.ui.player.PlayerActions
import org.siloserver.silo.kids.ui.player.PlayerContent
import org.siloserver.silo.kids.ui.player.PlayerStage
import org.siloserver.silo.kids.ui.player.PlayerUiState
import org.siloserver.silo.kids.ui.setup.ChoosePinContent
import org.siloserver.silo.kids.ui.setup.HowMuchContent
import org.siloserver.silo.kids.ui.setup.LockTabletContent
import org.siloserver.silo.kids.ui.show.ShowContent
import org.siloserver.silo.kids.ui.show.ShowUiState
import org.siloserver.silo.kids.ui.story.StoryContent
import java.time.LocalDateTime
import kotlin.test.assertEquals

/**
 * Draws the child's screens and the grown-ups' pages, each in a state a family
 * will meet, and checks the one or two things that must be there. Artwork
 * comes from a server, so every picture here is Silo's stand-in.
 *
 * Drawn on a 10-inch tablet's screen: 1280x800dp, landscape.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w1280dp-h800dp-land-xhdpi")
class KidsScreensTest : ScreenTest() {

    @Test
    fun setUp_choosesAGrownUpsPin() {
        show { ChoosePinContent(onChosen = {}) }
        composeRule.onNodeWithText("Choose a grown-ups PIN").assertIsDisplayed()
        save("3-setup-pin")
    }

    @Test
    fun setUp_choosesHowMuchEachDay() {
        show { HowMuchContent(settings = KidsSettings(), onDaily = {}, onGoodnight = {}, onMorning = {}, onNext = {}) }
        composeRule.onNodeWithText("How much each day?").assertIsDisplayed()
        save("4-setup-how-much")
    }

    @Test
    fun setUp_locksTheTabletBeforeHandingOver() {
        show {
            LockTabletContent(
                pinApp = true, canBeHomeScreen = false, isHomeScreen = false, lockWhileWatching = false,
                onPinApp = {}, onHomeScreen = {}, onLockWhileWatching = {}, onHandOver = {},
            )
        }
        composeRule.onNodeWithText("Hand over the tablet").assertIsDisplayed()
        save("5-setup-lock")
    }

    @Test
    fun home_showsWhatToKeepWatchingAndEveryShow() {
        var opened: KidsTile? = null
        show {
            HomeContent(
                state = HomeUiState(
                    loading = false,
                    sections = listOf(KidsSection.Shows, KidsSection.Films, KidsSection.Stories),
                    tiles = SHOWS,
                    keepWatching = CARDS,
                    status = status(watchedMinutes = 20),
                ),
                onSection = {}, onTile = { opened = it }, onKeepWatching = {}, onGrownUps = {}, onRetry = {},
            )
        }
        composeRule.onNodeWithText("Peppa Pig").assertIsDisplayed().performClick()
        assertEquals("s3", opened?.id)
        save("6-home")
    }

    @Test
    fun home_withNothingPartWatchedIsAllTiles() {
        show {
            HomeContent(
                state = HomeUiState(
                    loading = false,
                    sections = listOf(KidsSection.Shows, KidsSection.Films),
                    selected = KidsSection.Films,
                    tiles = SHOWS.map { it.copy(section = KidsSection.Films) },
                    status = status(watchedMinutes = 0),
                ),
                onSection = {}, onTile = {}, onKeepWatching = {}, onGrownUps = {}, onRetry = {},
            )
        }
        save("6-home-tiles-only")
    }

    @Test
    fun home_saysWhenThereIsNoWifiAndNothingSaved() {
        show {
            HomeContent(
                state = HomeUiState(loading = false, savedOnly = true, problem = HomeProblem.Offline),
                onSection = {}, onTile = {}, onKeepWatching = {}, onGrownUps = {}, onRetry = {},
            )
        }
        composeRule.onNodeWithText("No Wi-Fi").assertIsDisplayed()
        save("6-home-offline")
    }

    @Test
    fun home_isTheGoodnightScreenOnceTimeIsUp() {
        show {
            HomeContent(
                state = HomeUiState(loading = false, tiles = SHOWS, status = status(watchedMinutes = 45)),
                onSection = {}, onTile = {}, onKeepWatching = {}, onGrownUps = {}, onRetry = {},
            )
        }
        composeRule.onNodeWithText("All done for today").assertIsDisplayed()
        save("9-times-up")
    }

    @Test
    fun bedtime_saysNightNight() {
        show { TimesUpContent(reason = StopReason.Bedtime, onGrownUps = {}) }
        composeRule.onNodeWithText("Night night. See you tomorrow.").assertIsDisplayed()
        save("9-times-up-bedtime")
    }

    @Test
    fun show_listsEpisodesAndPlaysTheNextOne() {
        var played: String? = null
        show {
            ShowContent(
                state = ShowUiState(loading = false, show = BLUEY, season = 1, episodes = EPISODES, upNext = EPISODES[2]),
                onBack = {}, onPlay = { played = it }, onSeason = {}, onRetry = {},
            )
        }
        composeRule.onNodeWithContentDescription("Play").performClick()
        assertEquals("e3", played)
        composeRule.onNodeWithContentDescription("Episode 1, watched").assertIsDisplayed()
        save("7-show")
    }

    @Test
    fun player_showsItsFewBigControls() {
        show {
            PlayerContent(
                state = PlayerUiState(
                    stage = PlayerStage.Playing, title = "Bluey", episodeNumber = 3, next = EPISODES[3],
                    status = status(watchedMinutes = 20), showStars = true,
                ),
                playing = true, buffering = false, progress = 0.4f, actions = NO_ACTIONS,
            )
        }
        composeRule.onNodeWithContentDescription("Pause").assertIsDisplayed()
        save("8-player")
    }

    @Test
    fun player_lockedShowsOnlyThePadlock() {
        show {
            PlayerContent(
                state = PlayerUiState(stage = PlayerStage.Playing, title = "Bluey", episodeNumber = 3, locked = true),
                playing = true, buffering = false, progress = 0.4f, actions = NO_ACTIONS,
            )
        }
        composeRule.onNodeWithContentDescription("Pause").assertDoesNotExist()
        save("8-player-locked")
    }

    @Test
    fun whatNext_offersTheNextEpisodeAgainOrHome() {
        var next = false
        show {
            PlayerContent(
                state = PlayerUiState(
                    stage = PlayerStage.WhatNext, title = "Bluey", episodeNumber = 3, next = EPISODES[3],
                    status = status(watchedMinutes = 32),
                ),
                playing = false, buffering = false, progress = 1f,
                actions = PlayerActions({}, {}, {}, {}, {}, {}, { next = true }, {}, {}, {}),
            )
        }
        composeRule.onNodeWithText("13 minutes left today").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Bluey, episode 4").performClick()
        assertEquals(true, next)
        save("8-what-next")
    }

    @Test
    fun player_saysWhenSomethingWontPlay() {
        show {
            PlayerContent(
                state = PlayerUiState(stage = PlayerStage.Problem),
                playing = false, buffering = false, progress = 0f, actions = NO_ACTIONS,
            )
        }
        composeRule.onNodeWithText("This one won't play").assertIsDisplayed()
        save("8-player-problem")
    }

    @Test
    fun story_hasPlayAndSkipButtons() {
        show {
            StoryContent(
                title = "The Gruffalo", coverUrl = null, coverThumbhash = null, loading = false, failed = false,
                playing = true, progress = 0.3f, onBack = {}, onPlayPause = {}, onBackward = {}, onForward = {}, onRetry = {},
            )
        }
        composeRule.onNodeWithText("The Gruffalo").assertIsDisplayed()
        save("10-story")
    }

    @Test
    fun gate_asksForThePin() {
        show { GrownUpsGate(isPin = { it == "1234" }, onPassed = {}, onDismiss = {}) }
        composeRule.onNodeWithText("Grown-ups only").assertIsDisplayed()
        save("11-gate")
    }

    @Test
    fun grownUps_everyPageDraws() {
        var page by mutableStateOf(GrownUpsPage.Today)
        show {
            GrownUpsContent(
                state = GROWN_UPS, page = page, onPage = {},
                tablet = TabletState(pinned = true, canBeHomeScreen = false, isHomeScreen = false),
                actions = GrownUpsActions(),
            )
        }
        for (next in GrownUpsPage.entries) {
            page = next
            save("12-grown-ups-${next.name.lowercase()}")
        }
    }

    @Test
    fun downloads_listsWhatIsSavedAndWhatCouldBe() {
        show {
            DownloadsContent(
                DownloadsUiState(
                    loading = false,
                    library = mapOf(KidsSection.Shows to SHOWS),
                    saved = listOf(
                        saved("e1", 1, SavedState.Saved, 1f),
                        saved("e2", 2, SavedState.Saving, 0.4f),
                    ),
                    freeBytes = 12_000_000_000,
                ),
                DownloadsActions(),
            )
        }
        composeRule.onNodeWithText("Saving · 40%").assertIsDisplayed()
        save("13-downloads")
    }

    @Test
    fun downloads_showsAShowsEpisodes() {
        show {
            DownloadsContent(
                DownloadsUiState(
                    loading = false,
                    library = mapOf(KidsSection.Shows to SHOWS),
                    picked = SHOWS[0],
                    show = BLUEY.copy(seasons = listOf(1, 2)),
                    season = 1,
                    episodes = EPISODES,
                    saved = listOf(saved("e1", 1, SavedState.Saved, 1f)),
                ),
                DownloadsActions(),
            )
        }
        composeRule.onNodeWithText("Save this season").assertIsDisplayed()
        save("13-downloads-show")
    }

    private companion object {
        // A Tuesday at three in the afternoon: a 45-minute day, well before goodnight.
        val NOW: LocalDateTime = LocalDateTime.of(2026, 12, 8, 15, 0)

        fun status(watchedMinutes: Int): BudgetStatus =
            WatchBudget.status(KidsSettings(), DayUsage(day = "2026-12-08", watchedSeconds = watchedMinutes * 60), NOW)

        fun tile(id: String, title: String) = KidsTile(id, title, KidsSection.Shows, artUrl = null, thumbhash = null, libraryId = 3)

        val SHOWS = listOf(
            tile("s1", "Bluey"), tile("s2", "Hey Duggee"), tile("s3", "Peppa Pig"), tile("s4", "Numberblocks"),
            tile("s5", "Sarah & Duck"), tile("s6", "Octonauts"), tile("s7", "Puffin Rock"), tile("s8", "Pingu"),
        )
        val CARDS = listOf(
            KeepWatching("e3", "s1", "Bluey", 1, 3, null, null, progress = 0.4f, runtimeMinutes = 7),
            KeepWatching("d9", "s2", "Hey Duggee", 2, 9, null, null, progress = 0f, runtimeMinutes = 7),
        )
        val BLUEY = KidsShow("s1", "Bluey", null, null, libraryId = 3, seasons = listOf(1))
        val EPISODES = (1..9).map { number ->
            KidsEpisode(
                contentId = "e$number", seasonNumber = 1, episodeNumber = number, title = "Episode name $number",
                artUrl = null, thumbhash = null, runtimeMinutes = 7,
                played = number < 3, progress = if (number == 3) 0.4f else 0f, fileId = number,
            )
        }
        val NO_ACTIONS = PlayerActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {})

        fun saved(id: String, number: Int, state: SavedState, progress: Float) = SavedItem(
            recordId = "r-$id", fileId = number, contentId = id, seriesId = "s1", section = KidsSection.Shows,
            title = "Bluey", episodeTitle = "Episode name $number", seasonNumber = 1, episodeNumber = number,
            artUrl = null, thumbhash = null, state = state, progress = progress, uri = null,
            sizeBytes = 180_000_000, durationSeconds = 420.0,
        )

        val GROWN_UPS = GrownUpsUiState(
            settings = KidsSettings(setupComplete = true),
            usage = DayUsage(
                day = "2026-12-08",
                watchedSeconds = 20 * 60,
                entries = listOf(
                    WatchedEntry("e1", "Bluey", "1", 7 * 60, 14 * 60 + 5),
                    WatchedEntry("e2", "Bluey", "2", 7 * 60, 14 * 60 + 13),
                    WatchedEntry("d1", "Hey Duggee", "4", 6 * 60, 14 * 60 + 40),
                ),
            ),
            status = status(watchedMinutes = 20),
            childName = "Mila",
            serverName = "Home",
            downloadCount = 4,
        )
    }
}
