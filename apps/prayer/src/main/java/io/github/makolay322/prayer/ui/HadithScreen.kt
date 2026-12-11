package io.github.makolay322.prayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import android.content.Intent
import io.github.makolay322.core.ui.components.KolayCard
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.prayer.R
import io.github.makolay322.prayer.domain.Hadith
import io.github.makolay322.prayer.domain.Topics

@Composable
fun ArabicText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = TextStyle(fontSize = 22.sp, lineHeight = 38.sp, textDirection = TextDirection.Rtl),
        color = KolayThemeTokens.colors.ink,
        textAlign = TextAlign.Start,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun HadithCard(hadith: Hadith, onMakeCard: (Hadith) -> Unit, modifier: Modifier = Modifier, heading: String? = null) {
    val k = KolayThemeTokens.colors
    val context = LocalContext.current
    var showArabic by rememberSaveable(hadith.id) { mutableStateOf(false) }
    val source = hadithSource(hadith)
    val shareTitle = stringResource(R.string.action_share)

    KolayCard(modifier = modifier) {
        if (heading != null) {
            Text(heading, style = MaterialTheme.typography.titleMedium, color = k.accentInk)
            Spacer(Modifier.height(8.dp))
        }
        if (hadith.translation.isBlank()) {
            ArabicText(hadith.arabic)
        } else {
            Text(hadith.translation, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 26.sp), color = k.ink)
            if (showArabic) {
                Spacer(Modifier.height(10.dp))
                ArabicText(hadith.arabic)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(source, style = MaterialTheme.typography.bodyMedium, color = k.ink3)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (hadith.translation.isNotBlank()) {
                KolayTonalButton(
                    text = stringResource(if (showArabic) R.string.hadith_hide_arabic else R.string.hadith_show_arabic),
                    onClick = { showArabic = !showArabic },
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Spacer(Modifier.weight(0.01f))
            IconTap(KolayIcons.Card, stringResource(R.string.hadith_make_card), { onMakeCard(hadith) })
            IconTap(KolayIcons.Share, shareTitle, { shareText(context, hadith.text + "\n— " + source, shareTitle) })
        }
    }
}

private fun shareText(context: Context, text: String, title: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(send, title)) }
}

@Composable
fun HadithScreen(hadiths: List<Hadith>, onMakeCard: (Hadith) -> Unit, modifier: Modifier = Modifier) {
    val k = KolayThemeTokens.colors
    val topicNames = stringArrayResource(R.array.topic_names)
    // Only offer topics that have entries.
    val topics = remember(hadiths) { Topics.all.filter { t -> hadiths.any { t in it.topics } } }
    var selected by rememberSaveable { mutableStateOf("") }
    val shown = remember(hadiths, selected) {
        if (selected.isEmpty()) hadiths else hadiths.filter { selected in it.topics }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(selected) { listState.scrollToItem(0) }

    Column(modifier.fillMaxSize().background(k.bg).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(16.dp))
        PageTitle(stringResource(R.string.nav_hadith))
        Spacer(Modifier.height(10.dp))
        Chips(
            options = listOf(stringResource(R.string.topic_all)) + topics.map { topicNames[Topics.all.indexOf(it)] },
            selected = topics.indexOf(selected) + 1,
            onSelect = { selected = if (it == 0) "" else topics[it - 1] },
        )
        Spacer(Modifier.height(10.dp))
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Notice(stringResource(R.string.hadith_ai_note)) }
            items(shown, key = { it.id }) { HadithCard(it, onMakeCard) }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}
