package io.github.makolay322.qr.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.os.PersistableBundle
import android.provider.ContactsContract
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.makolay322.core.ui.components.KolayPrimaryButton
import io.github.makolay322.core.ui.components.KolayStatusTag
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIconSpec
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.qr.R
import io.github.makolay322.qr.domain.AppLinkResolver
import io.github.makolay322.qr.domain.QrContent
import io.github.makolay322.qr.domain.QrPayload
import io.github.makolay322.qr.domain.ResolvedAppTarget

@Composable
fun ResultSheetBody(
    content: QrContent,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    resolvedTargetOverride: ResolvedAppTarget? = null,
) {
    val context = LocalContext.current
    val k = KolayThemeTokens.colors

    val resolvedTarget = remember(content, resolvedTargetOverride) {
        resolvedTargetOverride ?: when (content) {
            is QrContent.WebLink -> AppLinkResolver.resolveWebLinkApp(context, content.url)
            is QrContent.AppLink -> AppLinkResolver.resolveAppLink(context, content)
            else -> null
        }
    }

    val (typeIcon, typeLabel) = typeMeta(content)
    val copiedToast = stringResource(R.string.result_copied)
    val openFailedToast = stringResource(R.string.result_open_failed)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (content is QrContent.BlockedLink) k.danger.copy(alpha = 0.14f) else k.primarySoft),
                contentAlignment = Alignment.Center,
            ) {
                KolayIcon(
                    spec = typeIcon,
                    contentDescription = null,
                    size = 22.dp,
                    tint = if (content is QrContent.BlockedLink) k.danger else k.onPrimarySoft,
                    accentActive = content !is QrContent.BlockedLink,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = typeLabel,
                    style = MaterialTheme.typography.titleLarge,
                    color = k.ink,
                )
                if (content is QrContent.WebLink) {
                    Text(
                        text = content.host,
                        style = MaterialTheme.typography.bodyMedium,
                        color = k.ink3,
                    )
                } else if (content is QrContent.AppLink) {
                    Text(
                        text = content.displayDestination,
                        style = MaterialTheme.typography.bodyMedium,
                        color = k.ink3,
                    )
                }
            }
        }

        if (content is QrContent.BlockedLink) {
            KolayStatusTag(
                icon = KolayIcons.Warning,
                text = stringResource(R.string.result_blocked_warning, content.scheme),
                color = k.danger,
            )
        }

        // Structured details for Wi-Fi / Contact / AppLink destination
        when (content) {
            is QrContent.Wifi -> {
                DetailCard {
                    DetailLine(stringResource(R.string.create_wifi_ssid), content.ssid)
                    DetailLine(stringResource(R.string.create_wifi_security), content.security.name)
                    if (content.password.isNotEmpty()) {
                        DetailLine(stringResource(R.string.create_wifi_password), content.password)
                    }
                }
            }
            is QrContent.Contact -> {
                DetailCard {
                    if (content.name.isNotEmpty()) DetailLine(stringResource(R.string.create_contact_name), content.name)
                    if (content.phone.isNotEmpty()) DetailLine(stringResource(R.string.create_contact_phone), content.phone)
                    if (content.email.isNotEmpty()) DetailLine(stringResource(R.string.create_contact_email), content.email)
                    if (content.org.isNotEmpty()) DetailLine(stringResource(R.string.create_contact_org), content.org)
                }
            }
            is QrContent.AppLink -> {
                DetailCard {
                    DetailLine(stringResource(R.string.result_destination), content.destinationUri)
                    if (content.packageName != null) {
                        DetailLine(stringResource(R.string.result_app_package), content.packageName)
                    }
                }
            }
            else -> Unit
        }

        // Full raw content card (always visible so nothing is hidden)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 180.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(k.surface2)
                .border(1.dp, k.line, RoundedCornerShape(16.dp))
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
        ) {
            Text(
                text = content.raw,
                style = MaterialTheme.typography.bodyLarge,
                color = k.ink,
            )
        }

        // Type-aware primary action (never auto-triggered!)
        when (content) {
            is QrContent.WebLink -> {
                if (resolvedTarget?.canOpenInApp == true) {
                    val label = if (!resolvedTarget.appLabel.isNullOrBlank()) {
                        stringResource(R.string.result_open_in_named_app, resolvedTarget.appLabel)
                    } else {
                        stringResource(R.string.result_open_in_app)
                    }
                    KolayPrimaryButton(
                        text = label,
                        icon = KolayIcons.OpenApp,
                        onClick = {
                            if (!AppLinkResolver.openInApp(context, content.url, resolvedTarget.packageName)) {
                                Toast.makeText(context, openFailedToast, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    KolayTonalButton(
                        text = stringResource(R.string.result_open_in_browser),
                        icon = KolayIcons.Link,
                        onClick = {
                            if (!AppLinkResolver.openInBrowser(context, content.url)) {
                                Toast.makeText(context, openFailedToast, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    KolayPrimaryButton(
                        text = stringResource(R.string.result_open_link),
                        icon = KolayIcons.Link,
                        onClick = {
                            if (!AppLinkResolver.openInBrowser(context, content.url)) {
                                Toast.makeText(context, openFailedToast, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            is QrContent.AppLink -> {
                if (resolvedTarget?.canOpenInApp == true) {
                    val label = if (!resolvedTarget.appLabel.isNullOrBlank()) {
                        stringResource(R.string.result_open_in_named_app, resolvedTarget.appLabel)
                    } else {
                        stringResource(R.string.result_open_in_app)
                    }
                    KolayPrimaryButton(
                        text = label,
                        icon = KolayIcons.OpenApp,
                        onClick = {
                            if (!AppLinkResolver.openInApp(context, content.destinationUri, resolvedTarget.packageName)) {
                                Toast.makeText(context, openFailedToast, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (resolvedTarget?.playStorePackage != null) {
                    KolayPrimaryButton(
                        text = stringResource(R.string.result_open_play_store),
                        icon = KolayIcons.OpenApp,
                        onClick = {
                            if (!AppLinkResolver.openPlayStore(context, resolvedTarget.playStorePackage)) {
                                Toast.makeText(context, openFailedToast, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    KolayPrimaryButton(
                        text = stringResource(R.string.result_open_in_app),
                        icon = KolayIcons.OpenApp,
                        onClick = {
                            if (!AppLinkResolver.openInApp(context, content.destinationUri, content.packageName)) {
                                Toast.makeText(context, openFailedToast, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (content.browserFallbackUrl != null && !content.isPlayStoreLink) {
                    KolayTonalButton(
                        text = stringResource(R.string.result_open_in_browser),
                        icon = KolayIcons.Link,
                        onClick = {
                            if (!AppLinkResolver.openInBrowser(context, content.browserFallbackUrl)) {
                                Toast.makeText(context, openFailedToast, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            is QrContent.Wifi -> {
                KolayPrimaryButton(
                    text = stringResource(R.string.result_wifi_connect),
                    icon = KolayIcons.Wifi,
                    onClick = { connectWifi(context, content, copiedToast) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (content.password.isNotEmpty()) {
                    KolayTonalButton(
                        text = stringResource(R.string.result_copy_password),
                        icon = KolayIcons.Copy,
                        onClick = {
                            copySensitive(context, content.password)
                            Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            is QrContent.Contact -> {
                KolayPrimaryButton(
                    text = stringResource(R.string.result_add_contact),
                    icon = KolayIcons.Contact,
                    onClick = { insertContact(context, content, openFailedToast) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            is QrContent.Phone -> {
                KolayPrimaryButton(
                    text = stringResource(R.string.result_call_phone),
                    icon = KolayIcons.Phone,
                    onClick = {
                        val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", content.number, null))
                        runCatching { context.startActivity(intent) }.onFailure {
                            Toast.makeText(context, openFailedToast, Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            is QrContent.Email -> {
                KolayPrimaryButton(
                    text = stringResource(R.string.result_send_email),
                    icon = KolayIcons.Mail,
                    onClick = {
                        val intent = Intent(Intent.ACTION_SENDTO, "mailto:${Uri.encode(content.address)}".toUri()).apply {
                            if (content.subject.isNotEmpty()) putExtra(Intent.EXTRA_SUBJECT, content.subject)
                            if (content.body.isNotEmpty()) putExtra(Intent.EXTRA_TEXT, content.body)
                        }
                        runCatching { context.startActivity(intent) }.onFailure {
                            Toast.makeText(context, openFailedToast, Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            is QrContent.BlockedLink, is QrContent.PlainText -> Unit
        }

        // Copy + Share row always available
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val copyAction = {
                copySensitive(context, content.raw)
                Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
            }
            if (content is QrContent.PlainText) {
                KolayPrimaryButton(
                    text = stringResource(R.string.action_copy),
                    icon = KolayIcons.Copy,
                    onClick = copyAction,
                    modifier = Modifier.weight(1f),
                )
            } else {
                KolayTonalButton(
                    text = stringResource(R.string.action_copy),
                    icon = KolayIcons.Copy,
                    onClick = copyAction,
                    modifier = Modifier.weight(1f),
                )
            }
            KolayTonalButton(
                text = stringResource(R.string.action_share),
                icon = KolayIcons.Share,
                onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, content.raw)
                    context.startActivity(Intent.createChooser(shareIntent, null))
                },
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(2.dp))
        KolayTonalButton(
            text = stringResource(R.string.action_close),
            onClick = onClose,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DetailCard(content: @Composable () -> Unit) {
    val k = KolayThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(k.surface2)
            .border(1.dp, k.line, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        content()
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    val k = KolayThemeTokens.colors
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = k.ink3)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = k.ink,
        )
    }
}

@Composable
private fun typeMeta(content: QrContent): Pair<KolayIconSpec, String> = when (content) {
    is QrContent.WebLink -> KolayIcons.Link to stringResource(R.string.type_web_link)
    is QrContent.AppLink -> KolayIcons.OpenApp to stringResource(R.string.type_app_link)
    is QrContent.BlockedLink -> KolayIcons.Warning to stringResource(R.string.type_blocked_link)
    is QrContent.Wifi -> KolayIcons.Wifi to stringResource(R.string.type_wifi)
    is QrContent.Contact -> KolayIcons.Contact to stringResource(R.string.type_contact)
    is QrContent.Phone -> KolayIcons.Phone to stringResource(R.string.type_phone)
    is QrContent.Email -> KolayIcons.Mail to stringResource(R.string.type_email)
    is QrContent.PlainText -> KolayIcons.Copy to stringResource(R.string.type_text)
}

private fun copySensitive(context: Context, text: String) {
    val clip = ClipData.newPlainText("QR", text).apply {
        description.extras = PersistableBundle().apply {
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
    }
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(clip)
}

private fun connectWifi(context: Context, wifi: QrContent.Wifi, copiedToast: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && QrPayload.canSuggestWifi(wifi.security, wifi.password)) {
        val builder = WifiNetworkSuggestion.Builder()
            .setSsid(wifi.ssid)
            .setIsHiddenSsid(wifi.hidden)
        if (wifi.security != QrPayload.WifiSecurity.OPEN) {
            builder.setWpa2Passphrase(wifi.password)
        }
        val suggestions = arrayListOf(builder.build())
        val intent = Intent(Settings.ACTION_WIFI_ADD_NETWORKS).apply {
            putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, suggestions)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
        }
    } else {
        if (wifi.password.isNotEmpty()) {
            copySensitive(context, wifi.password)
            Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
        }
        runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
    }
}

private fun insertContact(context: Context, contact: QrContent.Contact, errorToast: String) {
    val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
        type = ContactsContract.RawContacts.CONTENT_TYPE
        if (contact.name.isNotEmpty()) putExtra(ContactsContract.Intents.Insert.NAME, contact.name)
        if (contact.phone.isNotEmpty()) putExtra(ContactsContract.Intents.Insert.PHONE, contact.phone)
        if (contact.email.isNotEmpty()) putExtra(ContactsContract.Intents.Insert.EMAIL, contact.email)
        if (contact.org.isNotEmpty()) putExtra(ContactsContract.Intents.Insert.COMPANY, contact.org)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        Toast.makeText(context, errorToast, Toast.LENGTH_SHORT).show()
    }
}
