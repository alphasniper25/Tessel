package dev.david.tessel.platform.update

import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.david.tessel.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.util.UUID
import javax.net.ssl.HttpsURLConnection

sealed interface UpdateState {
    data object Idle : UpdateState
    data class Checking(val manual: Boolean) : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data class NeedsPermission(val release: Release) : UpdateState
    data class Ready(val release: Release, internal val file: File) : UpdateState
    data class Confirm(val release: Release, internal val intent: Intent) : UpdateState
    data class Installing(val release: Release) : UpdateState
    data class Failed(val message: String, val release: Release? = null) : UpdateState
}

class Updater(private val app: Application) : AndroidViewModel(app) {
    private val preferences = app.getSharedPreferences("test-updates", Context.MODE_PRIVATE)
    private val manager = app.packageManager
    private val stateFlow = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state = stateFlow.asStateFlow()
    private val channelFlow = MutableStateFlow(
        UpdateChannel.entries.firstOrNull { it.name == preferences.getString("channel", null) }
            ?: UpdateChannel.EXPERIMENTAL,
    )
    val channel = channelFlow.asStateFlow()

    private val installedInfo = manager.getPackageInfo(app.packageName, signingFlag())
    val installed: String = installedInfo.versionName ?: "Unknown"
    val installedCode: Long = installedInfo.buildCode()
    val updatesEnabled = BuildConfig.DEBUG && app.packageName == TestReleaseChannel.PACKAGE &&
        installedInfo.signerSha256() == TestReleaseChannel.SIGNER_SHA256
    private val staging = File(app.cacheDir, "tessel-test-update-${UUID.randomUUID()}.apk")
    private var startupChecked = false
    @Volatile private var installSession: Int? = null
    private val resultListener: (Intent) -> Unit = ::onInstallResult

    init {
        if (updatesEnabled) InstallBus.listener = resultListener
    }

    override fun onCleared() {
        if (InstallBus.listener === resultListener) InstallBus.listener = null
        super.onCleared()
    }

    /** One automatic foreground check across activity recreation. Startup failures stay silent. */
    fun checkOnStartup() {
        if (startupChecked || !updatesEnabled) return
        startupChecked = true
        check(manual = false)
    }

    fun check() = check(manual = true)

    fun selectChannel(next: UpdateChannel) {
        if (!updatesEnabled || next == channelFlow.value || isBusy()) return
        channelFlow.value = next
        preferences.edit().putString("channel", next.name).apply()
        check()
    }

    fun dismiss() {
        if (!isBusy()) stateFlow.value = UpdateState.Idle
    }

    private fun isBusy(): Boolean =
        stateFlow.value.let { it is UpdateState.Checking || it is UpdateState.Downloading ||
            it is UpdateState.Ready || it is UpdateState.Installing || it is UpdateState.Confirm }

    private fun check(manual: Boolean) {
        if (!updatesEnabled || isBusy()) return
        val selected = channelFlow.value
        stateFlow.value = UpdateState.Checking(manual)
        viewModelScope.launch {
            stateFlow.value = try {
                val latest = withContext(Dispatchers.IO) {
                    val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000
                    app.cacheDir.listFiles()?.filter { file ->
                        file.name.startsWith("tessel-test-update-") && file.name.endsWith(".apk") && file.lastModified() < cutoff
                    }?.forEach { it.delete() }
                    fetch(selected)
                }
                when {
                    latest != null -> UpdateState.Available(latest)
                    manual -> UpdateState.UpToDate
                    else -> UpdateState.Idle
                }
            } catch (e: IOException) {
                if (manual) UpdateState.Failed((e as? UpdateFailure)?.message ?: "Could not check GitHub for updates. Try again when online.") else UpdateState.Idle
            } catch (_: JSONException) {
                if (manual) UpdateState.Failed("GitHub sent invalid release metadata.") else UpdateState.Idle
            }
        }
    }

    fun install(release: Release) {
        val current = stateFlow.value
        val eligible = when (current) {
            is UpdateState.Available -> current.release
            is UpdateState.NeedsPermission -> current.release
            is UpdateState.Failed -> current.release
            else -> null
        }
        if (!updatesEnabled || release != eligible) return
        if (!manager.canRequestPackageInstalls()) {
            stateFlow.value = UpdateState.NeedsPermission(release)
            return
        }
        stateFlow.value = UpdateState.Downloading(release, 0f)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { downloadAndVerify(release) }
                stateFlow.value = UpdateState.Ready(release, staging)
            } catch (e: IOException) {
                stateFlow.value = UpdateState.Failed((e as? UpdateFailure)?.message ?: "The update download stopped. Try again.", release)
            } catch (_: SecurityException) {
                stateFlow.value = UpdateState.Failed("Android could not verify the downloaded APK.", release)
            } finally {
                if (stateFlow.value !is UpdateState.Ready && stateFlow.value !is UpdateState.Installing) staging.delete()
            }
        }
    }

    fun openPermission(activity: ComponentActivity) {
        val current = stateFlow.value as? UpdateState.NeedsPermission ?: return
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", app.packageName, null))
        runCatching { activity.startActivity(intent) }.onFailure {
            stateFlow.value = UpdateState.Failed("Open Android settings and allow Tessel Test to install apps.", current.release)
        }
    }

    /** Called only while the host activity is resumed at an idle, offline-safe menu. */
    fun advance(activity: ComponentActivity) {
        when (val current = stateFlow.value) {
            is UpdateState.NeedsPermission -> if (manager.canRequestPackageInstalls()) install(current.release)
            is UpdateState.Ready -> {
                stateFlow.value = UpdateState.Installing(current.release)
                viewModelScope.launch {
                    try {
                        withContext(Dispatchers.IO) { hand(current.file) }
                    } catch (_: SecurityException) {
                        stateFlow.value = UpdateState.Failed("Android blocked the installation request.", current.release)
                    } catch (_: IOException) {
                        stateFlow.value = UpdateState.Failed("Could not start the Android installer.", current.release)
                    } finally {
                        current.file.delete()
                    }
                }
            }
            is UpdateState.Confirm -> {
                stateFlow.value = UpdateState.Installing(current.release)
                runCatching { activity.startActivity(current.intent) }.onFailure {
                    installSession?.let { id -> runCatching { manager.packageInstaller.abandonSession(id) } }
                    installSession = null
                    stateFlow.value = UpdateState.Failed("Could not open Android's installation confirmation.", current.release)
                }
            }
            else -> Unit
        }
    }

    private fun fetch(channel: UpdateChannel): Release? {
        val connection = connect(TestReleaseChannel.endpoint(channel))
        try {
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            return when (connection.responseCode) {
                HttpURLConnection.HTTP_NOT_FOUND -> null
                HttpURLConnection.HTTP_OK -> {
                    val response = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                        val buffer = CharArray(4096)
                        buildString {
                            while (true) {
                                val count = reader.read(buffer)
                                if (count < 0) break
                                append(buffer, 0, count)
                                if (length > 512 * 1024) throw UpdateFailure("The GitHub release response was too large.")
                            }
                        }
                    }
                    TestReleaseChannel.newerRelease(JSONObject(response), channel, installedCode)
                }
                else -> throw UpdateFailure("Could not check GitHub for updates. Try again when online.")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadAndVerify(release: Release) {
        val digest = MessageDigest.getInstance("SHA-256")
        val connection = openAsset(release.url)
        try {
            if (connection.contentLengthLong >= 0 && connection.contentLengthLong != release.bytes) {
                throw UpdateFailure("The download size does not match the approved APK.")
            }
            var written = 0L
            var shown = 0
            connection.inputStream.use { input ->
                staging.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        written += count
                        if (written > release.bytes) throw UpdateFailure("The download is larger than the approved APK.")
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        val percent = (written * 100 / release.bytes).toInt()
                        if (percent != shown) {
                            shown = percent
                            stateFlow.value = UpdateState.Downloading(release, percent / 100f)
                        }
                    }
                }
            }
            if (written != release.bytes || digest.digest().hexSha256() != release.sha256) {
                throw UpdateFailure("The download did not match the approved APK checksum.")
            }
        } finally {
            connection.disconnect()
        }

        val archive = manager.getPackageArchiveInfo(staging.path, signingFlag())
            ?: throw UpdateFailure("Android could not read the downloaded APK.")
        val minSdk = archive.applicationInfo?.minSdkVersion
        if (minSdk == null || minSdk > Build.VERSION.SDK_INT) throw UpdateFailure("This APK needs a newer Android version.")
        if (!TestReleaseChannel.matchesApk(archive.packageName, archive.buildCode(), archive.signerSha256(), release, installedCode)) {
            throw UpdateFailure("The APK has an incompatible package, build number or signing certificate.")
        }
    }

    private fun openAsset(url: URI): HttpsURLConnection {
        var next = url
        repeat(4) {
            val connection = connect(next)
            try {
                when (connection.responseCode) {
                    HttpURLConnection.HTTP_OK -> return connection
                    301, 302, 303, 307, 308 -> {
                        next = runCatching { URI(connection.getHeaderField("Location") ?: "") }.getOrNull()
                            ?.takeIf(TestReleaseChannel::trustedAssetRedirect)
                            ?: throw UpdateFailure("GitHub redirected the APK to an untrusted address.")
                    }
                    else -> throw UpdateFailure("Could not download the update from GitHub.")
                }
            } catch (e: IOException) {
                connection.disconnect()
                throw e
            }
            connection.disconnect()
        }
        throw UpdateFailure("GitHub sent too many download redirects.")
    }

    private fun connect(url: URI) = (url.toURL().openConnection() as HttpsURLConnection).apply {
        instanceFollowRedirects = false
        connectTimeout = 15_000
        readTimeout = 15_000
        setRequestProperty("User-Agent", "TESSEL-Test-Updater")
    }

    private fun hand(file: File) {
        val installer = manager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(TestReleaseChannel.PACKAGE)
        params.setSize(file.length())
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("tessel.apk", 0, file.length()).use { output ->
                    file.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
                // The system adds its result extras. Keep the mutable intent explicit and app-private.
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val result = PendingIntent.getBroadcast(app, id, Intent(app, InstallReceiver::class.java), flags)
                installSession = id
                session.commit(result.intentSender)
            }
        } catch (e: Exception) {
            installSession = null
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    private fun onInstallResult(intent: Intent) {
        val current = stateFlow.value as? UpdateState.Installing ?: return
        val session = installSession ?: return
        if (intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != session) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            else @Suppress("DEPRECATION") intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            if (confirm != null) {
                stateFlow.value = UpdateState.Confirm(current.release, confirm)
                return
            }
        }
        installSession = null
        stateFlow.value = when (status) {
            PackageInstaller.STATUS_SUCCESS -> UpdateState.Idle
            PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateState.Failed("The update was cancelled.", current.release)
            PackageInstaller.STATUS_FAILURE_STORAGE -> UpdateState.Failed("Not enough free space for the update.", current.release)
            PackageInstaller.STATUS_FAILURE_CONFLICT -> UpdateState.Failed("Android rejected the update because it conflicts with the installed app.", current.release)
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> UpdateState.Failed("Android found this APK incompatible with the device.", current.release)
            else -> UpdateState.Failed("Android did not install the verified APK.", current.release)
        }
    }
}

@Suppress("DEPRECATION")
private fun signingFlag(): Int = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

@Suppress("DEPRECATION")
private fun PackageInfo.buildCode(): Long = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()

@Suppress("DEPRECATION")
private fun PackageInfo.signerSha256(): String? {
    val signatures = if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners else this.signatures
    return signatures?.singleOrNull()?.toByteArray()?.let(::sha256)
}

private object InstallBus {
    @Volatile var listener: ((Intent) -> Unit)? = null
}

/** App-private callback from Android's system installer. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        InstallBus.listener?.invoke(intent)
    }
}
