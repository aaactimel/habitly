package com.habitly.app

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONException
import org.json.JSONObject

internal const val REPOSITORY_URL = "https://github.com/aaactimel/habitly"

internal fun newerRelease(tag: String, installed: String): String? {
    fun parts(version: String): List<Int>? {
        if (!version.matches(Regex("""[0-9]+\.[0-9]+\.[0-9]+"""))) return null
        return version.split('.').map { it.toIntOrNull() ?: return null }
    }

    val latest = parts(tag.removePrefix("v")) ?: return null
    val current = parts(installed) ?: return null
    val index = latest.indices.firstOrNull { latest[it] != current[it] } ?: return null
    return tag.takeIf { latest[index] > current[index] }
}

internal fun checkRelease(installed: String): String? {
    val endpoint = URL("https://api.github.com/repos/aaactimel/habitly/releases/latest")
    val connection = endpoint.openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout = 5000
        connection.readTimeout = 5000
        connection.setRequestProperty("User-Agent", "Habitly")
        if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
        val release = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
        if (release.optBoolean("draft") || release.optBoolean("prerelease")) return null
        newerRelease(release.getString("tag_name"), installed)
    } catch (_: IOException) {
        null
    } catch (_: JSONException) {
        null
    } finally {
        connection.disconnect()
    }
}
