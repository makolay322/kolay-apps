package io.github.makolay322.prayer.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.makolay322.core.ui.components.KolayBottomBar
import io.github.makolay322.core.ui.components.KolayNavItem
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.AppearanceSettings
import io.github.makolay322.core.ui.theme.DarkModeChoice
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.core.ui.theme.ThemePreset
import io.github.makolay322.prayer.R
import io.github.makolay322.prayer.cards.greeting
import io.github.makolay322.prayer.data.AssetData
import io.github.makolay322.prayer.data.Locator
import io.github.makolay322.prayer.data.Place
import io.github.makolay322.prayer.data.PrayerPrefs
import io.github.makolay322.prayer.data.PrayerSettings
import io.github.makolay322.prayer.data.SecretStore
import io.github.makolay322.prayer.domain.Hadith
import io.github.makolay322.prayer.domain.HadithSelector
import io.github.makolay322.prayer.domain.NotificationMask
import io.github.makolay322.prayer.domain.Prayer
import io.github.makolay322.prayer.notify.Alarms
import io.github.makolay322.prayer.widget.PrayerWidget
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class PrayerTab(val id: String) {
    TODAY("today"),
    HADITH("hadith"),
    CARDS("cards"),
    HALAL("halal"),
    SETTINGS("settings"),
}

@Composable
fun prayerNavItems(): List<KolayNavItem> = listOf(
    KolayNavItem(PrayerTab.TODAY.id, stringResource(R.string.nav_today), KolayIcons.Clock),
    KolayNavItem(PrayerTab.HADITH.id, stringResource(R.string.nav_hadith), KolayIcons.Book),
    KolayNavItem(PrayerTab.CARDS.id, stringResource(R.string.nav_cards), KolayIcons.Card),
    KolayNavItem(PrayerTab.HALAL.id, stringResource(R.string.nav_halal), KolayIcons.Barcode),
    KolayNavItem(PrayerTab.SETTINGS.id, stringResource(R.string.nav_settings), KolayIcons.Settings),
)

/** Full-screen pages reached from a tab. */
private object Sub {
    const val NONE = ""
    const val QIBLA = "qibla"
    const val DAYS = "days"
    const val WIZARD = "wizard"
}

@Composable
fun PrayerApp(
    appearance: AppearanceSettings,
    onSelectPreset: (ThemePreset) -> Unit,
    onSelectDarkMode: (DarkModeChoice) -> Unit,
    currentLanguageTag: String,
    onSelectLanguage: (String) -> Unit,
    prefs: PrayerPrefs,
    secrets: SecretStore,
    resumeCount: Int,
) {
    val k = KolayThemeTokens.colors
    val context = LocalContext.current
    val locale = currentLocale()
    val scope = rememberCoroutineScope()
    val settings by prefs.state.collectAsState()
    var tab by rememberSaveable { mutableStateOf(PrayerTab.TODAY.id) }
    var sub by rememberSaveable { mutableStateOf(Sub.NONE) }
    var showLocation by rememberSaveable { mutableStateOf(false) }
    var pinned by remember { mutableStateOf<Hadith?>(null) }
    var locating by remember { mutableStateOf(false) }
    /** Re-read permission and key state after changes made outside Compose state. */
    var revision by remember { mutableIntStateOf(0) }

    val now by produceState(System.currentTimeMillis(), resumeCount) {
        while (true) {
            value = System.currentTimeMillis()
            delay(60_000 - value % 60_000 + 50)
        }
    }
    val hadiths by produceState(emptyList<Hadith>(), locale) { value = AssetData.hadiths(context, locale) }
    val today = Instant.ofEpochMilli(now).atZone(settings.zoneId).toLocalDate()
    val ofTheDay = remember(hadiths, today, settings.hijriOffset, settings.showKandil) {
        HadithSelector.ofTheDay(hadiths, today, HadithSelector.topicsFor(today, settings.hijriOffset, settings.showKandil))
    }

    fun update(transform: (PrayerSettings) -> PrayerSettings) {
        prefs.update(transform)
        Alarms.refresh(context)
    }

    fun setPlace(place: Place) {
        update { it.copy(place = place) }
        showLocation = false
    }

    val locationFailed = stringResource(R.string.location_failed)
    fun locate() {
        locating = true
        scope.launch {
            val place = Locator.locate(context)
            locating = false
            if (place != null) setPlace(place) else {
                Toast.makeText(context, locationFailed, Toast.LENGTH_LONG).show()
                showLocation = true
            }
        }
    }

    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) locate() else showLocation = true
    }
    val useMyLocation = {
        if (Locator.hasPermission(context)) locate()
        else locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    fun openSystem(intent: Intent) {
        runCatching { context.startActivity(intent) }
    }

    var askedNotifications by rememberSaveable { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        revision++
        Alarms.refresh(context)
    }
    val allowNotifications = {
        if (Build.VERSION.SDK_INT >= 33 && !askedNotifications) {
            askedNotifications = true
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openSystem(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        }
    }
    val allowExact = {
        if (Build.VERSION.SDK_INT >= 31) {
            openSystem(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName)),
            )
        }
    }

    val notificationsBlocked = remember(resumeCount, revision) { !Alarms.notificationsAllowed(context) }
    val exactBlocked = remember(resumeCount, revision) { !Alarms.canScheduleExact(context) }
    val hasKey = remember(settings, revision, sub) { SecretStore.slot(settings)?.let { secrets.has(it) } == true }

    val makeCard: (Hadith) -> Unit = {
        pinned = it
        tab = PrayerTab.CARDS.id
    }

    BackHandler(enabled = sub != Sub.NONE) { sub = Sub.NONE }
    BackHandler(enabled = sub == Sub.NONE && tab != PrayerTab.TODAY.id) { tab = PrayerTab.TODAY.id }

    Scaffold(
        containerColor = k.bg,
        bottomBar = {
            KolayBottomBar(
                items = prayerNavItems(),
                selectedId = tab,
                onSelect = {
                    tab = it
                    sub = Sub.NONE
                },
            )
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().background(k.bg).padding(innerPadding)) {
            when {
                sub == Sub.QIBLA -> QiblaScreen(settings.place, onBack = { sub = Sub.NONE }, onChooseLocation = { showLocation = true })
                sub == Sub.DAYS -> DaysScreen(settings, today, onBack = { sub = Sub.NONE })
                sub == Sub.WIZARD -> KeyWizard(prefs, settings, secrets, onClose = { sub = Sub.NONE })
                tab == PrayerTab.TODAY.id -> TodayScreen(
                    settings = settings,
                    now = now,
                    hadith = ofTheDay,
                    notificationsBlocked = notificationsBlocked,
                    exactBlocked = exactBlocked,
                    locating = locating,
                    actions = TodayActions(
                        chooseLocation = { showLocation = true },
                        useMyLocation = useMyLocation,
                        toggleNotification = { prayer, on ->
                            update { it.copy(notifyMask = NotificationMask.toggle(it.notifyMask, prayer, on)) }
                            if (on && !Alarms.notificationsAllowed(context)) allowNotifications()
                        },
                        allowNotifications = allowNotifications,
                        allowExactAlarms = allowExact,
                        openQibla = { sub = Sub.QIBLA },
                        openDays = { sub = Sub.DAYS },
                        makeCard = makeCard,
                    ),
                )
                tab == PrayerTab.HADITH.id -> HadithScreen(hadiths, makeCard)
                tab == PrayerTab.CARDS.id -> CardsScreen(
                    hadiths = hadiths,
                    greeting = run {
                        val times = remember(today, settings, settings.zoneId) { settings.schedule()?.day(today) }
                        // Without a location there is no solar timetable.
                        val fajr = times?.get(Prayer.FAJR.ordinal)
                            ?: today.atTime(6, 0).atZone(settings.zoneId).toInstant().toEpochMilli()
                        val maghrib = times?.get(Prayer.MAGHRIB.ordinal)
                            ?: today.atTime(18, 0).atZone(settings.zoneId).toInstant().toEpochMilli()
                        greeting(today, now, fajr, maghrib, settings.hijriOffset, settings.showKandil)
                    },
                    pinned = pinned,
                    onUnpin = { pinned = null },
                )
                tab == PrayerTab.HALAL.id -> HalalScreen(prefs, settings, secrets, onSetUpKey = { sub = Sub.WIZARD })
                else -> PrayerSettingsScreen(
                    appearance = appearance,
                    onSelectPreset = onSelectPreset,
                    onSelectDarkMode = onSelectDarkMode,
                    currentLanguageTag = currentLanguageTag,
                    onSelectLanguage = onSelectLanguage,
                    settings = settings,
                    hasKey = hasKey,
                    actions = PrayerSettingsActions(
                        update = { update(it) },
                        chooseLocation = { showLocation = true },
                        setUpKey = { sub = Sub.WIZARD },
                        removeKey = {
                            SecretStore.slot(settings)?.let { secrets.remove(it) }
                            revision++
                        },
                        addWidget = {
                            if (!PrayerWidget.requestPin(context)) {
                                Toast.makeText(context, R.string.widget_add_manually, Toast.LENGTH_LONG).show()
                            }
                        },
                    ),
                )
            }
        }
    }

    if (showLocation) {
        LocationSheet(
            locating = locating,
            onUseMine = useMyLocation,
            onPick = ::setPlace,
            onDismiss = { showLocation = false },
        )
    }
}
