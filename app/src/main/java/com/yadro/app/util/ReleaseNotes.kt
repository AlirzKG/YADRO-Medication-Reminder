package com.yadro.app.util

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local release-notes model read from assets/release_notes.json.
 * The Telegram channel remains the official destination for the latest
 * versions; this file never invents an "update available" state.
 */
data class ReleaseNotes(
    val version: String,
    val versionCode: Int,
    val dateJalali: String,
    val features: List<String>,
    val fixes: List<String>,
    val announcement: String
)

object ReleaseNotesLoader {

    fun load(context: Context): ReleaseNotes? = runCatching {
        val text = context.assets.open("release_notes.json").bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        val latest = root.getJSONObject("latest")
        ReleaseNotes(
            version = latest.getString("version"),
            versionCode = latest.optInt("versionCode", 1),
            dateJalali = latest.optString("dateJalali", ""),
            features = latest.optJSONArray("features").toListSafe(),
            fixes = latest.optJSONArray("fixes").toListSafe(),
            announcement = latest.optString("announcement", "")
        )
    }.getOrNull()

    private fun JSONArray?.toListSafe(): List<String> {
        val array = this ?: return emptyList()
        return (0 until array.length()).map { array.getString(it) }
    }
}
