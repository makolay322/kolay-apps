package io.github.makolay322.dosyalar

import app.kolay.app.viewer.Viewer
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.widget.FrameLayout
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.graphics.toArgb
import io.github.makolay322.core.ui.settings.AppSettingsActivity
import io.github.makolay322.core.ui.theme.KolayColors
import io.github.makolay322.core.ui.theme.KolayPalettes
import io.github.makolay322.core.ui.theme.ThemePreferences
import io.github.makolay322.core.ui.theme.ThemePreset
import io.github.makolay322.core.ui.theme.isDark
import io.github.makolay322.core.update.SelfUpdateConfig
import io.github.makolay322.core.update.SelfUpdater

class MainActivity : AppCompatActivity() {
    private lateinit var nav: Nav
    private lateinit var context: Ctx
    private val appearance by lazy { ThemePreferences(this).state.value }
    private val updateConfig = SelfUpdateConfig(
        repoOwner = BuildConfig.UPDATE_REPO_OWNER,
        repoName = BuildConfig.UPDATE_REPO_NAME,
        tagPrefix = BuildConfig.UPDATE_TAG_PREFIX,
        publicKeyB64 = BuildConfig.UPDATE_PUBKEY_B64,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = appearance.isDark(
            resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES,
        )
        val bars = if (dark) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        val palette = Palette(ViewColors(KolayPalettes.resolve(appearance.preset, dark)))
        val root = FrameLayout(this).apply { setBackgroundColor(palette.bg) }
        context = Ctx(this, palette)
        nav = Nav(context, root)
        setContentView(root)
        val uri = intent.data
        if (intent.action == Intent.ACTION_VIEW && uri?.scheme == "content" &&
            !uri.authority.isNullOrEmpty() && '@' !in uri.authority.orEmpty() &&
            uri.authority != ShareProvider.AUTHORITY && uri.authority != "$packageName.preview"
        ) {
            nav.push(Viewer.external(uri, intent.type))
        } else nav.push(FilesScreen())
        if (savedInstanceState == null || savedInstanceState.getBoolean("pickingShare")) receive(intent)
        onBackPressedDispatcher.addCallback(this) {
            if (nav.top()?.onBack() != true && !nav.pop()) finish()
        }
        SelfUpdater.checkOnLaunch(this, updateConfig)
    }

    private fun receive(incoming: Intent?) {
        if (incoming?.flags?.and(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) {
            IncomingShare.receive(context, incoming)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receive(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("pickingShare", (nav.top() as? FolderPicker)?.isSharePicker == true)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        if (appearance != ThemePreferences(this).state.value) {
            recreate()
            return
        }
        Jobs.resumed(true)
        nav.top()?.onResume()
        SelfUpdater.onResume(this)
    }

    override fun onPause() {
        Jobs.resumed(false)
        nav.top()?.onPause()
        super.onPause()
    }

    @Deprecated("Forward the file browser's permission result")
    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        nav.top()?.onPermission(code, permissions, results)
    }

    @Deprecated("Forward the file browser's tree selection")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        nav.top()?.onActivityResult(requestCode, resultCode, data)
    }

    override fun onDestroy() {
        nav.destroyAll()
        super.onDestroy()
    }
}

class SettingsActivity : AppSettingsActivity() {
    override val languageTags = setOf("en", "tr", "de")
    override val version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    override val privacy get() = getString(R.string.privacy_summary)
    override val licenses = "GPL-3.0 · Android Toolkit (MIT) · AndroidX, Media3, PDFBox-Android, Apache POI, SMBJ, asn-one (Apache-2.0) · junrar (UnRAR) · Bouncy Castle, MBassador, SLF4J (MIT)"
    override val autoUpdateSupported = true
    override fun isAutoUpdateEnabled() = SelfUpdater.isAutoUpdateEnabled(this)
    override fun setAutoUpdateEnabled(enabled: Boolean) = SelfUpdater.setAutoUpdateEnabled(this, enabled)
}

internal class ViewColors(colors: KolayColors) {
    @JvmField val dark = colors.isDark
    @JvmField val bg = colors.bg.toArgb()
    @JvmField val surface = colors.surface.toArgb()
    @JvmField val surface2 = colors.surface2.toArgb()
    @JvmField val ink = colors.ink.toArgb()
    @JvmField val muted = colors.ink2.toArgb()
    @JvmField val line = colors.line.toArgb()
    @JvmField val primary = colors.primary.toArgb()
    @JvmField val onPrimary = colors.onPrimary.toArgb()
    @JvmField val primarySoft = colors.primarySoft.toArgb()
    @JvmField val onPrimarySoft = colors.onPrimarySoft.toArgb()
    @JvmField val ok = colors.ok.toArgb()
    @JvmField val warn = colors.warn.toArgb()
    @JvmField val danger = colors.danger.toArgb()

    companion object {
        /** Colors over the video page, which is always dark: a fixed light theme falls back to the system dark. */
        @JvmStatic fun dark(context: Context): ViewColors {
            val preset = ThemePreferences(context).state.value.preset
            val usable = if (preset.light == true) ThemePreset.SYSTEM else preset
            return ViewColors(KolayPalettes.resolve(usable, true))
        }
    }
}
