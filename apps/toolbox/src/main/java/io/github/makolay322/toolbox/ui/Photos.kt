package io.github.makolay322.toolbox.ui

import android.Manifest
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Intent
import android.graphics.*
import android.media.ExifInterface
import android.media.ExifInterface.*
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore.Images.Media
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.core.graphics.createBitmap
import io.github.makolay322.core.ui.components.*
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.toolbox.R
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

private data class Copy(val uri: Uri, val before: Long?, val after: Long)

@Composable
internal fun PhotoScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val qualities = listOf(70, 80, 90, 95)
    var selected by rememberSaveable { mutableIntStateOf(2) }
    var busy by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    val results = remember { mutableStateListOf<Copy?>() }
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia()) { photos ->
        if (photos.isEmpty()) return@rememberLauncherForActivityResult
        val quality = qualities[selected]
        busy = true
        results.clear()
        scope.launch {
            try {
                for (photo in photos) {
                    results.add(withContext(Dispatchers.IO) {
                        try {
                            context.contentResolver.compressPhoto(photo, quality)
                        } catch (_: OutOfMemoryError) {
                            null
                        } catch (_: Exception) {
                            null
                        }
                    })
                }
            } finally {
                busy = false
            }
        }
    }
    fun pick() = picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
    val permission = rememberLauncherForActivityResult(RequestPermission()) {
        denied = !it
        if (it) pick()
    }
    KolaySectionTitle(stringResource(R.string.quality))
    KolaySegmentedControl(qualities.map { it.toString() }, selected, { if (!busy) selected = it })
    Text(stringResource(R.string.photo_folder), color = KolayThemeTokens.colors.ink2)
    KolayPrimaryButton(stringResource(R.string.pick), {
        if (Build.VERSION.SDK_INT < 29) permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        else pick()
    }, icon = KolayIcons.Gallery, enabled = !busy)
    if (busy) LinearProgressIndicator()
    if (denied) Text(stringResource(R.string.write_permission), color = KolayThemeTokens.colors.danger)
    val units = stringArrayResource(R.array.size_units)
    results.forEachIndexed { index, copy ->
        KolayCard {
            if (copy == null) {
                Text(stringResource(R.string.photo_error, index + 1), color = KolayThemeTokens.colors.danger)
            } else {
                Text(stringResource(R.string.sizes, index + 1, formatSize(copy.before, units), formatSize(copy.after, units)))
                if (copy.before != null && copy.after >= copy.before) Text(stringResource(R.string.larger))
                KolayTonalButton(stringResource(R.string.share), {
                    val intent = Intent(Intent.ACTION_SEND).setType("image/jpeg")
                        .putExtra(Intent.EXTRA_STREAM, copy.uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(Intent.createChooser(intent, null))
                }, icon = KolayIcons.Share)
            }
        }
    }
}

internal fun formatSize(bytes: Long?, units: Array<String>): String = when {
    bytes == null || bytes < 0 -> "—"
    bytes < 1024 -> "$bytes ${units[0]}"
    bytes < 1048576 -> "%.1f %s".format(bytes / 1024.0, units[1])
    else -> "%.1f %s".format(bytes / 1048576.0, units[2])
}

@Suppress("DEPRECATION")
private fun ContentResolver.compressPhoto(source: Uri, quality: Int): Copy {
    val before = runCatching {
        query(source, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0).takeIf { n -> n >= 0 } else null
        }
    }.getOrNull() ?: openAssetFileDescriptor(source, "r")?.use { it.length.takeIf { n -> n >= 0 } }
    val exif = runCatching { openInputStream(source)?.use { ExifInterface(it) } }.getOrNull()
    val name = "Kolay-${UUID.randomUUID()}.jpg"
    val values = ContentValues().apply {
        put(Media.DISPLAY_NAME, name)
        put(Media.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= 29) {
            put(Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Kolay")
            put(Media.IS_PENDING, 1)
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Kolay")
            check(dir.mkdirs() || dir.isDirectory)
            put(Media.DATA, File(dir, name).absolutePath)
        }
    }
    val output = checkNotNull(insert(Media.EXTERNAL_CONTENT_URI, values))
    var published = false
    try {
        val bitmap = decode(source, exif)
        try {
            checkNotNull(openOutputStream(output)).use {
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it))
            }
        } finally {
            bitmap.recycle()
        }
        if (exif != null) {
            try {
                openFileDescriptor(output, "rw")?.use {
                    val target = ExifInterface(it.fileDescriptor)
                    for (tag in tags) exif.getAttribute(tag)?.let { value -> target.setAttribute(tag, value) }
                    target.setAttribute(TAG_ORIENTATION, ORIENTATION_NORMAL.toString())
                    target.saveAttributes()
                }
            } catch (_: Exception) {
                // Metadata is optional on providers without seekable descriptors.
            }
        }
        val after = checkNotNull(openFileDescriptor(output, "r")).use { it.statSize }
        if (Build.VERSION.SDK_INT >= 29) {
            check(update(output, ContentValues().apply { put(Media.IS_PENDING, 0) }, null, null) == 1)
        }
        published = true
        return Copy(output, before, after)
    } finally {
        if (!published) delete(output, null, null)
    }
}

private fun ContentResolver.decode(uri: Uri, exif: ExifInterface?): Bitmap {
    val transform = Matrix()
    val bitmap = if (Build.VERSION.SDK_INT >= 28) {
        // ImageDecoder already applies all EXIF orientations.
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(this, uri)) { decoder, _, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        when (exif?.getAttributeInt(TAG_ORIENTATION, ORIENTATION_NORMAL)) {
            ORIENTATION_FLIP_HORIZONTAL -> transform.setScale(-1f, 1f)
            ORIENTATION_FLIP_VERTICAL -> transform.setScale(1f, -1f)
            ORIENTATION_ROTATE_180 -> transform.setRotate(180f)
            ORIENTATION_ROTATE_90 -> transform.setRotate(90f)
            ORIENTATION_ROTATE_270 -> transform.setRotate(-90f)
            ORIENTATION_TRANSPOSE -> { transform.setRotate(90f); transform.postScale(-1f, 1f) }
            ORIENTATION_TRANSVERSE -> { transform.setRotate(90f); transform.postScale(1f, -1f) }
        }
        checkNotNull(openInputStream(uri)?.use { BitmapFactory.decodeStream(it) })
    }
    if (transform.isIdentity && !bitmap.hasAlpha()) return bitmap
    try {
        val bounds = RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat())
        transform.mapRect(bounds)
        transform.postTranslate(-bounds.left, -bounds.top)
        val flat = createBitmap(bounds.width().toInt(), bounds.height().toInt())
        Canvas(flat).apply {
            drawColor(Color.WHITE)
            drawBitmap(bitmap, transform, null)
        }
        return flat
    } finally {
        bitmap.recycle()
    }
}

private val tags = listOf(
    TAG_DATETIME, TAG_DATETIME_ORIGINAL, TAG_DATETIME_DIGITIZED,
    TAG_SUBSEC_TIME, TAG_SUBSEC_TIME_ORIGINAL, TAG_SUBSEC_TIME_DIGITIZED,
    "OffsetTime", "OffsetTimeOriginal", "OffsetTimeDigitized",
    TAG_MAKE, TAG_MODEL, TAG_SOFTWARE,
    "LensMake", "LensModel",
    TAG_IMAGE_DESCRIPTION, TAG_ARTIST, TAG_COPYRIGHT,
    TAG_EXPOSURE_TIME, TAG_F_NUMBER, TAG_EXPOSURE_PROGRAM,
    "PhotographicSensitivity", TAG_EXPOSURE_BIAS_VALUE, TAG_MAX_APERTURE_VALUE,
    TAG_METERING_MODE, TAG_LIGHT_SOURCE, TAG_FLASH,
    TAG_FOCAL_LENGTH, TAG_FOCAL_LENGTH_IN_35MM_FILM, TAG_WHITE_BALANCE,
    TAG_GPS_LATITUDE, TAG_GPS_LATITUDE_REF, TAG_GPS_LONGITUDE, TAG_GPS_LONGITUDE_REF,
    TAG_GPS_ALTITUDE, TAG_GPS_ALTITUDE_REF, TAG_GPS_TIMESTAMP, TAG_GPS_DATESTAMP,
    TAG_GPS_PROCESSING_METHOD,
)
