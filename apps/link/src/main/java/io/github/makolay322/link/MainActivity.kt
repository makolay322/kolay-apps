package io.github.makolay322.link

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.appcompat.app.AppCompatActivity
import io.github.makolay322.core.ui.R as UiR
import io.github.makolay322.core.ui.i18n.AppLanguageManager
import io.github.makolay322.core.ui.settings.SettingsScaffold
import io.github.makolay322.core.ui.theme.ThemePreferences
import io.github.makolay322.core.ui.theme.isDark
import io.github.makolay322.core.update.SelfUpdateConfig
import io.github.makolay322.core.update.SelfUpdater
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.makolay322.core.ui.components.KolayBottomSheet
import io.github.makolay322.core.ui.components.KolayCard
import io.github.makolay322.core.ui.components.KolayListRow
import io.github.makolay322.core.ui.components.KolayPrimaryButton
import io.github.makolay322.core.ui.components.KolaySectionTitle
import io.github.makolay322.core.ui.components.KolaySheetContent
import io.github.makolay322.core.ui.components.KolayTextField
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.theme.KolayTheme
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import java.text.DateFormat
import java.util.Date

class MainActivity : AppCompatActivity() {
    private val storage = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { if (it) Transfers.receiveFile(this) }
    private var peer by mutableStateOf<Peer?>(null)
    private var log by mutableStateOf("")
    private var access by mutableStateOf(false)
    private var overlay by mutableStateOf(false)
    private var pairing: Pairing? = null
    private var connecting by mutableStateOf(false)
    private var code by mutableStateOf<String?>(null)
    private var confirmed by mutableStateOf(false)
    private var status by mutableStateOf<Int?>(null)
    private var discovery: Discovery? = null
    private val found = mutableStateListOf<Pair<String, Address>>()
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refresh() }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        SelfUpdater.checkOnLaunch(this, SelfUpdateConfig(
            repoOwner = BuildConfig.UPDATE_REPO_OWNER, repoName = BuildConfig.UPDATE_REPO_NAME,
            tagPrefix = BuildConfig.UPDATE_TAG_PREFIX, publicKeyB64 = BuildConfig.UPDATE_PUBKEY_B64,
        ))
        val preferences = ThemePreferences(this)
        setContent {
            val appearance by preferences.state.collectAsState()
            var settings by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
            val isDark = appearance.isDark(isSystemInDarkTheme())
            LaunchedEffect(isDark) {
                val style = if (isDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            KolayTheme(appearance.preset, appearance.darkMode) {
                if (settings) {
                    BackHandler { settings = false }
                    var update by remember { mutableStateOf(SelfUpdater.isAutoUpdateEnabled(this)) }
                    Column(Modifier.fillMaxSize().background(KolayThemeTokens.colors.bg).safeDrawingPadding()) {
                        KolayTonalButton(
                            stringResource(R.string.app_name), { settings = false }, Modifier.padding(start = 16.dp, top = 8.dp),
                        )
                        SettingsScaffold(
                            appearance = appearance,
                            onSelectPreset = preferences::setPreset,
                            onSelectDarkMode = preferences::setDarkMode,
                            currentLanguageTag = AppLanguageManager.currentTag(),
                            onSelectLanguage = AppLanguageManager::setLanguage,
                            showResolvedLanguage = true,
                            versionLabel = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            privacySummary = stringResource(R.string.privacy),
                            licensesText = "GPL-3.0 · AndroidX (Apache-2.0)",
                            autoUpdateEnabled = update,
                            onToggleAutoUpdate = {
                                update = it
                                SelfUpdater.setAutoUpdateEnabled(this@MainActivity, it)
                            },
                            extraAppSection = {
                                if (peer != null) NotificationSettings(this@MainActivity, access)
                            },
                        )
                    }
                } else Screen { settings = true }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        history(this).registerOnSharedPreferenceChangeListener(listener)
        refresh()
        if (peer == null) startDiscovery()
    }

    override fun onStop() {
        history(this).unregisterOnSharedPreferenceChangeListener(listener)
        cancelPairing()
        stopDiscovery()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        SelfUpdater.onResume(this)
        refresh()
    }

    private fun refresh() {
        peer = Peer.load(this)
        log = history(this).getString("log", "")!!
        access = packageName in androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(this)
        overlay = Settings.canDrawOverlays(this)
    }

    private fun startDiscovery() {
        stopDiscovery()
        found.clear()
        discovery = Discovery(this) { name, address ->
            runOnUiThread { if (found.none { it.second == address }) found.add(name to address) }
        }
    }

    private fun stopDiscovery() {
        discovery?.close()
        discovery = null
    }

    private fun pair(address: Address) {
        cancelPairing()
        status = null
        connecting = true
        pairing = Pairing(this, address, onCode = { code = it }) { error ->
            resetPairing()
            status = error?.let(Transfers::message)
            refresh()
            if (error == null) {
                record(this, getString(R.string.paired_log))
                stopDiscovery()
            }
        }
    }

    private fun cancelPairing() {
        pairing?.cancel()
        resetPairing()
    }

    private fun resetPairing() {
        pairing = null
        connecting = false
        code = null
        confirmed = false
    }

    @androidx.compose.runtime.Composable
    private fun Screen(settings: () -> Unit) {
        val colors = KolayThemeTokens.colors
        Column(
            Modifier.fillMaxSize().background(colors.bg).safeDrawingPadding()
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, color = colors.ink)
            if (!connecting) KolayTonalButton(stringResource(UiR.string.core_settings_title), settings)
            val current = peer
            if (current == null) Unpaired() else Paired(current)
            status?.let { Text(stringResource(it), color = colors.danger) }
            if (log.isNotEmpty()) {
                KolaySectionTitle(stringResource(R.string.history))
                Text(log, style = MaterialTheme.typography.bodySmall, color = colors.ink2)
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Unpaired() {
        val colors = KolayThemeTokens.colors
        var manual by remember { mutableStateOf("") }
        val shown = code
        if (shown != null) {
            KolayCard {
                Text(stringResource(R.string.compare_code), color = colors.ink)
                Text(shown.chunked(3).joinToString(" "), fontSize = 40.sp, color = colors.ink)
                if (confirmed) Text(stringResource(R.string.waiting_computer), color = colors.ink2)
            }
            KolayPrimaryButton(
                stringResource(R.string.codes_match),
                onClick = { confirmed = true; pairing?.confirm() },
                modifier = Modifier.fillMaxWidth(), enabled = !confirmed,
            )
            KolayTonalButton(stringResource(R.string.cancel), ::cancelPairing, Modifier.fillMaxWidth())
            return
        }
        Text(stringResource(R.string.pair_hint), color = colors.ink2)
        if (connecting) {
            Text(stringResource(R.string.connecting), color = colors.ink)
            KolayTonalButton(stringResource(R.string.cancel), ::cancelPairing, Modifier.fillMaxWidth())
            return
        }
        found.forEach { (name, address) ->
            KolayListRow(title = name, subtitle = address.host, onClick = { pair(address) })
        }
        KolayTextField(manual, { manual = it.take(255) }, stringResource(R.string.address))
        KolayPrimaryButton(
            stringResource(R.string.connect),
            onClick = { Address.parse(manual)?.let(::pair) ?: run { status = R.string.bad_address } },
            modifier = Modifier.fillMaxWidth(), enabled = manual.isNotBlank(),
        )
    }

    @androidx.compose.runtime.Composable
    private fun Paired(current: Peer) {
        val colors = KolayThemeTokens.colors
        KolayCard {
            Text(stringResource(R.string.paired_with, current.name), color = colors.ink)
        }
        KolayPrimaryButton(
            stringResource(R.string.send_clipboard),
            onClick = { Transfers.send(this, Transfers.clipboardText(this)) {} },
            modifier = Modifier.fillMaxWidth(),
        )
        KolayTonalButton(
            stringResource(R.string.pull_clipboard),
            onClick = { Transfers.pull(this) {} }, modifier = Modifier.fillMaxWidth(),
        )
        KolayTonalButton(stringResource(R.string.pull_file), {
            if (android.os.Build.VERSION.SDK_INT < 29) storage.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
            else Transfers.receiveFile(this)
        }, Modifier.fillMaxWidth())
        if (!overlay) {
            Text(stringResource(R.string.overlay_hint), color = colors.ink2)
            KolayTonalButton(
                stringResource(R.string.overlay_grant),
                onClick = {
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        var asking by remember { mutableStateOf(false) }
        KolayTonalButton(
            stringResource(R.string.unpair), { asking = true }, Modifier.fillMaxWidth(), destructive = true,
        )
        if (asking) {
            KolayBottomSheet(onDismiss = { asking = false }) {
                KolaySheetContent(
                    title = stringResource(R.string.unpair),
                    body = stringResource(R.string.unpair_body),
                    confirmLabel = stringResource(R.string.unpair),
                    dismissLabel = stringResource(R.string.cancel),
                    destructive = true,
                    onDismiss = { asking = false },
                    onConfirm = {
                        asking = false
                        Transfers.unpair(this@MainActivity) {
                            refresh()
                            startDiscovery()
                        }
                    },
                )
            }
        }
    }

    companion object {
        private fun history(context: Context) = context.getSharedPreferences("results", MODE_PRIVATE)

        /** Status lines only: never clipboard content, keys or addresses. */
        @JvmStatic
        fun record(context: Context, result: String) {
            Log.i("Link", result)
            val prefs = history(context)
            val time = DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date())
            val previous = prefs.getString("log", "")!!
            prefs.edit().putString("log", "$time  $result\n${previous.take(1500)}").apply()
        }
    }
}
