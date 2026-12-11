package io.github.makolay322.core.ui.icons

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.R
import io.github.makolay322.core.ui.theme.KolayThemeTokens

data class KolayIconSpec(
    @DrawableRes val full: Int,
    @DrawableRes val base: Int = full,
    @DrawableRes val accent: Int? = null,
)

object KolayIcons {
    val Camera = KolayIconSpec(R.drawable.ic_kolay_camera, R.drawable.ic_kolay_camera_base, R.drawable.ic_kolay_camera_accent)
    val Add = KolayIconSpec(R.drawable.ic_kolay_add)
    val History = KolayIconSpec(R.drawable.ic_kolay_history)
    val Settings = KolayIconSpec(R.drawable.ic_kolay_settings, R.drawable.ic_kolay_settings_base, R.drawable.ic_kolay_settings_accent)
    val Sun = KolayIconSpec(R.drawable.ic_kolay_sun, R.drawable.ic_kolay_sun_base, R.drawable.ic_kolay_sun_accent)
    val Moon = KolayIconSpec(R.drawable.ic_kolay_moon, R.drawable.ic_kolay_moon_base, R.drawable.ic_kolay_moon_accent)
    val Share = KolayIconSpec(R.drawable.ic_kolay_share, R.drawable.ic_kolay_share_base, R.drawable.ic_kolay_share_accent)
    val Download = KolayIconSpec(R.drawable.ic_kolay_download, R.drawable.ic_kolay_download_base, R.drawable.ic_kolay_download_accent)
    val Delete = KolayIconSpec(R.drawable.ic_kolay_delete, R.drawable.ic_kolay_delete_base, R.drawable.ic_kolay_delete_accent)
    val Close = KolayIconSpec(R.drawable.ic_kolay_close)
    val Back = KolayIconSpec(R.drawable.ic_kolay_back)
    val Forward = KolayIconSpec(R.drawable.ic_kolay_forward)
    val Check = KolayIconSpec(R.drawable.ic_kolay_check)
    val Warning = KolayIconSpec(R.drawable.ic_kolay_warning)
    val Info = KolayIconSpec(R.drawable.ic_kolay_info)
    val Refresh = KolayIconSpec(R.drawable.ic_kolay_refresh, R.drawable.ic_kolay_refresh_base, R.drawable.ic_kolay_refresh_accent)
    val Contact = KolayIconSpec(R.drawable.ic_kolay_contact, R.drawable.ic_kolay_contact_base, R.drawable.ic_kolay_contact_accent)
    val Copy = KolayIconSpec(R.drawable.ic_kolay_copy, R.drawable.ic_kolay_copy_base, R.drawable.ic_kolay_copy_accent)
    val Gallery = KolayIconSpec(R.drawable.ic_kolay_gallery, R.drawable.ic_kolay_gallery_base, R.drawable.ic_kolay_gallery_accent)
    val Lock = KolayIconSpec(R.drawable.ic_kolay_lock, R.drawable.ic_kolay_lock_base, R.drawable.ic_kolay_lock_accent)
    val Qr = KolayIconSpec(R.drawable.ic_kolay_qr, R.drawable.ic_kolay_qr_base, R.drawable.ic_kolay_qr_accent)
    val Flash = KolayIconSpec(R.drawable.ic_kolay_flash)
    val Wifi = KolayIconSpec(R.drawable.ic_kolay_wifi, R.drawable.ic_kolay_wifi_base, R.drawable.ic_kolay_wifi_accent)
    val Link = KolayIconSpec(R.drawable.ic_kolay_link, R.drawable.ic_kolay_link_base, R.drawable.ic_kolay_link_accent)
    val Phone = KolayIconSpec(R.drawable.ic_kolay_phone)
    val Mail = KolayIconSpec(R.drawable.ic_kolay_mail, R.drawable.ic_kolay_mail_base, R.drawable.ic_kolay_mail_accent)
    val Language = KolayIconSpec(R.drawable.ic_kolay_language, R.drawable.ic_kolay_language_base, R.drawable.ic_kolay_language_accent)
    val Palette = KolayIconSpec(R.drawable.ic_kolay_palette, R.drawable.ic_kolay_palette_base, R.drawable.ic_kolay_palette_accent)
    val OpenApp = KolayIconSpec(R.drawable.ic_kolay_open_app, R.drawable.ic_kolay_open_app_base, R.drawable.ic_kolay_open_app_accent)
    val Document = KolayIconSpec(R.drawable.ic_kolay_document, R.drawable.ic_kolay_document_base, R.drawable.ic_kolay_document_accent)
    val Edit = KolayIconSpec(R.drawable.ic_kolay_edit, R.drawable.ic_kolay_edit_base, R.drawable.ic_kolay_edit_accent)
    val Search = KolayIconSpec(R.drawable.ic_kolay_search, R.drawable.ic_kolay_search_base, R.drawable.ic_kolay_search_accent)
    val Folder = KolayIconSpec(R.drawable.ic_kolay_folder, R.drawable.ic_kolay_folder_base, R.drawable.ic_kolay_folder_accent)
    val Export = KolayIconSpec(R.drawable.ic_kolay_export, R.drawable.ic_kolay_export_base, R.drawable.ic_kolay_export_accent)
    val Menu = KolayIconSpec(R.drawable.ic_kolay_menu, R.drawable.ic_kolay_menu_base, R.drawable.ic_kolay_menu_accent)
    val Crop = KolayIconSpec(R.drawable.ic_kolay_crop, R.drawable.ic_kolay_crop_base, R.drawable.ic_kolay_crop_accent)
    val Rotate = KolayIconSpec(R.drawable.ic_kolay_rotate)
    val Filter = KolayIconSpec(R.drawable.ic_kolay_filter, R.drawable.ic_kolay_filter_base, R.drawable.ic_kolay_filter_accent)
    val IdCard = KolayIconSpec(R.drawable.ic_kolay_id_card, R.drawable.ic_kolay_id_card_base, R.drawable.ic_kolay_id_card_accent)
    val Ocr = KolayIconSpec(R.drawable.ic_kolay_ocr, R.drawable.ic_kolay_ocr_base, R.drawable.ic_kolay_ocr_accent)
    val PdfMerge = KolayIconSpec(R.drawable.ic_kolay_pdf_merge, R.drawable.ic_kolay_pdf_merge_base, R.drawable.ic_kolay_pdf_merge_accent)
    val Scanner = KolayIconSpec(R.drawable.ic_kolay_scanner, R.drawable.ic_kolay_scanner_base, R.drawable.ic_kolay_scanner_accent)
    val Clock = KolayIconSpec(R.drawable.ic_kolay_clock)
    val Calendar = KolayIconSpec(R.drawable.ic_kolay_calendar, R.drawable.ic_kolay_calendar_base, R.drawable.ic_kolay_calendar_accent)
    val Bell = KolayIconSpec(R.drawable.ic_kolay_bell, R.drawable.ic_kolay_bell_base, R.drawable.ic_kolay_bell_accent)
    val Compass = KolayIconSpec(R.drawable.ic_kolay_compass, R.drawable.ic_kolay_compass_base, R.drawable.ic_kolay_compass_accent)
    val Book = KolayIconSpec(R.drawable.ic_kolay_book, R.drawable.ic_kolay_book_base, R.drawable.ic_kolay_book_accent)
    val Card = KolayIconSpec(R.drawable.ic_kolay_card, R.drawable.ic_kolay_card_base, R.drawable.ic_kolay_card_accent)
    val Pin = KolayIconSpec(R.drawable.ic_kolay_pin, R.drawable.ic_kolay_pin_base, R.drawable.ic_kolay_pin_accent)
    val Key = KolayIconSpec(R.drawable.ic_kolay_key, R.drawable.ic_kolay_key_base, R.drawable.ic_kolay_key_accent)
    val Barcode = KolayIconSpec(R.drawable.ic_kolay_barcode, R.drawable.ic_kolay_barcode_base, R.drawable.ic_kolay_barcode_accent)
}

@Composable
fun KolayIcon(
    spec: KolayIconSpec,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = KolayThemeTokens.colors.ink,
    accentActive: Boolean = false,
    accentTint: Color = KolayThemeTokens.colors.accent,
) {
    if (accentActive && spec.accent != null) {
        Box(modifier = modifier.size(size)) {
            Icon(
                painter = painterResource(spec.base),
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(size),
            )
            Icon(
                painter = painterResource(spec.accent),
                contentDescription = null,
                tint = accentTint,
                modifier = Modifier.size(size),
            )
        }
    } else {
        Icon(
            painter = painterResource(spec.full),
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier.size(size),
        )
    }
}
