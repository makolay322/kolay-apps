package io.github.makolay322.scan.ui

import android.app.Activity
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.KolayBottomSheet
import io.github.makolay322.core.ui.components.KolayEmptyState
import io.github.makolay322.core.ui.components.KolayPrimaryButton
import io.github.makolay322.core.ui.components.KolaySheetContent
import io.github.makolay322.core.ui.components.KolayStatusTag
import io.github.makolay322.core.ui.components.KolayTextField
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIconSpec
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.scan.R
import io.github.makolay322.scan.data.SavedDocument
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
fun DocumentsScreen(
    documents: List<SavedDocument>,
    thumbProvider: (SavedDocument) -> File?,
    onStartScan: (idCardMode: Boolean) -> Unit,
    onImportGallery: () -> Unit,
    onOpenWifiScanner: () -> Unit,
    onOpenDocument: (SavedDocument) -> Unit,
    onRenameDocument: (SavedDocument, String) -> Unit,
    onDeleteDocument: (SavedDocument) -> Unit,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    var query by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<SavedDocument?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<SavedDocument?>(null) }

    val filtered = remember(documents, query) {
        if (query.isBlank()) documents else documents.filter { it.matchesQuery(query) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(k.bg),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.docs_title),
                style = MaterialTheme.typography.headlineSmall,
                color = k.ink,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                placeholder = {
                    Text(
                        text = stringResource(R.string.docs_search_hint),
                        style = MaterialTheme.typography.bodyLarge,
                        color = k.ink3,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    KolayIcon(spec = KolayIcons.Search, contentDescription = null, size = 18.dp, tint = k.ink3)
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable { query = "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            KolayIcon(spec = KolayIcons.Close, contentDescription = stringResource(R.string.action_clear), size = 16.dp, tint = k.ink2)
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = k.ink),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = k.surface,
                    unfocusedContainerColor = k.surface,
                    focusedBorderColor = k.primary,
                    unfocusedBorderColor = k.line,
                    cursorColor = k.primary,
                ),
            )

            Spacer(Modifier.height(12.dp))

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                item {
                    QuickActionPill(
                        label = stringResource(R.string.action_id_card),
                        icon = KolayIcons.IdCard,
                        onClick = { onStartScan(true) },
                    )
                }
                item {
                    QuickActionPill(
                        label = stringResource(R.string.action_import_gallery),
                        icon = KolayIcons.Gallery,
                        onClick = onImportGallery,
                    )
                }
                item {
                    QuickActionPill(
                        label = stringResource(R.string.action_wifi_scanner),
                        icon = KolayIcons.Scanner,
                        onClick = onOpenWifiScanner,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (documents.isEmpty()) {
                        KolayEmptyState(
                            icon = KolayIcons.Document,
                            title = stringResource(R.string.docs_empty_title),
                            message = stringResource(R.string.docs_empty_body),
                            actionLabel = stringResource(R.string.action_scan),
                            onAction = { onStartScan(false) },
                        )
                    } else {
                        KolayEmptyState(
                            icon = KolayIcons.Search,
                            title = stringResource(R.string.docs_no_matches_title),
                            message = stringResource(R.string.docs_no_matches_body),
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                ) {
                    items(filtered, key = { it.id }) { doc ->
                        DocumentListCard(
                            doc = doc,
                            thumbFile = thumbProvider(doc),
                            onOpen = { onOpenDocument(doc) },
                            onRename = {
                                renameTarget = doc
                                renameText = doc.title
                            },
                            onDelete = { deleteTarget = doc },
                        )
                    }
                }
            }
        }

        // Camera-first single primary action button (bottom end)
        KolayPrimaryButton(
            text = stringResource(R.string.action_scan),
            icon = KolayIcons.Camera,
            onClick = { onStartScan(false) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 16.dp),
        )
    }

    val renaming = renameTarget
    if (renaming != null) {
        KolayBottomSheet(onDismiss = { renameTarget = null }) {
            Text(
                text = stringResource(R.string.doc_rename_title),
                style = MaterialTheme.typography.titleLarge,
                color = k.ink,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            KolayTextField(
                value = renameText,
                onValueChange = { renameText = it },
                label = stringResource(R.string.doc_name_label),
                placeholder = renaming.title,
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                KolayTonalButton(
                    text = stringResource(R.string.action_cancel),
                    onClick = { renameTarget = null },
                    modifier = Modifier.weight(1f),
                )
                KolayPrimaryButton(
                    text = stringResource(R.string.action_save),
                    onClick = {
                        onRenameDocument(renaming, renameText)
                        renameTarget = null
                    },
                    enabled = renameText.isNotBlank(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    val deleting = deleteTarget
    if (deleting != null) {
        KolayBottomSheet(onDismiss = { deleteTarget = null }) {
            KolaySheetContent(
                title = stringResource(R.string.doc_delete_title),
                body = stringResource(R.string.doc_delete_body, deleting.title),
                confirmLabel = stringResource(R.string.action_delete),
                dismissLabel = stringResource(R.string.action_cancel),
                destructive = true,
                icon = KolayIcons.Delete,
                onConfirm = {
                    onDeleteDocument(deleting)
                    deleteTarget = null
                },
                onDismiss = { deleteTarget = null },
            )
        }
    }
}

@Composable
private fun QuickActionPill(
    label: String,
    icon: KolayIconSpec,
    onClick: () -> Unit,
) {
    val k = KolayThemeTokens.colors
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 42.dp)
            .clip(CircleShape)
            .background(k.surface)
            .border(1.dp, k.line, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        KolayIcon(spec = icon, contentDescription = null, size = 18.dp, tint = k.primary, accentActive = true)
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = k.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DocumentListCard(
    doc: SavedDocument,
    thumbFile: File?,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val k = KolayThemeTokens.colors
    val thumbBitmap = remember(thumbFile?.absolutePath, doc.updatedAtMs) {
        thumbFile?.takeIf { it.isFile }?.let { runCatching { BitmapFactory.decodeFile(it.path) }.getOrNull() }
    }
    val dateLabel = remember(doc.updatedAtMs) {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(doc.updatedAtMs))
    }
    val hasOcr = doc.combinedOcrText.isNotBlank()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(k.surface)
            .border(1.dp, k.line, RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = 52.dp, height = 68.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(k.surface2)
                .border(1.dp, k.line, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (thumbBitmap != null) {
                Image(
                    bitmap = thumbBitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                KolayIcon(spec = KolayIcons.Document, contentDescription = null, size = 24.dp, tint = k.primary, accentActive = true)
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = doc.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = k.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${pluralStringResource(R.plurals.page_count, doc.pages.size, doc.pages.size)} · $dateLabel",
                style = MaterialTheme.typography.bodyMedium,
                color = k.ink3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (hasOcr) {
                KolayStatusTag(
                    icon = KolayIcons.Ocr,
                    text = stringResource(R.string.ocr_badge),
                    color = k.ok,
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRename),
                contentAlignment = Alignment.Center,
            ) {
                KolayIcon(spec = KolayIcons.Edit, contentDescription = stringResource(R.string.action_rename), size = 18.dp, tint = k.ink2)
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                KolayIcon(spec = KolayIcons.Delete, contentDescription = stringResource(R.string.action_delete), size = 18.dp, tint = k.danger)
            }
        }
    }
}
