package io.github.makolay322.scan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.KolayBottomSheet
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.scan.R
import io.github.makolay322.scan.ocr.OcrLanguage
import io.github.makolay322.scan.ocr.TessDataManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun OcrLanguagesSheet(
    tessManager: TessDataManager,
    onDismiss: () -> Unit,
) {
    val k = KolayThemeTokens.colors
    val scope = rememberCoroutineScope()
    var installed by remember { mutableStateOf(tessManager.installedCodes().toSet()) }
    val progressByCode = remember { mutableStateMapOf<String, Float>() }
    val errorByCode = remember { mutableStateMapOf<String, String>() }

    KolayBottomSheet(onDismiss = onDismiss) {
        Text(
            text = stringResource(R.string.ocr_langs_title),
            style = MaterialTheme.typography.titleLarge,
            color = k.ink,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.ocr_langs_sub),
            style = MaterialTheme.typography.bodyMedium,
            color = k.ink2,
        )
        Spacer(Modifier.height(12.dp))
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(OcrLanguage.catalog, key = { it.code }) { lang ->
                val isInstalled = lang.code in installed
                val progress = progressByCode[lang.code]
                val error = errorByCode[lang.code]
                val sizeMb = String.format(Locale.ROOT, "%.1f MB", lang.sizeBytes / (1024f * 1024f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(k.surface2)
                        .border(1.dp, if (isInstalled) k.primary else k.line, RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = lang.nativeName,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = k.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (isInstalled) {
                                    "${lang.code} · $sizeMb · ${stringResource(R.string.ocr_lang_installed)}"
                                } else {
                                    "${lang.code} · $sizeMb"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isInstalled) k.ok else k.ink3,
                            )
                        }
                        if (progress != null) {
                            Text(
                                text = "${(progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = k.primary,
                            )
                        } else if (isInstalled) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(k.danger.copy(alpha = 0.14f))
                                    .clickable {
                                        tessManager.delete(lang.code)
                                        installed = tessManager.installedCodes().toSet()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                KolayIcon(
                                    spec = KolayIcons.Delete,
                                    contentDescription = stringResource(R.string.action_delete),
                                    size = 18.dp,
                                    tint = k.danger,
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
                                    .clip(CircleShape)
                                    .background(k.primarySoft)
                                    .clickable {
                                        errorByCode.remove(lang.code)
                                        progressByCode[lang.code] = 0.02f
                                        scope.launch {
                                            val res = tessManager.download(lang) { p ->
                                                scope.launch(Dispatchers.Main.immediate) {
                                                    progressByCode[lang.code] = p
                                                }
                                            }
                                            progressByCode.remove(lang.code)
                                            if (res.isSuccess) {
                                                installed = tessManager.installedCodes().toSet()
                                            } else {
                                                errorByCode[lang.code] = res.exceptionOrNull()?.message ?: "Error"
                                            }
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                KolayIcon(
                                    spec = KolayIcons.Download,
                                    contentDescription = stringResource(R.string.action_download),
                                    size = 18.dp,
                                    tint = k.onPrimarySoft,
                                )
                            }
                        }
                    }
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = k.primary,
                            trackColor = k.surface,
                        )
                    }
                    if (error != null) {
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = k.danger,
                        )
                    }
                }
            }
        }
    }
}
