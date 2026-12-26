@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.siloserver.silo.kids.di

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.qualifier.named
import org.siloserver.silo.common.di.AUDIOBOOK_PLAYBACK_SESSION_LIFECYCLE_QUALIFIER
import org.siloserver.silo.common.player.AudiobookPlayerViewModel
import org.siloserver.silo.common.player.video.VideoPlaybackSessionCoordinator
import org.siloserver.silo.common.player.video.VideoPlaybackStarter
import org.siloserver.silo.kids.data.KidsCatalog
import org.siloserver.silo.kids.data.KidsDownloads
import org.siloserver.silo.kids.playback.KidsVideoPlaybackStarter
import org.siloserver.silo.kids.ui.grownups.DownloadsViewModel
import org.siloserver.silo.kids.ui.player.PlayerViewModel
import org.siloserver.silo.kids.ui.show.ShowViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.koin.android.ext.koin.androidContext
import org.siloserver.silo.kids.device.KidsCrashReports
import org.siloserver.silo.kids.device.KidsUpdater
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.siloserver.silo.common.downloads.withNewConnections
import org.siloserver.silo.common.network.AndroidDeviceMetadataProvider
import org.siloserver.silo.common.network.CleartextConsentStore
import org.siloserver.silo.common.network.DataStoreCleartextConsentStore
import org.siloserver.silo.common.network.SiloClientBuildIdentity
import org.siloserver.silo.common.profiles.ProfileLaunchPreferences
import org.siloserver.silo.common.settings.AndroidServerSettingsCache
import org.siloserver.silo.common.di.AUDIOBOOK_PLAYBACK_SESSION_MANAGER_QUALIFIER
import org.siloserver.silo.common.player.AndroidSubtitlePresentation
import org.siloserver.silo.common.player.AudioCapabilityManager
import org.siloserver.silo.common.player.audio.PassthroughSuppressionScope
import org.siloserver.silo.common.player.PlaybackCapabilityDetector
import org.siloserver.silo.common.player.PlaybackSessionManager
import org.siloserver.silo.common.player.SubtitleManager
import org.siloserver.silo.kids.BuildConfig
import org.siloserver.silo.kids.data.KidsFavourites
import org.siloserver.silo.kids.data.KidsRowCache
import org.siloserver.silo.kids.ui.info.InfoViewModel
import org.siloserver.silo.kids.data.KidsRowsStore
import org.siloserver.silo.kids.data.KidsSettingsStore
import org.siloserver.silo.kids.ui.browse.RowViewModel
import org.siloserver.silo.kids.ui.browse.SearchViewModel
import org.siloserver.silo.kids.data.WatchLedger
import org.siloserver.silo.kids.device.KidsVoice
import org.siloserver.silo.kids.device.VolumeCap
import org.siloserver.silo.kids.limits.BudgetMonitor
import org.siloserver.silo.kids.ui.components.KidsFeedback
import org.siloserver.silo.kids.ui.grownups.GrownUpsViewModel
import org.siloserver.silo.kids.ui.KidsArtworkLayout
import org.siloserver.silo.kids.ui.home.HomeViewModel
import org.siloserver.silo.kids.ui.navigation.StartDestinationResolver
import org.siloserver.silo.kids.ui.setup.FindServerViewModel
import org.siloserver.silo.kids.ui.setup.PickChildViewModel
import org.siloserver.silo.kids.ui.setup.SignInViewModel
import org.siloserver.silo.model.feature.WatchPartyExposure
import org.siloserver.silo.network.AndroidServerRegistry
import org.siloserver.silo.network.CleartextOriginConsent
import org.siloserver.silo.network.EncryptedTokenManagerImpl
import org.siloserver.silo.network.ServerRegistry
import org.siloserver.silo.network.TokenManager
import org.siloserver.silo.network.createSecureSharedPrefs
import org.siloserver.silo.repository.DeviceLoginRepository

/**
 * Silo Kids' own wiring, loaded after the shared modules.
 *
 * The first half binds this app's copy of what every Silo Android app must
 * supply itself: where sign-ins and settings are stored on the device, the
 * offline database, and how the app names itself to the server. It follows
 * the phone and TV modules line for line, so a change there is easy to carry
 * over. The second half is the app's own screens.
 */
val kidsModule = module {
    single<CleartextConsentStore> { DataStoreCleartextConsentStore(androidContext()) }
    single<CleartextOriginConsent> { get<CleartextConsentStore>() }
    // One encrypted prefs handle shared by the server registry and the token
    // manager, as in the phone and TV apps.
    single<SharedPreferences> { createSecureSharedPrefs(androidContext()) }
    single<ServerRegistry> { AndroidServerRegistry(get(), get()) }

    // Replaces commonMain's in-memory TokenManager: this module is loaded
    // after sharedModules(), so its bindings win.
    single { EncryptedTokenManagerImpl(get(), get(), get()) }
    single<TokenManager> { get<EncryptedTokenManagerImpl>() }
    single<org.siloserver.silo.network.DurableLoginAuthorityProvider> { get<EncryptedTokenManagerImpl>() }
    single<org.siloserver.silo.repository.port.MembershipPort> {
        org.siloserver.silo.common.data.sync.RoomMembershipPort(
            get<org.siloserver.silo.common.data.db.SiloDatabase>(),
            get(), get(), get(), get(), get(),
        )
    }

    // Offline-first store: watch progress is written here first and sent to
    // the server when it can be reached.
    single { org.siloserver.silo.common.data.db.SiloDatabase.build(androidContext()) }
    single<org.siloserver.silo.common.data.sync.OutboxSyncScheduler> {
        val appContext = androidContext().applicationContext
        org.siloserver.silo.common.data.sync.OutboxSyncScheduler {
            org.siloserver.silo.common.data.sync.SyncWorker.enqueue(appContext)
        }
    }
    single<org.siloserver.silo.repository.port.UserItemStatePort> {
        val tokenManager: TokenManager = get()
        org.siloserver.silo.common.data.repository.RoomUserItemStateRepository(
            db = get(), ebookAuthorities = get(), identityTransitions = get(),
            snapshotProvider = { tokenManager.snapshotCurrentScope() },
            syncScheduler = get(),
        )
    }
    single<org.siloserver.silo.repository.ArtworkLayout> {
        val resources = androidContext().resources
        KidsArtworkLayout(
            screenWidthPx = { maxOf(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels) },
        )
    }
    single<org.siloserver.silo.repository.port.HomeCachePort> {
        val tokenManager: TokenManager = get()
        org.siloserver.silo.common.data.repository.RoomHomeCacheRepository(
            db = get(),
            snapshotProvider = { tokenManager.snapshotCurrentScope() },
            identityTransitions = get(),
            artwork = get(),
        )
    }
    single<org.siloserver.silo.repository.port.CatalogCachePort> {
        val tokenManager: TokenManager = get()
        org.siloserver.silo.common.data.repository.RoomCatalogCacheRepository(
            db = get(),
            snapshotProvider = { tokenManager.snapshotCurrentScope() },
            identityTransitions = get(),
            artwork = get(),
        )
    }
    single<org.siloserver.silo.repository.port.DownloadDeletionPort> {
        org.siloserver.silo.common.data.repository.RoomDownloadDeletionStore(
            db = get(), authorities = get(), devices = get(), identityTransitions = get(),
        )
    }
    single {
        val tokenManager: TokenManager = get()
        org.siloserver.silo.common.data.sync.SyncEngine(
            db = get(),
            personalDataApi = get(),
            memberships = get(),
            ebookReaderApi = get(), ebookAuthorities = get(),
            snapshotProvider = { tokenManager.snapshotCurrentScope() },
        )
    }

    single<AndroidServerSettingsCache> { AndroidServerSettingsCache(androidContext()) }
    single { SiloClientBuildIdentity(BuildConfig.BUILD_NUMBER, BuildConfig.RELEASE_CHANNEL) }
    // Crash reports go only to the family's server; see KidsCrashReports.
    single { KidsCrashReports(settings = get(), identity = get(), coordinator = get()) }
    single {
        KidsUpdater(
            context = androidContext(),
            repo = BuildConfig.UPDATE_REPO,
            installedCode = BuildConfig.VERSION_CODE.toLong(),
            releaseBuild = BuildConfig.RELEASE_CHANNEL != "dev",
        )
    }
    // Watch Party is not part of this app.
    single<WatchPartyExposure> {
        object : WatchPartyExposure {
            override val enabled: StateFlow<Boolean> = MutableStateFlow(false)
        }
    }
    // The server knows two Android clients by platform; a tablet is "android".
    single<org.siloserver.silo.network.DeviceMetadataProvider> {
        AndroidDeviceMetadataProvider(androidContext(), platform = "android", buildIdentity = get())
    }

    // Downloads, for watching without Wi-Fi. Bound as the phone binds them.
    single { org.siloserver.silo.common.downloads.DownloadStorage(androidContext()) }
    single { org.siloserver.silo.common.downloads.DownloadMetadataStore(get()) }
    // One-time import of a legacy download layout; nothing to import on a new
    // app, but the resolver and start-up housekeeping both ask for it.
    single { org.siloserver.silo.common.downloads.LegacyDownloadImporter(androidContext().filesDir, get()) }
    single { org.siloserver.silo.common.downloads.OfflineMediaResolver(get(), get(), get()) }
    single<org.siloserver.silo.repository.port.RevokedDownloadCleanupPort> {
        org.siloserver.silo.common.downloads.RevokedDownloadCleanup(androidContext(), get(), get())
    }
    single {
        org.siloserver.silo.common.downloads.DownloadEnqueuer(
            androidContext(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(),
        )
    }
    // Downloads use their own connections, so a long save never holds up browsing.
    single(org.siloserver.silo.common.downloads.DownloadHttp) {
        org.siloserver.silo.network.createSiloClient(
            tokenManager = get(),
            deviceMetadataProvider = getOrNull(),
            diagnosticsObserver = getOrNull(),
            cleartextOriginConsent = getOrNull(),
            accessChangeSignals = get(),
            http1Only = true,
        ).withNewConnections()
    }

    // What the shared player needs from each app. Subtitles are never shown
    // here, but the player cannot be built without a subtitle manager.
    single { SubtitleManager(libassBridge = get(), presentation = AndroidSubtitlePresentation.Phone) }
    single { AudioCapabilityManager(androidContext()) }
    single { PlaybackCapabilityDetector(androidContext(), get(), get(), get()) }
    single(AUDIOBOOK_PLAYBACK_SESSION_MANAGER_QUALIFIER) {
        PlaybackSessionManager(
            playbackRepository = get(),
            tokenManager = get(),
            networkEvidenceProvider = get(),
            passthroughSuppression = PassthroughSuppressionScope.None,
        )
    }
    single { org.siloserver.silo.common.audiobook.AudiobookBookmarksStore(androidContext().filesDir) }

    // This tablet always reopens as its one child, so the launch choice is
    // never consulted; the shared account housekeeping still records into it.
    single { ProfileLaunchPreferences(androidContext(), KIDS_PROFILE_LAUNCH_PREFS) }

    // Silo servers on the same Wi-Fi, for set-up. One browse per screen visit.
    single { org.siloserver.silo.common.discovery.LanServerProbe() }
    factory {
        val probe = get<org.siloserver.silo.common.discovery.LanServerProbe>()
        org.siloserver.silo.common.discovery.LanServerDiscovery(
            browser = org.siloserver.silo.common.discovery.NsdLanServiceBrowser(androidContext()),
            probeIdentity = probe::identity,
            fetchName = probe::name,
        )
    }

    single {
        StartDestinationResolver(
            registry = get(), tokenManager = get(), authRepository = get(), cleartextConsent = get(), settings = get(),
        )
    }

    // What a grown-up chose on this tablet, and what today has used.
    single { KidsSettingsStore(androidContext().getSharedPreferences(KIDS_SETTINGS_PREFS, Context.MODE_PRIVATE)) }
    single { WatchLedger(androidContext().getSharedPreferences(KIDS_LEDGER_PREFS, Context.MODE_PRIVATE)) }
    single { BudgetMonitor(settings = get(), ledger = get()) }
    // Which rows each page shows, what was opened most, and the rows' full lists while the app runs.
    single { KidsRowsStore(androidContext().getSharedPreferences(KIDS_ROWS_PREFS, Context.MODE_PRIVATE)) }
    single { KidsFavourites(androidContext().getSharedPreferences(KIDS_OPENED_PREFS, Context.MODE_PRIVATE)) }
    single { KidsRowCache() }
    single { KidsVoice(androidContext(), get()) }
    single<KidsFeedback> { get<KidsVoice>() }
    single { VolumeCap(androidContext(), get()) }

    // Set-up.
    viewModel { FindServerViewModel(authRepository = get(), cleartextConsent = get(), discovery = get()) }
    viewModel {
        SignInViewModel(
            authRepository = get(),
            tokenManager = get(),
            // Its own device-login state per screen visit.
            deviceLogin = DeviceLoginRepository(get()),
            serverRegistry = get(),
            deviceName = kidsDeviceName(androidContext()),
        )
    }
    viewModel { PickChildViewModel(profileRepository = get()) }

    // What Home and the show page read, and what is saved on the tablet.
    single { KidsCatalog(personal = get(), catalog = get(), sections = get(), recommendations = get()) }
    single {
        KidsDownloads(
            enqueuer = get(),
            repository = get(),
            metadata = get(),
            storage = get(),
            legacyImporter = get(),
            serverRegistry = get(),
            profileRepository = get(),
            settings = get(),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
    }

    // Starting a stream. Each Silo app binds its own starter; see KidsVideoPlaybackStarter.
    factory<VideoPlaybackStarter>(named(KIDS_STARTER)) {
        KidsVideoPlaybackStarter(
            catalogRepository = get(),
            playbackSessionManager = get(),
            profileRepository = get(),
            capabilityDetector = get(),
            playerSettingsStore = get(),
            sessionLifecycle = get(),
            reachabilityMonitor = get(),
            userItemStatePort = get(),
            seriesTrackChoiceWriter = get(),
        )
    }
    factory { VideoPlaybackSessionCoordinator(starter = get(named(KIDS_STARTER))) }

    viewModel {
        HomeViewModel(
            catalog = get(), downloads = get(), settingsStore = get(), budget = get(),
            rowsStore = get(), rowCache = get(), opened = get(),
        )
    }
    viewModel {
        RowViewModel(
            catalog = get(), rowCache = get(), settingsStore = get(), budget = get(), opened = get(),
            savedStateHandle = get(),
        )
    }
    viewModel {
        InfoViewModel(
            catalog = get(), rowCache = get(), settingsStore = get(), budget = get(),
            savedStateHandle = get(),
        )
    }
    viewModel { SearchViewModel(catalog = get(), downloads = get(), settingsStore = get(), budget = get(), opened = get(), rowCache = get()) }
    viewModel { ShowViewModel(catalog = get(), downloads = get(), settings = get(), savedStateHandle = get()) }
    viewModel {
        PlayerViewModel(
            coordinator = get(),
            sessionManager = get(),
            lifecycle = get(),
            userItemState = get(),
            finalWriter = get(),
            catalog = get(),
            downloads = get(),
            settings = get(),
            budget = get(),
            ledger = get(),
            manifests = get(),
            savedStateHandle = get(),
        )
    }
    // Stories play through Silo's shared audiobook player, bound as the phone and TV bind it.
    viewModel {
        AudiobookPlayerViewModel(
            catalogRepository = get(),
            playbackSessionManager = get(AUDIOBOOK_PLAYBACK_SESSION_MANAGER_QUALIFIER),
            playbackSessionLifecycle = get(AUDIOBOOK_PLAYBACK_SESSION_LIFECYCLE_QUALIFIER),
            capabilityDetector = get(),
            bookmarksStore = get(),
            userItemStatePort = get(),
            personalDataRepository = get(),
            outboxSyncScheduler = get(),
            finalPlaybackPositionWriter = get(),
            serverRegistry = get(),
            profileRepository = get(),
            offlineMediaResolver = get(),
            audiobookSettings = get(),
            playerSettings = get(),
            activePlayer = get(),
            seekIntervalStore = get(),
            audiobookSeekRouter = get(),
            savedStateHandle = get(),
        )
    }

    viewModel {
        GrownUpsViewModel(
            settingsStore = get(),
            ledger = get(),
            budget = get(),
            rowsStore = get(),
            profileRepository = get(),
            serverRegistry = get(),
            authRepository = get(),
            downloadCount = get<KidsDownloads>().savedCount,
            updater = get(),
            crashReports = get(),
        )
    }
    viewModel { DownloadsViewModel(catalog = get(), catalogRepository = get(), downloads = get()) }
}

private const val KIDS_STARTER = "kidsVideoPlaybackStarter"
private const val KIDS_PROFILE_LAUNCH_PREFS = "silo_kids_profile_launch"
private const val KIDS_SETTINGS_PREFS = "silo_kids_settings"
private const val KIDS_LEDGER_PREFS = "silo_kids_ledger"
private const val KIDS_ROWS_PREFS = "silo_kids_rows"
private const val KIDS_OPENED_PREFS = "silo_kids_opened"

/**
 * The name a grown-up sees on their phone when approving this tablet's
 * sign-in: the tablet's own name when it has one, else its model.
 */
internal fun kidsDeviceName(context: Context): String {
    val named = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
        runCatching { Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()
    } else {
        null
    }
    val device = named?.trim()?.takeIf { it.isNotEmpty() }
        ?: Build.MODEL?.trim()?.takeIf { it.isNotEmpty() }
        ?: "Tablet"
    return "Silo Kids on $device".take(MAX_DEVICE_NAME)
}

private const val MAX_DEVICE_NAME = 60
