package io.github.makolay322.haber

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource as label
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import io.github.makolay322.core.ui.icons.*
import io.github.makolay322.core.ui.theme.*
import io.github.makolay322.core.update.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

class MainActivity : AppCompatActivity() {
    private val reader by viewModels<Reader>()
    private val appearance by lazy { ThemePreferences(this).state.value }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SelfUpdater.checkOnLaunch(this, SelfUpdateConfig(BuildConfig.UPDATE_REPO_OWNER,
            BuildConfig.UPDATE_REPO_NAME, BuildConfig.UPDATE_TAG_PREFIX, BuildConfig.UPDATE_PUBKEY_B64))
        setContent {
            ApplySystemBars(appearance.darkMode)
            KolayTheme(appearance.preset, appearance.darkMode) {
                Surface(Modifier.fillMaxSize(), color = colors.bg, contentColor = colors.ink) {
                    Box(Modifier.safeDrawingPadding()) {
                        val stories by reader.stories.collectAsStateWithLifecycle()
                        val busy by reader.busy.collectAsStateWithLifecycle()
                        if (stories.isNotEmpty()) Pages(reader, stories, ::open)
                        else if (!busy) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(label(R.string.empty))
                            TextButton(onClick = reader::reload) { Text(label(R.string.refresh)) }
                        }
                        // First load has nothing to show yet: a centred spinner, not a blank screen.
                        if (busy && stories.isEmpty()) CircularProgressIndicator(Modifier.align(Alignment.Center), color = colors.accent)
                        if (busy && stories.isNotEmpty()) LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.accent,
                            trackColor = colors.surface2,
                        )
                        IconButton(::settings, Modifier.align(Alignment.TopEnd)) {
                            KolayIcon(KolayIcons.Settings, label(R.string.settings), size = 23.dp, tint = colors.ink)
                        }
                    }
                }
            }
        }
    }

    private fun settings() = startActivity(Intent(this, SettingsActivity::class.java))

    private fun open(url: String) {
        val id = browser
        if (id == null || id !in browsers()) return settings()
        try {
            startActivity(webIntent(url).setPackage(id))
        } catch (_: ActivityNotFoundException) {
            settings()
        } catch (_: SecurityException) {
            settings()
        }
    }

    override fun onResume() {
        super.onResume()
        SelfUpdater.onResume(this)
        reader.reload()
    }

    override fun onRestart() {
        super.onRestart()
        if (appearance != ThemePreferences(this).state.value) recreate()
    }
}

@Composable
private fun Pages(reader: Reader, stories: List<Story>, open: (String) -> Unit) {
    val pager = rememberPagerState { stories.size }
    val seen by reader.read.collectAsStateWithLifecycle()
    LaunchedEffect(pager, stories) {
        val anchor = reader.current?.url
        val position = stories.indexOfFirst { it.url == anchor }
        if (position >= 0 && !pager.isScrollInProgress && pager.currentPage != position) {
            pager.scrollToPage(position)
        }
        snapshotFlow { stories.getOrNull(pager.settledPage) }.collectLatest { story ->
            reader.current = story
            delay(700)
            if (story != null) reader.mark(story.url)
        }
    }
    VerticalPager(pager, Modifier.fillMaxSize(), key = { stories[it].url }) { index ->
        val story = stories[index]
        Column(Modifier.fillMaxSize().pointerInput(story.url) {
            detectTapGestures(onDoubleTap = { open(story.url) })
        }.padding(horizontal = 20.dp)) {
            Row(Modifier.height(56.dp).fillMaxWidth().padding(end = 44.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(story.source.topic, color = colors.accentInk, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                Text("${index + 1} / ${stories.size}", color = colors.ink2, style = MaterialTheme.typography.labelMedium)
            }
            Box(Modifier.fillMaxWidth().weight(1f).clip(MaterialTheme.shapes.large).background(colors.primarySoft),
                contentAlignment = Alignment.Center) {
                SubcomposeAsyncImage(story.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                    error = { Box(contentAlignment = Alignment.Center) {
                        KolayIcon(KolayIcons.Book, null, size = 64.dp, tint = colors.accentInk)
                    } })
            }
            Row(Modifier.weight(1.25f).padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val time = if (story.time > 0) DateUtils.getRelativeTimeSpanString(story.time) else ""
                    Text(listOf(story.source.name, time).filter { it.isNotEmpty() }.joinToString("  ·  "),
                        color = colors.accentInk, style = MaterialTheme.typography.labelLarge)
                    Text(story.title, style = MaterialTheme.typography.headlineSmall, maxLines = 5,
                        overflow = TextOverflow.Ellipsis)
                    Text(story.summary, Modifier.weight(1f), color = colors.ink2, overflow = TextOverflow.Ellipsis)
                }
                Beads(stories, index, seen)
            }
            Text(label(R.string.hint), Modifier.padding(vertical = 12.dp), color = colors.ink2,
                style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun Beads(stories: List<Story>, index: Int, seen: Set<String>) {
    val count = minOf(11, stories.size)
    val start = (index - count / 2).coerceIn(0, stories.size - count)
    val read = stories.count { it.url in seen }
    Column(Modifier.padding(start = 10.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)) {
        repeat(count) {
            val pos = start + it
            val dot = Modifier.size(if (pos == index) 11.dp else 7.dp)
            Box(when {
                pos == index -> dot.background(colors.accentInk, CircleShape)
                stories[pos].url in seen -> dot.background(colors.ink3, CircleShape)
                else -> dot.border(1.dp, colors.ink, CircleShape)
            })
        }
        Text(label(R.string.progress_count, read, stories.size - read), color = colors.ink2,
            style = MaterialTheme.typography.labelSmall)
    }
}
