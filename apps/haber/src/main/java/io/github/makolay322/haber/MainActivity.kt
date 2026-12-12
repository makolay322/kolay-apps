package io.github.makolay322.haber

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.KolayPrimaryButton
import io.github.makolay322.core.ui.settings.AppSettingsActivity
import io.github.makolay322.core.ui.theme.KolayTheme
import io.github.makolay322.core.ui.theme.ThemePreferences
import io.github.makolay322.core.ui.R as CoreR

class MainActivity : AppCompatActivity() {
    private val appearance by lazy { ThemePreferences(this).state.value }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KolayTheme(appearance.preset, appearance.darkMode) {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.safeDrawingPadding(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
                    ) {
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
                        KolayPrimaryButton(stringResource(CoreR.string.core_settings_title), {
                            startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
                        })
                    }
                }
            }
        }
    }

    override fun onRestart() {
        super.onRestart()
        if (appearance != ThemePreferences(this).state.value) recreate()
    }
}

class SettingsActivity : AppSettingsActivity() {
    override val version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    override val privacy get() = getString(R.string.privacy_summary)
    override val licenses = "GPL-3.0 · AndroidX, Compose (Apache-2.0)"
}
