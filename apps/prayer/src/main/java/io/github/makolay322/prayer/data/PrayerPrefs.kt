package io.github.makolay322.prayer.data

import android.content.Context
import android.content.SharedPreferences
import io.github.makolay322.prayer.domain.AsrSchool
import io.github.makolay322.prayer.domain.CalcMethod
import io.github.makolay322.prayer.domain.HijriCalendar
import io.github.makolay322.prayer.domain.LlmProvider
import io.github.makolay322.prayer.domain.Madhhab
import io.github.makolay322.prayer.domain.NotificationMask
import io.github.makolay322.prayer.domain.PrayerCalc
import io.github.makolay322.prayer.domain.Schedule
import io.github.makolay322.prayer.domain.UrlPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.ZoneId
import java.util.Locale

/** The saved location. [zone] is null for a device or typed position (the phone's zone applies). */
data class Place(
    val lat: Double,
    val lon: Double,
    val name: String = "",
    val country: String = "",
    val zone: String? = null,
)

/** Widget colour choice; AUTO follows the wallpaper (background) or the contrast (text). */
enum class WidgetTone { AUTO, LIGHT, DARK }

data class PrayerSettings(
    val place: Place? = null,
    /** Null = automatic by country. */
    val method: CalcMethod? = null,
    val asr: AsrSchool = AsrSchool.STANDARD,
    val notifyMask: Int = 0,
    val hijriOffset: Int = 0,
    val showKandil: Boolean = true,
    val widgetBackground: WidgetTone = WidgetTone.AUTO,
    val widgetOpacity: Int = 90,
    val widgetInk: WidgetTone = WidgetTone.AUTO,
    val madhhab: Madhhab = Madhhab.HANAFI,
    val provider: LlmProvider = LlmProvider.GEMINI,
    val customBaseUrl: String = "",
    val customModel: String = "",
    /** Model chosen by the last successful key test of the current provider. */
    val model: String = "",
) {
    val zoneId: ZoneId
        get() = place?.zone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()

    val effectiveMethod: CalcMethod
        get() = method ?: CalcMethod.defaultFor(
            place?.country?.takeIf { it.isNotBlank() }
                ?: if (ZoneId.systemDefault().id == "Europe/Istanbul") "TR" else Locale.getDefault().country,
        )

    /** Base URL of the selected provider, or null when the custom one is not a valid HTTPS address. */
    val llmBaseUrl: String?
        get() = if (provider == LlmProvider.CUSTOM) UrlPolicy.normalize(customBaseUrl) else provider.baseUrl

    val llmModel: String
        get() = if (provider == LlmProvider.CUSTOM && customModel.isNotBlank()) customModel.trim()
        else model.ifBlank { provider.fallbackModel }

    fun schedule(): Schedule? {
        val p = place ?: return null
        val zone = zoneId
        val m = effectiveMethod
        return Schedule(zone) { date -> PrayerCalc.times(p.lat, p.lon, date, zone, m, asr) }
    }
}

/** All app settings in one SharedPreferences file, readable from receivers and the widget. */
class PrayerPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<PrayerSettings> = _state.asStateFlow()
    val current: PrayerSettings get() = _state.value

    private fun read(): PrayerSettings {
        val place = if (prefs.contains("lat")) {
            Place(
                lat = Double.fromBits(prefs.getLong("lat", 0)),
                lon = Double.fromBits(prefs.getLong("lon", 0)),
                name = prefs.getString("place_name", "").orEmpty(),
                country = prefs.getString("country", "").orEmpty(),
                zone = prefs.getString("zone", null),
            )
        } else null
        val provider = LlmProvider.fromId(prefs.getString("provider", null))
        return PrayerSettings(
            place = place,
            method = CalcMethod.fromKey(prefs.getString("method", null)),
            asr = AsrSchool.fromKey(prefs.getString("asr", null)),
            notifyMask = prefs.getInt("notify_mask", 0) and NotificationMask.ALL,
            hijriOffset = prefs.getInt("hijri_offset", 0).coerceIn(HijriCalendar.MIN_OFFSET, HijriCalendar.MAX_OFFSET),
            showKandil = prefs.getBoolean("kandil", true),
            widgetBackground = tone("w_bg"),
            widgetOpacity = prefs.getInt("w_alpha", 90).coerceIn(0, 100),
            widgetInk = tone("w_ink"),
            madhhab = Madhhab.fromKey(prefs.getString("madhhab", null)),
            provider = provider,
            customBaseUrl = prefs.getString("custom_url", "").orEmpty(),
            customModel = prefs.getString("custom_model", "").orEmpty(),
            model = prefs.getString("model_${provider.id}", "").orEmpty(),
        )
    }

    private fun tone(key: String) = WidgetTone.entries.getOrElse(prefs.getInt(key, 0)) { WidgetTone.AUTO }

    fun update(transform: (PrayerSettings) -> PrayerSettings) {
        val old = _state.value
        val s = transform(old)
        prefs.edit().apply {
            val p = s.place
            if (p == null) {
                remove("lat"); remove("lon"); remove("place_name"); remove("country"); remove("zone")
            } else {
                putLong("lat", p.lat.toBits()); putLong("lon", p.lon.toBits())
                putString("place_name", p.name); putString("country", p.country); putString("zone", p.zone)
            }
            putString("method", s.method?.key)
            putString("asr", s.asr.key)
            putInt("notify_mask", s.notifyMask)
            putInt("hijri_offset", s.hijriOffset)
            putBoolean("kandil", s.showKandil)
            putInt("w_bg", s.widgetBackground.ordinal)
            putInt("w_alpha", s.widgetOpacity)
            putInt("w_ink", s.widgetInk.ordinal)
            putString("madhhab", s.madhhab.key)
            putString("provider", s.provider.id)
            putString("custom_url", s.customBaseUrl)
            putString("custom_model", s.customModel)
            if (s.provider == old.provider) putString("model_${s.provider.id}", s.model)
        }.apply()
        // After switching provider, load that provider's remembered model.
        _state.value = if (s.provider == old.provider) s
        else s.copy(model = prefs.getString("model_${s.provider.id}", "").orEmpty())
    }

    /** Whether the user accepted that data goes to this host. */
    fun hasConsent(host: String) = prefs.getBoolean("consent_$host", false)
    fun giveConsent(host: String) = prefs.edit().putBoolean("consent_$host", true).apply()

    /** Time of the notification alarm currently armed, and of the last one delivered; 0 = none. */
    var armedAlarmAt: Long
        get() = prefs.getLong("alarm_armed", 0)
        set(value) = prefs.edit().putLong("alarm_armed", value).apply()

    var deliveredAlarmAt: Long
        get() = prefs.getLong("alarm_delivered", 0)
        set(value) = prefs.edit().putLong("alarm_delivered", value).apply()

    /** The in-app language, mirrored here for receivers on Android 12 and older. */
    var languageTag: String
        get() = prefs.getString("lang", "").orEmpty()
        set(value) = prefs.edit().putString("lang", value).apply()

    companion object {
        const val NAME = "prayer"
    }
}
