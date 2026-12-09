package org.siloserver.silo.kids.device

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import androidx.core.net.toUri
import android.os.Build
import android.os.UserManager
import android.provider.Settings
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.siloserver.silo.network.SiloOkHttp
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** A newer Silo Kids on GitHub, ready to download. */
data class KidsRelease(
    val versionName: String,
    val versionCode: Long,
    val apkUrl: String,
    val sizeBytes: Long,
)

/** Why an update did not go ahead. */
enum class UpdateProblem {
    /** GitHub could not be reached, or the download broke off. */
    NoConnection,

    /** The download is not Silo Kids, is older, or is signed with another key. */
    NotTrusted,

    /** Android refused or could not finish the install. */
    InstallFailed,
}

/** Where the app's own update stands, for the grown-ups Tablet page. */
sealed interface UpdateState {
    data object Idle : UpdateState

    /** A build made for development: updates come from release builds. */
    data object ReleaseBuildsOnly : UpdateState

    data object Checking : UpdateState

    data object UpToDate : UpdateState

    data class Available(val release: KidsRelease) : UpdateState

    /** [fraction] is null while the size is unknown. */
    data class Downloading(val release: KidsRelease, val fraction: Float?) : UpdateState

    /** Android needs a grown-up to let Silo Kids install apps, once. */
    data class NeedsPermission(val release: KidsRelease) : UpdateState

    /**
     * This tablet user may not install apps: an Amazon Kids profile, or
     * another restricted profile. Installing from a grown-up's profile
     * updates every profile's copy.
     */
    data object Blocked : UpdateState

    /** Android's install prompt is up, or the install is running. */
    data class Installing(val release: KidsRelease) : UpdateState

    data class Failed(val problem: UpdateProblem, val release: KidsRelease?) : UpdateState
}

/**
 * Keeps Silo Kids up to date from the GitHub releases of [repo].
 *
 * A release counts when its tag starts with `kids-v` and it carries an APK
 * named `silo-kids-<version name>-<version code>.apk`. The APK is downloaded,
 * checked to be Silo Kids signed with the same key as this copy, and handed
 * to Android, which asks the grown-up to confirm.
 */
class KidsUpdater(
    private val context: Context,
    private val repo: String,
    private val installedCode: Long,
    private val releaseBuild: Boolean,
    private val client: OkHttpClient = defaultClient(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<UpdateState>(if (releaseBuild) UpdateState.Idle else UpdateState.ReleaseBuildsOnly)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var job: Job? = null
    private var lastChecked = 0L

    /** Checks unless it did so in the last half hour, or is busy. For when the grown-ups pages open. */
    fun checkIfStale(now: Long = System.currentTimeMillis()) {
        if (now - lastChecked < RECHECK_MILLIS) return
        check(now)
    }

    fun check(now: Long = System.currentTimeMillis()) {
        if (!releaseBuild || busy()) return
        lastChecked = now
        job = scope.launch {
            _state.value = UpdateState.Checking
            if (installsBlocked()) {
                _state.value = UpdateState.Blocked
                return@launch
            }
            val body = runCatching {
                val request = Request.Builder()
                    .url("https://api.github.com/repos/$repo/releases?per_page=20")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", USER_AGENT)
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("GitHub answered ${response.code}")
                    response.body?.string() ?: error("GitHub sent nothing")
                }
            }.getOrNull()
            if (body == null) {
                lastChecked = 0
                _state.value = UpdateState.Failed(UpdateProblem.NoConnection, null)
                return@launch
            }
            val release = runCatching { newestRelease(body, installedCode) }.getOrNull()
            _state.value = if (release == null) UpdateState.UpToDate else UpdateState.Available(release)
        }
    }

    /** Downloads the release on offer and asks Android to install it. */
    fun install() {
        val release = when (val current = _state.value) {
            is UpdateState.Available -> current.release
            is UpdateState.NeedsPermission -> current.release
            is UpdateState.Failed -> current.release
            else -> null
        } ?: return
        if (busy()) return
        if (installsBlocked()) {
            _state.value = UpdateState.Blocked
            return
        }
        if (!mayInstall()) {
            _state.value = UpdateState.NeedsPermission(release)
            return
        }
        job = scope.launch {
            _state.value = UpdateState.Downloading(release, null)
            val apk = runCatching { download(release) }.getOrNull()
            if (apk == null) {
                _state.value = UpdateState.Failed(UpdateProblem.NoConnection, release)
                return@launch
            }
            if (!trusted(apk, release)) {
                apk.delete()
                _state.value = UpdateState.Failed(UpdateProblem.NotTrusted, release)
                return@launch
            }
            _state.value = UpdateState.Installing(release)
            if (runCatching { commit(apk) }.isFailure) {
                _state.value = UpdateState.Failed(UpdateProblem.InstallFailed, release)
            }
        }
    }

    /** Android's page where a grown-up lets Silo Kids install apps. */
    fun permissionIntent(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }

    /** After the grown-up comes back from Android's settings, carry on with the install if they allowed it. */
    fun onReturned() {
        val current = _state.value
        if (current is UpdateState.NeedsPermission && mayInstall()) {
            _state.value = UpdateState.Available(current.release)
            install()
        }
    }

    /** What Android said about the install, from [KidsUpdateReceiver]. */
    internal fun onInstallStatus(intent: Intent) {
        val release = (_state.value as? UpdateState.Installing)?.release
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                if (confirm == null) {
                    _state.value = UpdateState.Failed(UpdateProblem.InstallFailed, release)
                } else {
                    runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        .onFailure { _state.value = UpdateState.Failed(UpdateProblem.InstallFailed, release) }
                }
            }
            // Android replaces the app and ends this process; this is rarely heard.
            PackageInstaller.STATUS_SUCCESS -> _state.value = UpdateState.UpToDate
            // The grown-up said no: offer it again.
            PackageInstaller.STATUS_FAILURE_ABORTED ->
                _state.value = release?.let { UpdateState.Available(it) } ?: UpdateState.Idle
            else -> _state.value = UpdateState.Failed(UpdateProblem.InstallFailed, release)
        }
    }

    private fun busy(): Boolean = job?.isActive == true

    private fun installsBlocked(): Boolean {
        val users = context.getSystemService(Context.USER_SERVICE) as? UserManager ?: return false
        val restrictions = buildList {
            add(UserManager.DISALLOW_INSTALL_APPS)
            add(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY)
        }
        return restrictions.any { runCatching { users.hasUserRestriction(it) }.getOrDefault(false) }
    }

    private fun mayInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    private fun download(release: KidsRelease): File {
        val folder = File(context.cacheDir, "updates").apply { mkdirs() }
        folder.listFiles()?.forEach { it.delete() }
        val apk = File(folder, "silo-kids-${release.versionCode}.apk")
        val request = Request.Builder().url(release.apkUrl).header("User-Agent", USER_AGENT).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Download answered ${response.code}")
            val body = response.body ?: error("Download sent nothing")
            val total = body.contentLength().takeIf { it > 0 } ?: release.sizeBytes.takeIf { it > 0 }
            var read = 0L
            var shown = -1
            body.byteStream().use { input ->
                apk.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        read += count
                        if (total != null) {
                            val percent = (read * 100 / total).toInt()
                            if (percent != shown) {
                                shown = percent
                                _state.value = UpdateState.Downloading(release, (read.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }
        }
        return apk
    }

    /**
     * The download must be Silo Kids, newer than this copy, and signed with
     * the same key. Android checks the key again when installing; checking
     * first gives a clear answer instead of a failed install.
     */
    private fun trusted(apk: File, release: KidsRelease): Boolean {
        val manager = context.packageManager
        @Suppress("DEPRECATION")
        val flags = PackageManager.GET_SIGNATURES or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else 0)
        val archive = manager.getPackageArchiveInfo(apk.path, flags) ?: return false
        if (archive.packageName != context.packageName) return false
        val code = PackageInfoCompat.getLongVersionCode(archive)
        if (code <= installedCode || code != release.versionCode) return false
        val installed = runCatching { manager.getPackageInfo(context.packageName, flags) }.getOrNull() ?: return false
        val theirs = signers(archive)
        val ours = signers(installed)
        // Some Android versions can't read an archive's signers; Android's own install check still applies.
        return theirs.isEmpty() || theirs == ours
    }

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): Set<String> {
        val certificates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && info.signingInfo != null) {
            val signing = info.signingInfo!!
            if (signing.hasMultipleSigners()) signing.apkContentsSigners else signing.signingCertificateHistory
        } else {
            info.signatures
        }
        return certificates.orEmpty().filterNotNull().map { sha256(it.toByteArray()) }.toSet()
    }

    private fun commit(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("silo-kids.apk", 0, apk.length()).use { output ->
                    input.copyTo(output)
                    session.fsync(output)
                }
            }
            val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val status = PendingIntent.getBroadcast(
                context,
                id,
                Intent(context, KidsUpdateReceiver::class.java).setPackage(context.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or mutable,
            )
            session.commit(status.intentSender)
        }
    }

    companion object {
        const val TAG_PREFIX = "kids-v"
        private const val USER_AGENT = "SiloKids-updater"
        private const val RECHECK_MILLIS = 30 * 60 * 1000L
        private const val BUFFER_BYTES = 64 * 1024
        private val ASSET = Regex("""silo-kids-(\d+(?:\.\d+)*)-(\d+)\.apk""")
        private val json = Json { ignoreUnknownKeys = true }

        /** No local route and no Silo credentials: this only talks to GitHub. */
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectionPool(SiloOkHttp.connectionPool)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()

        private fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        /**
         * The newest Silo Kids release in GitHub's release list that is newer
         * than [installedCode], or null when there is none.
         */
        internal fun newestRelease(body: String, installedCode: Long): KidsRelease? =
            json.decodeFromString(ListSerializer(GitHubRelease.serializer()), body)
                .asSequence()
                .filter { !it.draft && !it.prerelease && it.tag.startsWith(TAG_PREFIX) }
                .flatMap { it.assets.asSequence() }
                .mapNotNull { asset ->
                    val match = ASSET.matchEntire(asset.name) ?: return@mapNotNull null
                    val code = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
                    // Downloads come over https only.
                    if (!asset.url.startsWith("https://")) return@mapNotNull null
                    KidsRelease(match.groupValues[1], code, asset.url, asset.size)
                }
                .filter { it.versionCode > installedCode }
                .maxByOrNull { it.versionCode }
    }
}

@Serializable
internal data class GitHubRelease(
    @SerialName("tag_name") val tag: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAsset> = emptyList(),
)

@Serializable
internal data class GitHubAsset(
    val name: String = "",
    @SerialName("browser_download_url") val url: String = "",
    val size: Long = 0,
)

/** Hears back from Android's package installer while an update goes in. */
class KidsUpdateReceiver : BroadcastReceiver(), KoinComponent {
    private val updater: KidsUpdater by inject()

    override fun onReceive(context: Context, intent: Intent) {
        updater.onInstallStatus(intent)
    }
}
