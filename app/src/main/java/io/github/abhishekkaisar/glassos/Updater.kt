package io.github.abhishekkaisar.glassos

import android.app.PendingIntent
import android.annotation.TargetApi
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object Updater {
    data class Release(val version: String, val apkUrl: String)

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private const val RELEASES_URL = "https://api.github.com/repos/Angelalrr/vitro-tv/releases?per_page=1"
    private val versionPattern = Regex("^v?(\\d+)\\.(\\d+)\\.(\\d+)")

    fun check(onResult: (Release?) -> Unit, onError: () -> Unit) {
        worker.execute {
            try {
                val release = checkLatest()
                main.post { onResult(release) }
            } catch (e: Exception) {
                WLog.i("update check failed: $e")
                main.post { onError() }
            }
        }
    }

    fun install(
        context: Context,
        release: Release,
        onProgress: (Int) -> Unit,
        onStatus: (String) -> Unit,
        onStarted: () -> Unit,
        onError: () -> Unit
    ) {
        val app = context.applicationContext
        worker.execute {
            val apk = File(app.cacheDir, "vitrotv-update.apk")
            var session: PackageInstaller.Session? = null
            try {
                download(release.apkUrl, apk) { percent -> main.post { onProgress(percent) } }
                main.post { onProgress(100) }
                main.post { onStatus("Preparando la instalación…") }
                val installer = app.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                val installSession = installer.openSession(installer.createSession(params))
                session = installSession
                apk.inputStream().buffered().use { input ->
                    installSession.openWrite("vitrotv-update.apk", 0, apk.length()).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                        }
                        installSession.fsync(output)
                    }
                }
                val intent = Intent(app, UpdateInstallReceiver::class.java)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val pending = PendingIntent.getBroadcast(app, 9042, intent, flags)
                installSession.commit(pending.intentSender)
                session = null
                installSession.close()
                main.post { onStarted() }
            } catch (e: Exception) {
                WLog.i("update install failed: $e")
                session?.let {
                    try { it.abandon() } catch (abandonError: Exception) {
                        WLog.i("update session cleanup failed: $abandonError")
                    } finally {
                        try { it.close() } catch (closeError: Exception) {
                            WLog.i("update session close failed: $closeError")
                        }
                    }
                }
                main.post { onError() }
            } finally {
                if (apk.exists() && !apk.delete()) WLog.i("could not delete temporary update file")
            }
        }
    }

    @TargetApi(Build.VERSION_CODES.O)
    fun unknownSourcesSettings(context: Context): Intent =
        Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
            .setData(Uri.parse("package:${context.packageName}"))

    private fun checkLatest(): Release? {
        val connection = (URL(RELEASES_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "VitroTV")
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        try {
            if (connection.responseCode !in 200..299) throw IOException("release service returned ${connection.responseCode}")
            val releases = JSONArray(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            var latest: org.json.JSONObject? = null
            for (index in 0 until releases.length()) {
                val item = releases.optJSONObject(index) ?: continue
                if (!item.optBoolean("draft", true)) {
                    latest = item
                    break
                }
            }
            val release = latest ?: return null
            val tag = release.optString("tag_name").removePrefix("v")
            if (!isNewer(tag, BuildConfig.VERSION_NAME)) return null
            val assets = release.optJSONArray("assets") ?: throw IOException("release has no APK assets")
            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                val url = asset.optString("browser_download_url")
                if (url.endsWith(".apk", ignoreCase = true)) {
                    if (URL(url).protocol != "https") throw IOException("APK URL must use HTTPS")
                    return Release(tag, url)
                }
            }
            throw IOException("release has no APK asset")
        } finally {
            connection.disconnect()
        }
    }

    private fun isNewer(remote: String, current: String): Boolean {
        fun version(value: String): List<Long>? {
            val match = versionPattern.find(value) ?: return null
            return (1..3).map { match.groupValues[it].toLongOrNull() ?: return null }
        }
        val remoteParts = version(remote) ?: throw IOException("invalid remote version")
        val currentParts = version(current) ?: throw IOException("invalid installed version")
        for (index in 0..2) {
            if (remoteParts[index] != currentParts[index]) return remoteParts[index] > currentParts[index]
        }
        return false
    }

    private fun download(url: String, destination: File, progress: (Int) -> Unit) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "VitroTV")
        }
        try {
            if (connection.responseCode !in 200..299) throw IOException("APK download returned ${connection.responseCode}")
            val total = connection.contentLength.toLong()
            connection.inputStream.buffered().use { input ->
                destination.outputStream().buffered().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var received = 0L
                    var lastPercent = -1
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        received += count
                        if (total > 0) {
                            val percent = (received * 100 / total).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                progress(percent)
                            }
                        }
                    }
                }
            }
            if (!destination.isFile || destination.length() == 0L) throw IOException("empty APK download")
        } finally {
            connection.disconnect()
        }
    }
}

class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmation = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirmation != null) {
                    confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try { context.startActivity(confirmation) } catch (e: Exception) {
                        WLog.i("could not open installation confirmation: $e")
                        Toast.makeText(context, "No se pudo abrir la instalación.", Toast.LENGTH_LONG).show()
                    }
                }
            }
            else -> Toast.makeText(context, "No se pudo instalar la actualización.", Toast.LENGTH_LONG).show()
        }
    }
}
