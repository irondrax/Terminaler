package de.irondrax.terminaler.mobile.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import de.irondrax.terminaler.mobile.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: AppRelease) : UpdateState
    data class Downloading(val release: AppRelease, val progress: Float) : UpdateState
    data class Downloaded(val release: AppRelease, val file: File) : UpdateState
    /** [release] ist gesetzt, wenn das Herunterladen fehlschlug (dann ist "Erneut versuchen" möglich). */
    data class Error(val message: String, val release: AppRelease? = null) : UpdateState
}

data class AppRelease(val version: String, val apkUrl: String, val pageUrl: String, val notes: String)

@Serializable
private data class GhAsset(val name: String, @SerialName("browser_download_url") val url: String)

@Serializable
private data class GhRelease(
    @SerialName("tag_name") val tag: String,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("html_url") val htmlUrl: String = "",
    val body: String? = null,
    val assets: List<GhAsset> = emptyList(),
)

object Versions {
    const val TAG_PREFIX = "android-v"

    /** Vergleicht Versionsnummern wie 1.2.10 und 1.2.9 (Zusätze wie "-debug" werden ignoriert). */
    fun compare(a: String, b: String): Int {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val pa = parts(a)
        val pb = parts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val d = pa.getOrElse(i) { 0 } - pb.getOrElse(i) { 0 }
            if (d != 0) return d
        }
        return 0
    }

    /** Neueste Android-Version aus der Release-Liste von GitHub (Desktop-Releases werden ignoriert). */
    internal fun newest(json: String): AppRelease? {
        val parser = Json { ignoreUnknownKeys = true }
        return parser.decodeFromString<List<GhRelease>>(json)
            .filter { !it.draft && !it.prerelease && it.tag.startsWith(TAG_PREFIX) }
            .mapNotNull { r ->
                val apk = r.assets.firstOrNull { it.name.endsWith(".apk") } ?: return@mapNotNull null
                AppRelease(r.tag.removePrefix(TAG_PREFIX), apk.url, r.htmlUrl, r.body.orEmpty())
            }
            .maxWithOrNull { x, y -> compare(x.version, y.version) }
    }
}

/** Sucht auf GitHub nach einer neuen Version von Terminaler Mobile und installiert sie auf Knopfdruck. */
class Updater(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    private var job: Job? = null

    val currentVersion: String get() = BuildConfig.VERSION_NAME

    fun check(manual: Boolean = false) {
        if (job?.isActive == true) return
        // Ein gefundenes oder schon geladenes Update nicht durch die automatische Suche verwerfen.
        if (!manual && (_state.value is UpdateState.Available || _state.value is UpdateState.Downloaded)) return
        job = scope.launch {
            _state.value = UpdateState.Checking
            _state.value = try {
                val json = withContext(Dispatchers.IO) { httpGet(RELEASES_URL) }
                val newest = Versions.newest(json)
                if (newest != null && Versions.compare(newest.version, currentVersion) > 0) {
                    UpdateState.Available(newest)
                } else {
                    UpdateState.UpToDate
                }
            } catch (_: Exception) {
                if (manual) UpdateState.Error("Keine Verbindung zu GitHub. Bitte später erneut versuchen.") else UpdateState.Idle
            }
        }
    }

    fun download() {
        val release = when (val s = _state.value) {
            is UpdateState.Available -> s.release
            is UpdateState.Error -> s.release ?: return
            else -> return
        }
        job = scope.launch {
            _state.value = UpdateState.Downloading(release, 0f)
            _state.value = try {
                val file = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                    dir.listFiles()?.forEach { it.delete() }
                    val target = File(dir, "Terminaler-Mobile-${release.version}.apk")
                    download(release.apkUrl, target) { p -> _state.value = UpdateState.Downloading(release, p) }
                    target
                }
                UpdateState.Downloaded(release, file)
            } catch (_: Exception) {
                UpdateState.Error("Das Update konnte nicht heruntergeladen werden.", release)
            }
        }
    }

    /** Öffnet den Android-Installer. Beim ersten Mal fragt Android, ob Terminaler Mobile Apps installieren darf. */
    fun install() {
        val s = _state.value as? UpdateState.Downloaded ?: return
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", s.file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun dismiss() {
        if (_state.value !is UpdateState.Downloading) _state.value = UpdateState.Idle
    }

    private fun open(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "Terminaler-Mobile")
        return c
    }

    private fun httpGet(url: String): String {
        val c = open(url)
        try {
            if (c.responseCode != 200) throw IllegalStateException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun download(url: String, target: File, onProgress: (Float) -> Unit) {
        val c = open(url)
        c.setRequestProperty("Accept", "application/octet-stream")
        try {
            if (c.responseCode != 200) throw IllegalStateException("HTTP ${c.responseCode}")
            val total = c.contentLengthLong.takeIf { it > 0 }
            var done = 0L
            var lastReport = 0L
            c.inputStream.use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total != null && done - lastReport > 256 * 1024) {
                            lastReport = done
                            onProgress(done.toFloat() / total)
                        }
                    }
                }
            }
        } finally {
            c.disconnect()
        }
    }

    companion object {
        const val RELEASES_URL = "https://api.github.com/repos/irondrax/Terminaler/releases?per_page=100"
    }
}
