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
