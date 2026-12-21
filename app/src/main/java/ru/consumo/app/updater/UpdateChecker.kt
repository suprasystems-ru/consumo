package ru.consumo.app.updater

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tag: String,
    val version: String,
    val apkUrl: String?,
    val releaseUrl: String,
    val notes: String?,
    val publishedAt: String?
)

object UpdateChecker {
    private const val RELEASES_URL = "https://api.github.com/repos/suprasystems-ru/consumo/releases/latest"

    fun fetchLatest(): Result<ReleaseInfo> = runCatching {
        val conn = (URL(RELEASES_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "CONSUMO-Android")
        }
        try {
            if (conn.responseCode !in 200..299) {
                error("HTTP " + conn.responseCode)
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name", "").trim()
            val assets = json.optJSONArray("assets")
            var apkUrl: String? = null
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", null)
                        break
                    }
                }
            }
            ReleaseInfo(
                tag = tag,
                version = tag.removePrefix("v").lowercase(),
                apkUrl = apkUrl,
                releaseUrl = json.optString("html_url", "https://github.com/suprasystems-ru/consumo/releases"),
                notes = json.optString("body", null),
                publishedAt = json.optString("published_at", null)
            )
        } finally {
            conn.disconnect()
        }
    }

    /** Compares dotted numeric versions like 1.10.0; ignores suffixes such as -dev. */
    fun isNewer(remote: String, installed: String): Boolean {
        fun parts(v: String): List<Int> = v
            .substringBefore('-')
            .split('.')
            .mapNotNull { it.toIntOrNull() }
        val a = parts(remote)
        val b = parts(installed)
        val size = maxOf(a.size, b.size)
        for (i in 0 until size) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
