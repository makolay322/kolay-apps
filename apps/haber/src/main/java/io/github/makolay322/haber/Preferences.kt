package io.github.makolay322.haber

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import java.text.Normalizer

internal fun folded(raw: String) = Normalizer.normalize(raw, Normalizer.Form.NFC)
    .lowercase().replace("i\u0307", "i").replace('ı', 'i')

internal class Filters(mute: String, highlight: String) {
    private fun terms(value: String) = folded(value).split(',', '\n').map(String::trim).filter(String::isNotEmpty)
    private val muted = terms(mute)
    private val featured = terms(highlight)

    fun classify(item: Article, favoriteSource: Boolean): Boolean? {
        if (muted.isEmpty() && featured.isEmpty()) return favoriteSource
        val content = folded(item.title + "\n" + item.text)
        if (muted.any(content::contains)) return null
        return favoriteSource || featured.any(content::contains)
    }
}

internal class Preferences(context: Context) {
    private val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    val changes = MutableStateFlow(0)
    fun text(key: String) = prefs.getString(key, "").orEmpty()
    fun number(key: String, default: Int = 0) = prefs.getInt(key, default)
    fun flag(key: String, default: Boolean = false) = prefs.getBoolean(key, default)
    fun set(key: String, value: Any) {
        prefs.edit {
            when (value) {
                is Int -> putInt(key, value)
                is Boolean -> putBoolean(key, value)
                is String -> putString(key, value)
            }
        }
        changes.update { it + 1 }
    }
    fun resetSources() {
        prefs.edit {
            prefs.all.keys.filter { it.contains("feed/") || it.startsWith("order") }.forEach { remove(it) }
        }
        changes.update { it + 1 }
    }
    fun filters() = Filters(text("mute"), text("highlight"))
    fun ordered(group: String, rows: List<Source>): List<Source> {
        val order = JSONArray(text("order$group").ifEmpty { "[]" })
        val positions = (0 until order.length()).associateBy { order.getString(it) }
        return rows.sortedBy { positions[it.id] ?: Int.MAX_VALUE }
    }
    fun move(group: String, rows: List<Source>, index: Int, delta: Int) {
        val ids = rows.map { it.id }.toMutableList()
        ids.add(index + delta, ids.removeAt(index))
        set("order$group", JSONArray(ids).toString())
    }
}
