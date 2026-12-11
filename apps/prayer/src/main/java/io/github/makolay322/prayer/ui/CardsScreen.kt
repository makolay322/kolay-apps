package io.github.makolay322.prayer.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.makolay322.core.ui.components.KolayPrimaryButton
import io.github.makolay322.core.ui.components.KolaySwitchRow
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.prayer.R
import io.github.makolay322.prayer.cards.CardContent
import io.github.makolay322.prayer.cards.CardRenderer
import io.github.makolay322.prayer.cards.Occasion
import io.github.makolay322.prayer.data.PrayerSettings
import io.github.makolay322.prayer.domain.Hadith
import io.github.makolay322.prayer.domain.HadithSelector
import io.github.makolay322.prayer.domain.HijriCalendar
import io.github.makolay322.prayer.domain.SpecialDayType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The occasion closest to today: a special day within two days, Ramadan, Friday, otherwise general. */
fun suggestedOccasion(today: LocalDate, settings: PrayerSettings): Occasion {
    val near = HijriCalendar.next(today, settings.hijriOffset, settings.showKandil)
        ?.takeIf { today.until(it.date, ChronoUnit.DAYS) <= 2 }
    return when {
        near?.type == SpecialDayType.EID_FITR || near?.type == SpecialDayType.EID_ADHA -> Occasion.EID
        near?.type == SpecialDayType.RAMADAN -> Occasion.RAMADAN
        near != null && (near.type.kandil || near.type == SpecialDayType.QADR) -> Occasion.KANDIL
        HijriCalendar.hijri(today, settings.hijriOffset).month == 9 -> Occasion.RAMADAN
        today.dayOfWeek == DayOfWeek.THURSDAY || today.dayOfWeek == DayOfWeek.FRIDAY -> Occasion.FRIDAY
        else -> Occasion.GENERAL
    }
}

fun occasionLabel(o: Occasion): Int = when (o) {
    Occasion.FRIDAY -> R.string.occasion_friday
    Occasion.RAMADAN -> R.string.occasion_ramadan
    Occasion.KANDIL -> R.string.occasion_kandil
    Occasion.EID -> R.string.occasion_eid
    Occasion.GENERAL -> R.string.occasion_general
}

fun cardTitle(o: Occasion): Int = when (o) {
    Occasion.FRIDAY -> R.string.card_title_friday
    Occasion.RAMADAN -> R.string.card_title_ramadan
    Occasion.KANDIL -> R.string.card_title_kandil
    Occasion.EID -> R.string.card_title_eid
    Occasion.GENERAL -> R.string.card_title_general
}

/** [pinned] is a hadith the user picked elsewhere; shuffling moves on to others. */
@Composable
fun CardsScreen(
    hadiths: List<Hadith>,
    initialOccasion: Occasion,
    pinned: Hadith?,
    onUnpin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = currentLocale()
    var occasionName by rememberSaveable { mutableStateOf(initialOccasion.name) }
    val occasion = Occasion.valueOf(occasionName)
    var seed by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var includeArabic by rememberSaveable { mutableStateOf(true) }

    val pool = remember(hadiths, occasion) { HadithSelector.forCard(hadiths, occasion.topics) }
    val hadith = pinned ?: pool.getOrNull(Math.floorMod(seed, maxOf(pool.size, 1).toLong()).toInt())
    val title = stringResource(cardTitle(occasion))
    val source = hadith?.let { hadithSource(it) }.orEmpty()

    val content = hadith?.let {
        val arabicOnly = it.translation.isBlank()
        CardContent(
            occasion = occasion,
            title = title,
            text = it.translation,
            arabic = if (arabicOnly || includeArabic) it.arabic else "",
            source = source,
            locale = locale,
        )
    }
    val inspection = LocalInspectionMode.current
    val bitmap by produceState<Bitmap?>(
        // Previews and screenshot tests render at once.
        initialValue = if (inspection && content != null) CardRenderer.render(context, content, seed) else null,
        content, seed,
    ) {
        value = content?.let { withContext(Dispatchers.Default) { CardRenderer.render(context, it, seed) } }
    }

    val scope = rememberCoroutineScope()
    val saved = stringResource(R.string.cards_saved)
    val failed = stringResource(R.string.cards_save_failed)
    val shareTitle = stringResource(R.string.action_share)
    fun report(ok: Boolean) = Toast.makeText(context, if (ok) saved else failed, Toast.LENGTH_SHORT).show()
    // Android 8 and 9 have no permission-free gallery insert: the system file dialog is used instead.
    val createDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
        val image = bitmap
        if (uri != null && image != null) {
            scope.launch { report(withContext(Dispatchers.IO) { writeTo(context, uri, image) }) }
        }
    }

    Page(title = stringResource(R.string.cards_title), modifier = modifier) {
        Chips(
            options = Occasion.entries.map { stringResource(occasionLabel(it)) },
            selected = occasion.ordinal,
            onSelect = {
                occasionName = Occasion.entries[it].name
                onUnpin()
            },
        )
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = listOf(title, hadith?.text.orEmpty(), source).joinToString("\n"),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(image.width.toFloat() / image.height)
                    .clip(RoundedCornerShape(16.dp)),
            )
        } else {
            Box(Modifier.fillMaxWidth().aspectRatio(CardRenderer.WIDTH.toFloat() / CardRenderer.HEIGHT))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KolayPrimaryButton(
                text = shareTitle,
                icon = KolayIcons.Share,
                enabled = image != null,
                onClick = {
                    val current = bitmap ?: return@KolayPrimaryButton
                    scope.launch {
                        val uri = withContext(Dispatchers.IO) { cacheForSharing(context, current) }
                        if (uri == null) report(false) else share(context, uri, shareTitle)
                    }
                },
                modifier = Modifier.weight(1f),
            )
            KolayTonalButton(
                text = stringResource(R.string.action_save),
                icon = KolayIcons.Download,
                enabled = image != null,
                onClick = {
                    val current = bitmap ?: return@KolayTonalButton
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        scope.launch { report(withContext(Dispatchers.IO) { saveToPictures(context, current) }) }
                    } else {
                        runCatching { createDocument.launch("card_${System.currentTimeMillis()}.jpg") }
                            .onFailure { report(false) }
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
        KolayTonalButton(
            text = stringResource(R.string.cards_shuffle),
            icon = KolayIcons.Refresh,
            onClick = {
                onUnpin()
                seed += 1
            },
            modifier = Modifier.fillMaxWidth(),
        )
        if (hadith?.translation?.isNotBlank() == true) {
            KolaySwitchRow(
                title = stringResource(R.string.cards_include_arabic),
                checked = includeArabic,
                onCheckedChange = { includeArabic = it },
            )
        }
        Notice(stringResource(R.string.hadith_ai_note))
    }
}

private fun Bitmap.writeJpeg(out: OutputStream) = compress(Bitmap.CompressFormat.JPEG, 92, out)

private fun writeTo(context: Context, uri: Uri, bitmap: Bitmap): Boolean = runCatching {
    context.contentResolver.openOutputStream(uri)?.use { bitmap.writeJpeg(it) } == true
}.getOrDefault(false)

private fun saveToPictures(context: Context, bitmap: Bitmap): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    var uri: Uri? = null
    return try {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "card_${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Kolay Prayer")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        val target = uri ?: return false
        check(writeTo(context, target, bitmap))
        context.contentResolver.update(target, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        true
    } catch (_: Exception) {
        uri?.let { runCatching { context.contentResolver.delete(it, null, null) } }
        false
    }
}

private fun cacheForSharing(context: Context, bitmap: Bitmap): Uri? = runCatching {
    val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
    val file = File(dir, "card.jpg")
    file.outputStream().use { bitmap.writeJpeg(it) }
    FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
}.getOrNull()

private fun share(context: Context, uri: Uri, title: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("image/jpeg")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = android.content.ClipData.newRawUri("", uri)
    runCatching { context.startActivity(Intent.createChooser(send, title)) }
}
