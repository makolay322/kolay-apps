package io.github.makolay322.qr.ui

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.zxing.common.BitMatrix
import io.github.makolay322.core.ui.components.KolayCard
import io.github.makolay322.core.ui.components.KolayPrimaryButton
import io.github.makolay322.core.ui.components.KolaySegmentedControl
import io.github.makolay322.core.ui.components.KolayTextField
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.qr.R
import io.github.makolay322.qr.domain.QrEncoder
import io.github.makolay322.qr.domain.QrPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private const val MODE_TEXT = 0
private const val MODE_WIFI = 1
private const val MODE_CONTACT = 2

@Composable
fun CreateScreen(
    activity: Activity?,
    modifier: Modifier = Modifier,
    initialMode: Int = MODE_TEXT,
    initialText: String = "",
) {
    val context = LocalContext.current
    val k = KolayThemeTokens.colors
    val scope = rememberCoroutineScope()

    var mode by rememberSaveable { mutableIntStateOf(initialMode) }
    var textInput by rememberSaveable { mutableStateOf(initialText) }
    var ssid by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var securityIdx by rememberSaveable { mutableIntStateOf(0) }
    var hidden by rememberSaveable { mutableStateOf(false) }
    var contactName by rememberSaveable { mutableStateOf("") }
    var contactPhone by rememberSaveable { mutableStateOf("") }
    var contactEmail by rememberSaveable { mutableStateOf("") }
    var contactOrg by rememberSaveable { mutableStateOf("") }
    var brightBoost by remember { mutableStateOf(false) }

    DisposableEffect(activity, brightBoost) {
        if (activity != null) {
            val lp = activity.window.attributes
            lp.screenBrightness = if (brightBoost) 1f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            activity.window.attributes = lp
        }
        onDispose {
            if (activity != null && brightBoost) {
                val lp = activity.window.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                activity.window.attributes = lp
            }
        }
    }

    val securities = QrPayload.WifiSecurity.entries
    val payload = when (mode) {
        MODE_TEXT -> textInput.trim()
        MODE_WIFI -> if (ssid.isBlank()) "" else QrPayload.wifi(ssid, password, securities[securityIdx], hidden)
        else -> if (contactName.isBlank() && contactPhone.isBlank()) "" else QrPayload.vcard(contactName, contactPhone, contactEmail, contactOrg)
    }

    val encodeResult = remember(payload) {
        if (payload.isEmpty()) {
            null to null
        } else {
            runCatching { QrEncoder.encode(payload) }
                .fold(onSuccess = { it to null }, onFailure = { null to true })
        }
    }
    val matrix: BitMatrix? = encodeResult.first
    val tooLong = encodeResult.second == true

    val previewBitmap = remember(matrix) {
        matrix?.let { QrEncoder.renderBitmap(it, targetPx = 420) }
    }

    val savedToast = stringResource(R.string.create_saved_pictures)
    val saveFailedToast = stringResource(R.string.create_save_failed)

    // API 26-28 SAF fallback so we never need WRITE_EXTERNAL_STORAGE
    val legacySaveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png"),
    ) { uri ->
        val m = matrix ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    val bmp = QrEncoder.renderBitmap(m)
                    try {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                        } ?: false
                    } catch (_: Exception) {
                        false
                    } finally {
                        bmp.recycle()
                    }
                }
                Toast.makeText(context, if (ok) savedToast else saveFailedToast, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(k.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.create_title),
            style = MaterialTheme.typography.headlineSmall,
            color = k.ink,
            modifier = Modifier.padding(start = 4.dp),
        )

        KolaySegmentedControl(
            options = listOf(
                stringResource(R.string.create_mode_text),
                stringResource(R.string.create_mode_wifi),
                stringResource(R.string.create_mode_contact),
            ),
            selectedIndex = mode,
            onSelect = { mode = it },
        )

        // Preview card: always black on white for scanner contrast regardless of theme
        KolayCard(padding = PaddingValues(16.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(216.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .border(1.dp, k.line, RoundedCornerShape(16.dp))
                        .clickable(enabled = matrix != null) { brightBoost = !brightBoost },
                    contentAlignment = Alignment.Center,
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.create_qr_cd),
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        val hintText = when {
                            tooLong -> stringResource(R.string.create_too_long)
                            mode == MODE_WIFI -> stringResource(R.string.create_hint_wifi)
                            mode == MODE_CONTACT -> stringResource(R.string.create_hint_contact)
                            else -> stringResource(R.string.create_hint_text)
                        }
                        Text(
                            text = hintText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF4F4054),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.create_brightness_tip),
                    style = MaterialTheme.typography.bodySmall,
                    color = k.ink3,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Form card
        KolayCard(padding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (mode) {
                    MODE_TEXT -> {
                        KolayTextField(
                            value = textInput,
                            onValueChange = { textInput = it },
                            label = stringResource(R.string.create_text_label),
                            placeholder = stringResource(R.string.create_text_placeholder),
                            singleLine = false,
                            maxLines = 5,
                        )
                    }
                    MODE_WIFI -> {
                        KolayTextField(
                            value = ssid,
                            onValueChange = { ssid = it },
                            label = stringResource(R.string.create_wifi_ssid),
                            placeholder = stringResource(R.string.create_wifi_ssid_placeholder),
                        )
                        KolayTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = stringResource(R.string.create_wifi_password),
                            placeholder = stringResource(R.string.create_wifi_password_placeholder),
                        )
                        Text(
                            text = stringResource(R.string.create_wifi_security),
                            style = MaterialTheme.typography.labelMedium,
                            color = k.ink2,
                        )
                        KolaySegmentedControl(
                            options = listOf("WPA/WPA2", "WEP", stringResource(R.string.create_wifi_open)),
                            selectedIndex = securityIdx,
                            onSelect = { securityIdx = it },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.create_wifi_hidden),
                                style = MaterialTheme.typography.bodyLarge,
                                color = k.ink,
                            )
                            Switch(
                                checked = hidden,
                                onCheckedChange = { hidden = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = k.onPrimary,
                                    checkedTrackColor = k.primary,
                                    uncheckedThumbColor = k.ink3,
                                    uncheckedTrackColor = k.surface2,
                                    uncheckedBorderColor = k.line,
                                ),
                            )
                        }
                        Text(
                            text = stringResource(R.string.create_wifi_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = k.ink3,
                        )
                    }
                    else -> {
                        KolayTextField(
                            value = contactName,
                            onValueChange = { contactName = it },
                            label = stringResource(R.string.create_contact_name),
                        )
                        KolayTextField(
                            value = contactPhone,
                            onValueChange = { contactPhone = it },
                            label = stringResource(R.string.create_contact_phone),
                        )
                        KolayTextField(
                            value = contactEmail,
                            onValueChange = { contactEmail = it },
                            label = stringResource(R.string.create_contact_email),
                        )
                        KolayTextField(
                            value = contactOrg,
                            onValueChange = { contactOrg = it },
                            label = stringResource(R.string.create_contact_org),
                        )
                    }
                }
            }
        }

        // Save to Pictures + Share via FileProvider
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KolayTonalButton(
                text = stringResource(R.string.action_save),
                icon = KolayIcons.Download,
                enabled = matrix != null,
                onClick = {
                    val m = matrix ?: return@KolayTonalButton
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { saveToPicturesMediaStore(context, m) }
                            Toast.makeText(context, if (ok) savedToast else saveFailedToast, Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        legacySaveLauncher.launch("QR_${System.currentTimeMillis()}.png")
                    }
                },
                modifier = Modifier.weight(1f),
            )
            KolayPrimaryButton(
                text = stringResource(R.string.action_share),
                icon = KolayIcons.Share,
                enabled = matrix != null,
                onClick = {
                    val m = matrix ?: return@KolayPrimaryButton
                    scope.launch {
                        val uri = withContext(Dispatchers.IO) { writeShareFileProviderPng(context, m) }
                        if (uri != null) {
                            val share = Intent(Intent.ACTION_SEND)
                                .setType("image/png")
                                .putExtra(Intent.EXTRA_STREAM, uri)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            context.startActivity(Intent.createChooser(share, null))
                        } else {
                            Toast.makeText(context, saveFailedToast, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(8.dp))
    }
}

private fun saveToPicturesMediaStore(context: Context, matrix: BitMatrix): Boolean {
    val bmp = QrEncoder.renderBitmap(matrix)
    var outUri: android.net.Uri? = null
    return try {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "QR_${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Kolay QR")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        outUri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return false
        context.contentResolver.openOutputStream(outUri)?.use { os ->
            if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, os)) return false
        } ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            context.contentResolver.update(outUri, done, null, null)
        }
        true
    } catch (_: Exception) {
        if (outUri != null) {
            runCatching { context.contentResolver.delete(outUri, null, null) }
        }
        false
    } finally {
        bmp.recycle()
    }
}

private fun writeShareFileProviderPng(context: Context, matrix: BitMatrix): android.net.Uri? {
    val bmp = QrEncoder.renderBitmap(matrix)
    return try {
        val dir = File(context.cacheDir, "shared_qr").apply { mkdirs() }
        val file = File(dir, "kolay_qr.png")
        FileOutputStream(file).use { os ->
            if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, os)) return null
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    } catch (_: Exception) {
        null
    } finally {
        bmp.recycle()
    }
}
