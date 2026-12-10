package io.github.makolay322.qr.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.makolay322.core.ui.components.KolayBottomBar
import io.github.makolay322.core.ui.components.KolayBottomSheet
import io.github.makolay322.core.ui.components.KolayNavItem
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.AppearanceSettings
import io.github.makolay322.core.ui.theme.DarkModeChoice
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.core.ui.theme.ThemePreset
import io.github.makolay322.qr.R
import io.github.makolay322.qr.data.HistoryStore
import io.github.makolay322.qr.domain.QrClassifier
import io.github.makolay322.qr.update.UpdateBridge

enum class QrTab(val id: String) {
    SCAN("scan"),
    CREATE("create"),
    HISTORY("history"),
    SETTINGS("settings"),
}

@Composable
fun QrApp(
    activity: Activity,
    appearance: AppearanceSettings,
    onSelectPreset: (ThemePreset) -> Unit,
    onSelectDarkMode: (DarkModeChoice) -> Unit,
    currentLanguageTag: String,
    onSelectLanguage: (String) -> Unit,
    historyStore: HistoryStore,
    scanRequestSeq: Int,
    updateBridge: UpdateBridge,
) {
    val k = KolayThemeTokens.colors
    var selectedTab by rememberSaveable { mutableStateOf(QrTab.SCAN.id) }
    var activeResultRaw by rememberSaveable { mutableStateOf<String?>(null) }
    val historyItems by historyStore.items.collectAsState()

    LaunchedEffect(scanRequestSeq) {
        if (scanRequestSeq > 0) {
            selectedTab = QrTab.SCAN.id
            activeResultRaw = null
        }
    }

    val navItems = listOf(
        KolayNavItem(QrTab.SCAN.id, stringResource(R.string.nav_scan), KolayIcons.Camera),
        KolayNavItem(QrTab.CREATE.id, stringResource(R.string.nav_create), KolayIcons.Add),
        KolayNavItem(QrTab.HISTORY.id, stringResource(R.string.nav_history), KolayIcons.History),
        KolayNavItem(QrTab.SETTINGS.id, stringResource(R.string.nav_settings), KolayIcons.Settings),
    )

    Scaffold(
        containerColor = k.bg,
        bottomBar = {
            KolayBottomBar(
                items = navItems,
                selectedId = selectedTab,
                onSelect = { selectedTab = it },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(k.bg)
                .padding(innerPadding),
        ) {
            when (selectedTab) {
                QrTab.SCAN.id -> ScanScreen(
                    scanningPaused = activeResultRaw != null,
                    onCodeScanned = { code ->
                        historyStore.add(code)
                        activeResultRaw = code
                    },
                )
                QrTab.CREATE.id -> CreateScreen(activity = activity)
                QrTab.HISTORY.id -> HistoryScreen(
                    entries = historyItems,
                    onSelectEntry = { entry -> activeResultRaw = entry.content },
                    onDeleteEntry = { entry -> historyStore.delete(entry.id) },
                    onClearAll = { historyStore.clearAll() },
                )
                QrTab.SETTINGS.id -> QrSettingsScreen(
                    activity = activity,
                    appearance = appearance,
                    onSelectPreset = onSelectPreset,
                    onSelectDarkMode = onSelectDarkMode,
                    currentLanguageTag = currentLanguageTag,
                    onSelectLanguage = onSelectLanguage,
                    updateBridge = updateBridge,
                )
            }
        }
    }

    val resultRaw = activeResultRaw
    if (resultRaw != null) {
        val parsed = remember(resultRaw) { QrClassifier.classify(resultRaw) }
        KolayBottomSheet(onDismiss = { activeResultRaw = null }) {
            ResultSheetBody(
                content = parsed,
                onClose = { activeResultRaw = null },
            )
        }
    }

    updateBridge.UpdateOfferHost(activity = activity)
}
