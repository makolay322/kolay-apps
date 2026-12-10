package io.github.makolay322.qr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.KolayBottomSheet
import io.github.makolay322.core.ui.components.KolayEmptyState
import io.github.makolay322.core.ui.components.KolayListRow
import io.github.makolay322.core.ui.components.KolaySheetContent
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.qr.R
import io.github.makolay322.qr.data.HistoryEntry
import io.github.makolay322.qr.domain.QrClassifier
import io.github.makolay322.qr.domain.QrContent
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoryScreen(
    entries: List<HistoryEntry>,
    onSelectEntry: (HistoryEntry) -> Unit,
    onDeleteEntry: (HistoryEntry) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    var confirmClear by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(k.bg)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.history_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = k.ink,
                )
                Text(
                    text = stringResource(R.string.history_local_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = k.ink3,
                )
            }
            if (entries.isNotEmpty()) {
                KolayTonalButton(
                    text = stringResource(R.string.history_clear_all),
                    onClick = { confirmClear = true },
                    destructive = true,
                )
            }
        }

        if (entries.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                KolayEmptyState(
                    icon = KolayIcons.History,
                    title = stringResource(R.string.history_empty_title),
                    message = stringResource(R.string.history_empty_body),
                )
            }
        } else {
            val formatter = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                items(entries, key = { it.id }) { entry ->
                    val parsed = remember(entry.content) { QrClassifier.classify(entry.content) }
                    val icon = when (parsed) {
                        is QrContent.WebLink -> KolayIcons.Link
                        is QrContent.AppLink -> KolayIcons.OpenApp
                        is QrContent.BlockedLink -> KolayIcons.Warning
                        is QrContent.Wifi -> KolayIcons.Wifi
                        is QrContent.Contact -> KolayIcons.Contact
                        is QrContent.Phone -> KolayIcons.Phone
                        is QrContent.Email -> KolayIcons.Mail
                        is QrContent.PlainText -> KolayIcons.Copy
                    }
                    val headline = when (parsed) {
                        is QrContent.WebLink -> parsed.host
                        is QrContent.AppLink -> parsed.displayDestination
                        is QrContent.Wifi -> parsed.ssid
                        is QrContent.Contact -> parsed.name.ifBlank { parsed.phone.ifBlank { entry.content } }
                        is QrContent.Phone -> parsed.number
                        is QrContent.Email -> parsed.address
                        is QrContent.BlockedLink -> entry.content
                        is QrContent.PlainText -> entry.content
                    }
                    val ts = remember(entry.timestampMs) { formatter.format(Date(entry.timestampMs)) }

                    KolayListRow(
                        title = headline,
                        subtitle = ts,
                        leadingIcon = icon,
                        leadingAccent = parsed !is QrContent.BlockedLink,
                        onClick = { onSelectEntry(entry) },
                        trailing = {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) { onDeleteEntry(entry) },
                                contentAlignment = Alignment.Center,
                            ) {
                                KolayIcon(
                                    spec = KolayIcons.Delete,
                                    contentDescription = stringResource(R.string.history_delete_one),
                                    size = 20.dp,
                                    tint = k.ink3,
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    if (confirmClear) {
        KolayBottomSheet(onDismiss = { confirmClear = false }) {
            KolaySheetContent(
                title = stringResource(R.string.history_clear_confirm_title),
                body = stringResource(R.string.history_clear_confirm_body),
                confirmLabel = stringResource(R.string.history_clear_all),
                dismissLabel = stringResource(R.string.action_cancel),
                destructive = true,
                icon = KolayIcons.Delete,
                onConfirm = {
                    confirmClear = false
                    onClearAll()
                },
                onDismiss = { confirmClear = false },
            )
        }
    }
}
