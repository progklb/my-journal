package app.myjournal.data

import android.content.Context
import android.util.AtomicFile
import java.io.File

/**
 * Saves the journal as `gj.json` in the app's private files folder. Unlike a
 * WebView's localStorage this survives cache clears, and Android Auto Backup
 * picks it up so it follows the owner to a new phone or a reinstall.
 *
 * Writes go through [AtomicFile], so a crash mid-write keeps the last good copy.
 */
class Store(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "gj.json"))
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Null when there's nothing saved yet (first run). */
    fun load(): Result<Journal?> = runCatching {
        if (!file.baseFile.exists()) return@runCatching null
        Journal.fromJson(org.json.JSONObject(String(file.readFully(), Charsets.UTF_8)))
    }

    fun save(j: Journal): Result<Unit> = runCatching {
        val bytes = j.toJson().toString().toByteArray(Charsets.UTF_8)
        val out = file.startWrite()
        try {
            out.write(bytes)
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }

    /** Moves an unreadable file aside so a fresh start can't overwrite it. Returns its name. */
    fun quarantine(): String? = runCatching {
        val dest = File(file.baseFile.parentFile, "gj-unreadable-${System.currentTimeMillis()}.json")
        if (file.baseFile.renameTo(dest)) dest.name else null
    }.getOrNull()

    var followSystem: Boolean
        get() = prefs.getBoolean("followSystem", false)
        set(v) = prefs.edit().putBoolean("followSystem", v).apply()
    var darkThemeId: String
        get() = prefs.getString("themeDark", "punk") ?: "punk"
        set(v) = prefs.edit().putString("themeDark", v).apply()
    var lightThemeId: String
        get() = prefs.getString("themeLight", "bruise") ?: "bruise"
        set(v) = prefs.edit().putString("themeLight", v).apply()

    var themeId: String
        get() = prefs.getString("theme", "punk") ?: "punk"
        set(v) = prefs.edit().putString("theme", v).apply()
}
