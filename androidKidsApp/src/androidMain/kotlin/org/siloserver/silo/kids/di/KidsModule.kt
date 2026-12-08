package org.siloserver.silo.kids.di

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.siloserver.silo.common.network.AndroidDeviceMetadataProvider
import org.siloserver.silo.common.network.CleartextConsentStore
import org.siloserver.silo.common.network.DataStoreCleartextConsentStore
import org.siloserver.silo.common.network.SiloClientBuildIdentity
import org.siloserver.silo.common.profiles.ProfileLaunchPreferences
import org.siloserver.silo.common.settings.AndroidServerSettingsCache
import org.siloserver.silo.kids.BuildConfig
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

    // Nothing is downloaded yet, so playback always streams. Both are bound
    // now because start-up housekeeping and the players look them up.
    single { org.siloserver.silo.common.downloads.DownloadStorage(androidContext()) }
    single {
        org.siloserver.silo.common.downloads.OfflineMediaResolver(
            org.siloserver.silo.common.downloads.DownloadMetadataStore(get()),
            get(),
            get(),
        )
    }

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
        StartDestinationResolver(registry = get(), tokenManager = get(), authRepository = get(), cleartextConsent = get())
    }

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

    viewModel { HomeViewModel(profileRepository = get(), authRepository = get()) }
}

private const val KIDS_PROFILE_LAUNCH_PREFS = "silo_kids_profile_launch"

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
