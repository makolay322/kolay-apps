package io.github.makolay322.core.ui.i18n

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

data class AppLanguageOption(
    val tag: String,
    val nativeLabel: String,
)

object AppLanguageManager {
    val supported: List<AppLanguageOption> = listOf(
        AppLanguageOption("en", "English"),
        AppLanguageOption("tr", "Türkçe"),
        AppLanguageOption("es", "Español"),
        AppLanguageOption("pt-BR", "Português (Brasil)"),
        AppLanguageOption("de", "Deutsch"),
        AppLanguageOption("fr", "Français"),
        AppLanguageOption("ru", "Русский"),
        AppLanguageOption("ar", "العربية"),
        AppLanguageOption("hi", "हिन्दी"),
        AppLanguageOption("id", "Bahasa Indonesia"),
        AppLanguageOption("zh-CN", "简体中文"),
        AppLanguageOption("ja", "日本語"),
    )

    fun currentTag(): String {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) return ""
        val raw = locales[0]?.toLanguageTag().orEmpty()
        return normalizeTag(raw)
    }

    fun normalizeTag(raw: String): String {
        if (raw.isBlank()) return ""
        val lower = raw.lowercase()
        return when {
            lower == "in" || lower.startsWith("in-") -> "id"
            lower.startsWith("pt-br") -> "pt-BR"
            lower.startsWith("zh-cn") || lower.startsWith("zh-hans") -> "zh-CN"
            else -> supported.firstOrNull { it.tag.equals(raw, ignoreCase = true) }?.tag
                ?: supported.firstOrNull { it.tag.equals(raw.substringBefore('-'), ignoreCase = true) }?.tag
                ?: ""
        }
    }

    fun setLanguage(tag: String) {
        val locales = if (tag.isBlank()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(tag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }

    fun displayLabel(tag: String, systemDefaultLabel: String): String {
        if (tag.isBlank()) return systemDefaultLabel
        return supported.firstOrNull { it.tag == tag }?.nativeLabel ?: systemDefaultLabel
    }
}
