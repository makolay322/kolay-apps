package io.github.makolay322.toolbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.toolbox.R

@Composable
internal fun ToolPage(title: Int, back: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(onBack = back)
    val colors = KolayThemeTokens.colors
    Column(
        Modifier.fillMaxSize().background(colors.bg).safeDrawingPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KolayTonalButton(stringResource(R.string.back), back, icon = KolayIcons.Back)
        Text(stringResource(title), color = colors.ink, style = MaterialTheme.typography.headlineSmall)
        content()
    }
}
