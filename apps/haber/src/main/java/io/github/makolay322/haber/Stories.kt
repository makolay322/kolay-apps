package io.github.makolay322.haber

import android.content.Intent
import android.text.format.DateUtils
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource as label
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.SoraFontFamily

private val fonts = listOf(FontFamily.SansSerif, FontFamily.Serif, SoraFontFamily)
private val sizes = listOf(15, 17, 19, 22)

@Composable
private fun Picture(url: String, modifier: Modifier) {
    AsyncImage(url, null, modifier.clip(MaterialTheme.shapes.medium).background(colors.surface2),
        contentScale = ContentScale.Crop)
}

@Composable
private fun Mark(item: Article, change: (Article, Boolean) -> Unit) {
    val description = label(if (item.starred) R.string.unstar else R.string.star)
    IconButton(onClick = { change(item, true) }) {
        Text(if (item.starred) "★" else "☆", fontSize = 26.sp,
            color = if (item.starred) colors.accentInk else colors.ink2,
            modifier = Modifier.semantics { contentDescription = description })
    }
}

@Composable
internal fun StoryRow(item: Article, featured: Boolean, prefs: Preferences, revision: Int,
                     change: (Article, Boolean) -> Unit, open: () -> Unit) {
    val layout = remember(revision, item.feed) { prefs.number("layout" + item.feed, -1).takeIf { it >= 0 } ?: prefs.number("layout", 1) }
    val space = listOf(6, 12, 18)[prefs.number("density", 1)].dp
    val image = item.image?.takeIf { prefs.flag("images", true) }
    val size = sizes[prefs.number("size", 1)] + if (layout == 2) 3 else 0
    val color = when {
        featured -> colors.primarySoft
        layout == 0 -> colors.bg
        else -> colors.surface
    }
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(color)
        .clickable(onClick = open).padding(horizontal = if (layout == 0) 4.dp else 14.dp, vertical = space)) {
        if (layout == 2 && image != null) Picture(image, Modifier.fillMaxWidth().aspectRatio(1.95f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text((if (featured) "◆  " else if (!item.read) "●  " else "") + item.source,
                Modifier.weight(1f), color = colors.accentInk, style = MaterialTheme.typography.labelMedium,
                overflow = TextOverflow.Ellipsis, maxLines = 1)
            if (item.published > 0) Text(DateUtils.getRelativeTimeSpanString(item.published).toString(),
                color = colors.ink2, style = MaterialTheme.typography.bodySmall)
            Mark(item, change)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(item.title, fontFamily = fonts[prefs.number("font")], fontSize = size.sp,
                    fontWeight = if (item.read) FontWeight.Normal else FontWeight.SemiBold,
                    lineHeight = (size + 5).sp, color = if (item.read) colors.ink2 else colors.ink,
                    maxLines = if (layout == 0) 2 else 4, overflow = TextOverflow.Ellipsis)
                if (layout != 0 && item.text.isNotBlank()) Text(item.text.take(280),
                    color = colors.ink2, style = MaterialTheme.typography.bodyMedium,
                    maxLines = layout + 1, overflow = TextOverflow.Ellipsis)
            }
            if (layout != 2 && image != null) Picture(image, Modifier.size(if (layout == 1) 94.dp else 56.dp))
        }
    }
}

@Composable
internal fun Reading(item: Article, prefs: Preferences, revision: Int,
                     change: (Article, Boolean) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val size = sizes[prefs.number("size", 1)] + 1
    val font = fonts[prefs.number("font")]
    var brief by remember(item.id, revision) {
        mutableStateOf((prefs.number("length" + item.feed, -1).takeIf { it >= 0 } ?: prefs.number("length")) == 1)
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Action(KolayIcons.Back, R.string.back, click = back)
            Text(item.source, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = colors.accentInk, style = MaterialTheme.typography.titleMedium)
            Action(KolayIcons.Check, if (item.read) R.string.mark_unread else R.string.mark_seen, item.read) {
                change(item, false)
            }
            Mark(item, change)
            if (item.link.isNotEmpty()) Action(KolayIcons.Link, R.string.open) {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, item.link.toUri())) }
            }
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Text(item.title, style = MaterialTheme.typography.headlineMedium, fontFamily = font)
            if (item.published > 0) Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(item.published)),
                color = colors.ink2, style = MaterialTheme.typography.bodyMedium)
            if (prefs.flag("images", true)) item.image?.let { Picture(it, Modifier.fillMaxWidth().aspectRatio(1.7f)) }
            if (item.text.length > 450) Choices(null, listOf(label(R.string.full), label(R.string.brief)),
                if (brief) 1 else 0) { brief = it == 1 }
            val content = if (brief && item.text.length > 450) item.text.take(450).trimEnd() + "…" else item.text
            Text(content, fontFamily = font, fontSize = size.sp,
                lineHeight = (size * listOf(1.25, 1.55, 1.85)[prefs.number("spacing", 1)]).sp)
            TextButton(onClick = { change(item, false) }) {
                Text(label(if (item.read) R.string.mark_unread else R.string.mark_seen))
            }
        }
    }
}
