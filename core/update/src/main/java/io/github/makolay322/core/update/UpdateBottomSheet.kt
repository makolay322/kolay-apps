package io.github.makolay322.core.update

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.makolay322.core.ui.components.KolayBottomSheet
import io.github.makolay322.core.ui.components.KolaySheetContent
import io.github.makolay322.core.ui.icons.KolayIcons

/**
 * Themed bottom-sheet update confirmation matching the active Kolay UI theme.
 * Never uses stock Android AlertDialog.
 */
@Composable
fun UpdateConfirmationSheet(
    offer: PendingUpdateOffer,
    onInstall: () -> Unit,
    onLater: () -> Unit,
) {
    KolayBottomSheet(onDismiss = onLater) {
        KolaySheetContent(
            title = stringResource(R.string.upd_sheet_title, offer.versionName),
            body = stringResource(R.string.upd_sheet_body),
            confirmLabel = stringResource(R.string.upd_sheet_install),
            dismissLabel = stringResource(R.string.upd_sheet_later),
            onConfirm = onInstall,
            onDismiss = onLater,
            icon = KolayIcons.Download,
        )
    }
}
