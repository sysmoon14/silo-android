package org.siloserver.silo.kids

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.siloserver.silo.kids.data.DayUsage
import org.siloserver.silo.kids.data.FilmRule
import org.siloserver.silo.kids.data.ItemKind
import org.siloserver.silo.kids.data.KidsColour
import org.siloserver.silo.kids.data.KidsExtra
import org.siloserver.silo.kids.data.KidsItem
import org.siloserver.silo.kids.data.KidsPage
import org.siloserver.silo.kids.data.KidsRow
import org.siloserver.silo.kids.data.RowInfo
import org.siloserver.silo.kids.data.RowLayout
import org.siloserver.silo.kids.data.RowStyle
import org.siloserver.silo.kids.data.KidsEpisode
import org.siloserver.silo.kids.data.KidsSection
import org.siloserver.silo.kids.data.KidsSettings
import org.siloserver.silo.kids.data.KidsShow
import org.siloserver.silo.kids.data.KidsTile
import org.siloserver.silo.model.download.DownloadQuality
import org.siloserver.silo.kids.data.DownloadSize
import androidx.compose.ui.test.performTextInput
import org.siloserver.silo.kids.data.SavedItem
import org.siloserver.silo.kids.data.SavedState
import org.siloserver.silo.kids.data.WatchedEntry
import org.siloserver.silo.kids.limits.BudgetStatus
import org.siloserver.silo.kids.limits.StopReason
import org.siloserver.silo.kids.limits.WatchBudget
import org.siloserver.silo.kids.ui.browse.RowContent
import org.siloserver.silo.kids.ui.browse.RowUiState
import org.siloserver.silo.kids.ui.browse.SearchContent
import org.siloserver.silo.kids.ui.browse.SearchUiState
import org.siloserver.silo.kids.ui.grownups.DownloadsActions
import org.siloserver.silo.kids.ui.grownups.DownloadsContent
import org.siloserver.silo.kids.ui.grownups.DownloadsUiState
import org.siloserver.silo.kids.device.KidsRelease
import org.siloserver.silo.kids.device.UpdateState
import org.siloserver.silo.kids.ui.grownups.GrownUpsActions
import org.siloserver.silo.kids.ui.grownups.GrownUpsContent
import org.siloserver.silo.kids.ui.grownups.GrownUpsGate
import org.siloserver.silo.kids.ui.grownups.GrownUpsPage
import org.siloserver.silo.kids.ui.grownups.GrownUpsUiState
import org.siloserver.silo.kids.ui.grownups.TabletState
import org.siloserver.silo.kids.ui.home.HomeContent
import org.siloserver.silo.kids.ui.home.HomeProblem
import org.siloserver.silo.kids.ui.home.HomeUiState
import org.siloserver.silo.kids.ui.info.InfoContent
import org.siloserver.silo.kids.ui.info.InfoUiState
import org.siloserver.silo.kids.data.KidsInfo
import org.siloserver.silo.kids.data.KidsPicture
import org.siloserver.silo.kids.data.MoreLikeThis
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
import org.siloserver.silo.kids.ui.theme.KidsColors
import org.siloserver.silo.kids.ui.theme.KidsPalettes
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
    fun home_mixesEveryLibraryInRows() {
        var opened: KidsItem? = null
        var played: KidsItem? = null
        show {
            HomeContent(
                state = HOME.copy(status = status(watchedMinutes = 20)),
                onPage = {}, onItem = { opened = it }, onRow = {}, onSearch = {}, onGrownUps = {}, onRetry = {},
                onPlay = { played = it },
            )
        }
        composeRule.onNodeWithText("Keep watching").assertIsDisplayed()
        save("6-home")
        // A Keep watching card carries on straight away; any other picture opens its page.
        composeRule.onNodeWithContentDescription("Hey Duggee, episode 9").performClick()
        assertEquals("d9", played?.id)
        composeRule.onAllNodesWithText("Peppa Pig")[0].performClick()
        assertEquals("s3", opened?.id)
    }

    @Test
    fun home_isPinkWhenAGrownUpPicksPink() {
        KidsColors.palette = KidsPalettes.Pink
        try {
            show {
                HomeContent(
                    state = HOME.copy(status = status(watchedMinutes = 20), settings = KidsSettings(colour = KidsColour.Pink)),
                    onPage = {}, onItem = {}, onRow = {}, onSearch = {}, onGrownUps = {}, onRetry = {},
                )
            }
            save("6-home-pink")
        } finally {
            KidsColors.palette = KidsPalettes.Blue
        }
    }

    @Test
    fun home_aSectionPageEndsWithEverythingAToZ() {
        show {
            HomeContent(
                state = HOME.copy(
                    selected = KidsPage.Films,
                    rows = listOf(extraRow(KidsExtra.Favourites, FILMS.take(2))),
                    all = FILMS,
                    settings = KidsSettings(films = FilmRule.AskGrownUp),
                    status = status(watchedMinutes = 0),
                ),
                onPage = {}, onItem = {}, onRow = {}, onSearch = {}, onGrownUps = {}, onRetry = {},
            )
        }
        composeRule.onNodeWithText("Everything A to Z").assertIsDisplayed()
        save("6-home-films")
    }

    @Test
    fun home_saysWhenThereIsNoWifiAndNothingSaved() {
        show {
            HomeContent(
                state = HomeUiState(loading = false, savedOnly = true, problem = HomeProblem.Offline),
                onPage = {}, onItem = {}, onRow = {}, onSearch = {}, onGrownUps = {}, onRetry = {},
            )
        }
        composeRule.onNodeWithText("No Wi-Fi").assertIsDisplayed()
        save("6-home-offline")
    }

    @Test
    fun home_isTheGoodnightScreenOnceTimeIsUp() {
        show {
            HomeContent(
                state = HOME.copy(status = status(watchedMinutes = 45)),
                onPage = {}, onItem = {}, onRow = {}, onSearch = {}, onGrownUps = {}, onRetry = {},
            )
        }
        composeRule.onNodeWithText("All done for today").assertIsDisplayed()
        save("9-times-up")
    }

    @Test
    fun row_showsEverythingInOneRow() {
        show {
            RowContent(
                state = RowUiState(extra = KidsExtra.Quick, loading = false, items = SHOW_ITEMS + FILMS, status = status(watchedMinutes = 20)),
                onBack = {}, onItem = {}, onRetry = {}, onGrownUps = {},
            )
        }
        composeRule.onNodeWithText("Quick ones").assertIsDisplayed()
        save("14-row")
    }

    @Test
    fun info_showsAFilmThenMoreLikeIt() {
        var played = false
        show {
            InfoContent(
                state = InfoUiState(
                    item = FILMS[0], loading = false, info = FROZEN, status = status(watchedMinutes = 20),
                    more = MoreLikeThis(items = FILMS.drop(1), nextFilmId = FILMS[1].id),
                ),
                onBack = {}, onPlay = { played = true }, onGrownUps = {},
            )
        }
        composeRule.onNodeWithText("Frozen").assertIsDisplayed()
        composeRule.onNodeWithText("More like this").assertIsDisplayed()
        composeRule.onNodeWithText("Next film").assertIsDisplayed()
        save("16-info-film")
        composeRule.onNodeWithContentDescription("Play").performClick()
        assertEquals(true, played)
    }

    @Test
    fun info_showsThePadlockWhenAFilmNeedsAGrownUp() {
        show {
            InfoContent(
                state = InfoUiState(
                    item = FILMS[0], loading = false, info = FROZEN,
                    settings = KidsSettings(films = FilmRule.AskGrownUp), status = status(watchedMinutes = 20),
                ),
                onBack = {}, onPlay = {}, onGrownUps = {},
            )
        }
        composeRule.onNodeWithContentDescription("Play: a grown-up enters the PIN first").assertIsDisplayed()
    }

    @Test
    fun info_saysListenForAStory() {
        show {
            InfoContent(
                state = InfoUiState(
                    item = STORIES[0], loading = false,
                    info = KidsInfo(
                        id = "b1", kind = ItemKind.Story, title = "The Gruffalo", runtimeMinutes = 27,
                        overview = "A mouse takes a stroll through the deep dark wood.",
                        cover = KidsPicture("file:///none/cover.jpg", HASHES[2], 1f),
                    ),
                    status = status(watchedMinutes = 20),
                ),
                onBack = {}, onPlay = {}, onGrownUps = {},
            )
        }
        composeRule.onNodeWithContentDescription("Listen").assertIsDisplayed()
        save("16-info-story")
    }

    @Test
    fun search_findsFromTheFirstLetter() {
        var typed = ""
        show {
            SearchContent(
                state = SearchUiState(query = "B", results = SHOW_ITEMS.take(3) + FILMS.take(2), status = status(watchedMinutes = 20)),
                onBack = {}, onLetter = { typed += it }, onDelete = {}, onClear = {}, onListen = {}, onItem = {}, onGrownUps = {},
            )
        }
        composeRule.onNodeWithContentDescription("C").performClick()
        assertEquals("C", typed)
        save("15-search")
    }

    @Test
    fun player_saysWhenAFilmIsTooLongForToday() {
        var quick = false
        show {
            PlayerContent(
                state = PlayerUiState(stage = PlayerStage.TooLong),
                playing = false, buffering = false, progress = 0f,
                actions = PlayerActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, onQuickOnes = { quick = true }),
            )
        }
        composeRule.onNodeWithText("That one is too long for today").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Quick ones").performClick()
        assertEquals(true, quick)
        save("8-player-too-long")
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
        composeRule.onNodeWithContentDescription("Play episode 3, Duck Rescue").performClick()
        assertEquals("e3", played)
        composeRule.onNodeWithText("Big Splash").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Episode 1, Big Splash, watched").assertIsDisplayed()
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
    fun player_showsAPictureWhileDraggingTheBar() {
        var scrubbed: Float? = null
        var seekTo: Float? = null
        // A stand-in for a seek-bar picture: sky over grass.
        val still = android.graphics.Bitmap.createBitmap(320, 180, android.graphics.Bitmap.Config.ARGB_8888).apply {
            android.graphics.Canvas(this).apply {
                drawColor(android.graphics.Color.rgb(143, 208, 245))
                drawRect(0f, 110f, 320f, 180f, android.graphics.Paint().apply { color = android.graphics.Color.rgb(98, 181, 74) })
            }
        }.asImageBitmap()
        show {
            PlayerContent(
                state = PlayerUiState(stage = PlayerStage.Playing, title = "Frozen"),
                playing = true, buffering = false, progress = 0.3f, durationMs = 102 * 60_000L, thumbnail = still,
                actions = PlayerActions(
                    {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
                    onScrub = { scrubbed = it },
                    onSeek = { seekTo = it },
                ),
            )
        }
        val bar = composeRule.onNodeWithContentDescription("How far through: drag the ball to move")
        bar.performTouchInput {
            down(centerLeft + androidx.compose.ui.geometry.Offset(width * 0.3f, 0f))
            moveBy(androidx.compose.ui.geometry.Offset(width * 0.25f, 0f))
            moveBy(androidx.compose.ui.geometry.Offset(width * 0.05f, 0f))
        }
        assertEquals(true, (scrubbed ?: 0f) > 0.5f)
        save("8-player-scrub")
        bar.performTouchInput { up() }
        assertEquals(true, (seekTo ?: 0f) > 0.5f)
    }

    @Test
    fun info_offersCarryOnOrFromTheStart() {
        var fromStart: Boolean? = null
        show {
            InfoContent(
                state = InfoUiState(item = FILMS[0], loading = false, info = FROZEN.copy(progress = 0.4f), status = status(watchedMinutes = 20)),
                onBack = {}, onPlay = { fromStart = it }, onGrownUps = {},
            )
        }
        composeRule.onNodeWithContentDescription("Carry on").assertIsDisplayed()
        save("16-info-carry-on")
        composeRule.onNodeWithContentDescription("From the start").performClick()
        assertEquals(true, fromStart)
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
    fun grownUps_offersANewVersion() {
        var installed = false
        show {
            GrownUpsContent(
                state = GROWN_UPS.copy(
                    appVersion = "0.6.0",
                    update = UpdateState.Available(KidsRelease("0.7.0", 493500, "https://example.test/a.apk", 33_000_000)),
                ),
                page = GrownUpsPage.Tablet, onPage = {},
                tablet = TabletState(pinned = true, canBeHomeScreen = false, isHomeScreen = false),
                actions = GrownUpsActions(onInstallUpdate = { installed = true }),
            )
        }
        composeRule.onNodeWithText("0.6.0").assertIsDisplayed()
        save("12-grown-ups-update")
        composeRule.onNodeWithText("Install version 0.7.0").performClick()
        assertEquals(true, installed)
    }

    @Test
    fun downloads_listsWhatIsSavedAndWhatCouldBe() {
        var retried: String? = null
        show {
            DownloadsContent(
                DownloadsUiState(
                    loading = false,
                    library = mapOf(KidsSection.Shows to SHOWS),
                    saved = listOf(
                        saved("e1", 1, SavedState.Saved, 1f),
                        saved("e2", 2, SavedState.Saving, 0.4f),
                        saved("e3", 3, SavedState.Failed, 0.1f),
                    ),
                    freeBytes = 12_000_000_000,
                    sizes = listOf(
                        DownloadSize(DownloadQuality.Original, "Original"),
                        DownloadSize(DownloadQuality.Mbps5, "5 Mbps · up to 1080p"),
                        DownloadSize(DownloadQuality.Mbps2, "2 Mbps · up to 720p"),
                    ),
                    size = DownloadQuality.Mbps2,
                ),
                DownloadsActions(onRetry = { retried = it.contentId }),
            )
        }
        composeRule.onNodeWithText("Saving · 40%").assertIsDisplayed()
        composeRule.onNodeWithText("2 Mbps · up to 720p · about 900 MB an hour").assertIsDisplayed()
        save("13-downloads")
        composeRule.onNodeWithText("Try again").performClick()
        assertEquals("e3", retried)
    }

    @Test
    fun downloads_findsATitleAsTheGrownUpTypes() {
        var query by mutableStateOf("")
        show {
            DownloadsContent(
                DownloadsUiState(
                    loading = false,
                    library = mapOf(KidsSection.Shows to SHOWS),
                    query = query,
                ),
                DownloadsActions(onSearch = { query = it }),
            )
        }
        composeRule.onNodeWithContentDescription("Find a title").performTextInput("duck")
        composeRule.onNodeWithText("Sarah & Duck").assertIsDisplayed()
        composeRule.onNodeWithText("Bluey").assertDoesNotExist()
        save("13-downloads-search")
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
        // Blurred stand-ins: what a picture looks like while it loads.
        val HASHES = listOf(
            "1QcSHQRnh493V4dIh4eXh1h4kJUI", "3PcNNYSFeXh/d3eld0iHZoZgVwh2", "3OcRJYB4d3h/iIeHeEh3eIhw+j3A",
            "HBkSHYSIeHiPiHh8eJd4eTN0EEQG", "VggKDYAW6lZvdYd6d2iZh/p4GE/k",
        )
        // A Tuesday at three in the afternoon: a 45-minute day, well before goodnight.
        val NOW: LocalDateTime = LocalDateTime.of(2026, 12, 8, 15, 0)

        fun status(watchedMinutes: Int): BudgetStatus =
            WatchBudget.status(KidsSettings(), DayUsage(day = "2026-12-08", watchedSeconds = watchedMinutes * 60), NOW)

        fun tile(id: String, title: String) = KidsTile(id, title, KidsSection.Shows, artUrl = null, thumbhash = null, libraryId = 3)

        val SHOWS = listOf(
            tile("s1", "Bluey"), tile("s2", "Hey Duggee"), tile("s3", "Peppa Pig"), tile("s4", "Numberblocks"),
            tile("s5", "Sarah & Duck"), tile("s6", "Octonauts"), tile("s7", "Puffin Rock"), tile("s8", "Pingu"),
        )
        // A show's or film's backdrop, blurred as it is while it loads.
        fun item(id: String, title: String, kind: ItemKind = ItemKind.Show, runtime: Int? = 7) = KidsItem(
            id, kind, title, artUrl = null, thumbhash = null, libraryId = 3, runtimeMinutes = runtime,
            wideArtUrl = "file:///none/$id.jpg", wideThumbhash = HASHES[(id.hashCode() and 0xff) % HASHES.size],
        )

        val SHOW_ITEMS = SHOWS.map { item(it.id, it.title) }
        val FILMS = listOf(
            item("f1", "Frozen", ItemKind.Film, 102), item("f2", "Moana", ItemKind.Film, 107),
            item("f3", "Paddington", ItemKind.Film, 95), item("f4", "The Snowman", ItemKind.Film, 26),
            item("f5", "Room on the Broom", ItemKind.Film, 27), item("f6", "Zog", ItemKind.Film, 27),
        )
        val STORIES = listOf(item("b1", "The Gruffalo", ItemKind.Story), item("b2", "Owl Babies", ItemKind.Story))
        val CARDS = listOf(
            KidsItem("e3", ItemKind.Episode, "Bluey", null, null, seriesId = "s1", episodeNumber = 3, progress = 0.4f),
            KidsItem("d9", ItemKind.Episode, "Hey Duggee", null, null, seriesId = "s2", episodeNumber = 9, upNext = true),
            KidsItem("f1", ItemKind.Film, "Frozen", null, null, progress = 0.7f),
        )

        fun extraRow(extra: KidsExtra, items: List<KidsItem>, style: RowStyle = RowStyle.Tiles) =
            KidsRow(key = extra.key, title = null, extra = extra, style = style, items = items)

        val HOME = HomeUiState(
            loading = false,
            pages = listOf(KidsPage.Home, KidsPage.Shows, KidsPage.Films, KidsPage.Stories),
            rows = listOf(
                extraRow(KidsExtra.KeepWatching, CARDS, RowStyle.Cards),
                KidsRow(KidsRow.homeKey("recent"), "Recently added", null, RowStyle.Tiles, SHOW_ITEMS.reversed()),
                extraRow(KidsExtra.Shows, SHOW_ITEMS),
                extraRow(KidsExtra.Films, FILMS),
                extraRow(KidsExtra.Stories, STORIES),
            ),
        )
        val BLUEY = KidsShow(
            "s1", "Bluey", null, null, libraryId = 3, seasons = listOf(1, 2),
            backdropUrl = "file:///none/bluey.jpg", backdropThumbhash = HASHES[3],
            overview = "Bluey is a six-year-old dog who turns everyday family life into big games.",
        )
        private val NAMES = listOf(
            "Big Splash", "Rainy Day Picnic", "Duck Rescue", "The Lost Welly", "Puddle Party",
            "The Very Windy Hill and the Runaway Kite", "Rainbow Hunt", "Muddy Boots", "Bath Time",
        )
        val EPISODES = (1..9).map { number ->
            KidsEpisode(
                contentId = "e$number", seasonNumber = 1, episodeNumber = number, title = NAMES[number - 1],
                artUrl = null, thumbhash = null, runtimeMinutes = 7,
                played = number < 3, progress = if (number == 3) 0.4f else 0f, fileId = number,
            )
        }
        val FROZEN = KidsInfo(
            id = "f1", kind = ItemKind.Film, title = "Frozen", runtimeMinutes = 102,
            overview = "Anna sets off on an adventure with Kristoff, his reindeer Sven and a snowman called Olaf to find her sister Elsa.",
            backdrop = KidsPicture("file:///none/backdrop.jpg", HASHES[0], 16f / 9f),
            cover = KidsPicture("file:///none/poster.jpg", HASHES[1], 2f / 3f),
        )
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
            rows = mapOf(
                KidsPage.Home to RowLayout()
                    .remember(HOME.rows.map { it.info() } + RowInfo(KidsExtra.Favourites.key, extra = KidsExtra.Favourites))
                    .withVisible(KidsExtra.Favourites.key, visible = false),
            ),
        )
    }
}
