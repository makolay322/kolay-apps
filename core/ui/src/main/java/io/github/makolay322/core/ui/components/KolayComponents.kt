package io.github.makolay322.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIconSpec
import io.github.makolay322.core.ui.theme.KolayThemeTokens

/** Avoid empty columns when only a few cards match the current filter. */
data class KolayGridCells(val minSize: Dp, val itemCount: Int) : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        val widths = with(GridCells.Adaptive(minSize)) {
            calculateCrossAxisCellSizes(availableSize, spacing)
        }
        if (widths.size <= itemCount || itemCount <= 0) return widths
        return with(GridCells.Fixed(itemCount)) {
            calculateCrossAxisCellSizes(availableSize, spacing)
        }
    }
}

@Composable
fun KolayCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val k = KolayThemeTokens.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = k.surface,
        border = BorderStroke(1.dp, k.line),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(padding), content = content)
    }
}

@Composable
fun KolayPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: KolayIconSpec? = null,
    enabled: Boolean = true,
) {
    val k = KolayThemeTokens.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.defaultMinSize(minHeight = 48.dp),
        shape = CircleShape,
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = k.primary,
            contentColor = k.onPrimary,
            disabledContainerColor = k.surface2,
            disabledContentColor = k.ink3,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        if (icon != null) {
            KolayIcon(
                spec = icon,
                contentDescription = null,
                size = 22.dp,
                tint = if (enabled) k.onPrimary else k.ink3,
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun KolayTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: KolayIconSpec? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val k = KolayThemeTokens.colors
    val container = if (destructive) k.danger.copy(alpha = 0.14f) else k.primarySoft
    val content = if (destructive) k.danger else k.onPrimarySoft
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.defaultMinSize(minHeight = 48.dp),
        shape = CircleShape,
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = k.surface2,
            disabledContentColor = k.ink3,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        if (icon != null) {
            KolayIcon(
                spec = icon,
                contentDescription = null,
                size = 22.dp,
                tint = if (enabled) content else k.ink3,
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun KolaySegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(k.surface2)
            .border(1.dp, k.line, CircleShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(CircleShape)
                    .background(if (selected) k.primary else Color.Transparent)
                    .selectable(selected, role = Role.Tab) { onSelect(idx) }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (selected) k.onPrimary else k.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun KolayListRow(
    title: String,
    subtitle: String? = null,
    leadingIcon: KolayIconSpec? = null,
    leadingAccent: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    val rowModifier = modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = 56.dp)
        .clip(RoundedCornerShape(16.dp))
        .background(k.surface)
        .border(1.dp, k.line, RoundedCornerShape(16.dp))
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = 12.dp, vertical = 8.dp)

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (leadingIcon != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (leadingAccent) k.primarySoft else k.surface2),
                contentAlignment = Alignment.Center,
            ) {
                KolayIcon(
                    spec = leadingIcon,
                    contentDescription = null,
                    size = 24.dp,
                    tint = if (leadingAccent) k.onPrimarySoft else k.ink2,
                    accentActive = leadingAccent,
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = k.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = k.ink3,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun KolaySwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    leadingIcon: KolayIconSpec? = null,
    leadingAccent: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    KolayListRow(
        title = title,
        subtitle = subtitle,
        leadingIcon = leadingIcon,
        leadingAccent = leadingAccent,
        onClick = { onCheckedChange(!checked) },
        modifier = modifier,
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = k.onPrimary,
                    checkedTrackColor = k.primary,
                    checkedBorderColor = k.primary,
                    uncheckedThumbColor = k.ink3,
                    uncheckedTrackColor = k.surface2,
                    uncheckedBorderColor = k.line,
                ),
            )
        },
    )
}

@Composable
fun KolayTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 5,
) {
    val k = KolayThemeTokens.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = k.ink2,
            modifier = Modifier.padding(start = 2.dp, bottom = 6.dp),
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = if (placeholder.isNotEmpty()) {
                { Text(placeholder, color = k.ink3, style = MaterialTheme.typography.bodyLarge) }
            } else null,
            singleLine = singleLine,
            maxLines = maxLines,
            shape = RoundedCornerShape(16.dp),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = k.ink),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = k.surface2,
                unfocusedContainerColor = k.surface2,
                focusedBorderColor = k.primary,
                unfocusedBorderColor = k.line,
                cursorColor = k.primary,
            ),
        )
    }
}

@Composable
fun KolayEmptyState(
    icon: KolayIconSpec,
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(k.primarySoft),
            contentAlignment = Alignment.Center,
        ) {
            KolayIcon(
                spec = icon,
                contentDescription = null,
                size = 40.dp,
                tint = k.onPrimarySoft,
                accentActive = true,
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = k.ink,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = k.ink2,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            KolayPrimaryButton(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
fun KolayStatusTag(
    icon: KolayIconSpec,
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        KolayIcon(spec = icon, contentDescription = null, size = 14.dp, tint = color)
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun KolaySectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = k.ink2,
        modifier = modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp),
    )
}

data class KolayNavItem(
    val id: String,
    val label: String,
    val icon: KolayIconSpec,
)

@Composable
fun KolayBottomBar(
    items: List<KolayNavItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(k.surface),
    ) {
        HorizontalDivider(thickness = 1.dp, color = k.line)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
            items.forEach { item ->
                val active = item.id == selectedId
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .selectable(active, role = Role.Tab) { onSelect(item.id) }
                        .padding(vertical = 6.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    KolayIcon(
                        spec = item.icon,
                        contentDescription = null,
                        size = 26.dp,
                        tint = if (active) k.primary else k.ink3,
                        accentActive = active,
                    )
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (active) k.primary else k.ink3,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KolayBottomSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val k = KolayThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = k.surface,
        contentColor = k.ink,
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(k.line),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            content = content,
        )
    }
}

@Composable
fun KolaySheetContent(
    title: String,
    body: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    icon: KolayIconSpec? = null,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (destructive) k.danger.copy(alpha = 0.14f) else k.primarySoft),
                    contentAlignment = Alignment.Center,
                ) {
                    KolayIcon(
                        spec = icon,
                        contentDescription = null,
                        size = 24.dp,
                        tint = if (destructive) k.danger else k.onPrimarySoft,
                        accentActive = !destructive,
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = k.ink,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = k.ink2,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KolayTonalButton(
                text = dismissLabel,
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            if (destructive) {
                KolayTonalButton(
                    text = confirmLabel,
                    onClick = onConfirm,
                    destructive = true,
                    modifier = Modifier.weight(1f),
                )
            } else {
                KolayPrimaryButton(
                    text = confirmLabel,
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
