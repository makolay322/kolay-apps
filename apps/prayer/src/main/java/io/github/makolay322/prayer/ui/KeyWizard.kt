package io.github.makolay322.prayer.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.makolay322.core.ui.components.KolayCard
import io.github.makolay322.core.ui.components.KolayPrimaryButton
import io.github.makolay322.core.ui.components.KolayTextField
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.prayer.R
import io.github.makolay322.prayer.data.LlmClient
import io.github.makolay322.prayer.data.LlmReply
import io.github.makolay322.prayer.data.PrayerPrefs
import io.github.makolay322.prayer.data.PrayerSettings
import io.github.makolay322.prayer.data.SecretStore
import io.github.makolay322.prayer.domain.KeyCheck
import io.github.makolay322.prayer.domain.KeyFormat
import io.github.makolay322.prayer.domain.LlmError
import io.github.makolay322.prayer.domain.LlmProvider
import io.github.makolay322.prayer.domain.UrlPolicy
import kotlinx.coroutines.launch

sealed interface TestState {
    data object None : TestState
    data object Running : TestState
    data class Success(val model: String) : TestState
    data class Failure(val message: Int) : TestState
}

data class WizardActions(
    val back: () -> Unit,
    val next: () -> Unit,
    val selectProvider: (LlmProvider) -> Unit,
    val openKeyPage: () -> Unit,
    val editKey: (String) -> Unit,
    val editUrl: (String) -> Unit,
    val editModel: (String) -> Unit,
    val paste: () -> Unit,
    val test: () -> Unit,
    val finish: () -> Unit,
)

const val WIZARD_STEPS = 3

/** Walks someone who has never heard of an API key through getting, pasting and testing one. */
@Composable
fun KeyWizard(
    prefs: PrayerPrefs,
    settings: PrayerSettings,
    secrets: SecretStore,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val llm = remember { LlmClient() }
    var step by rememberSaveable { mutableIntStateOf(0) }
    var key by remember { mutableStateOf("") }
    var test by remember { mutableStateOf<TestState>(TestState.None) }
    val noBrowser = stringResource(io.github.makolay322.core.ui.R.string.core_bug_no_browser)

    val back = {
        if (step == 0) onClose() else {
            step--
            test = TestState.None
        }
    }
    BackHandler { back() }

    val actions = WizardActions(
        back = back,
        next = {
            // A custom server has no key page to visit.
            step = if (step == 0 && settings.provider == LlmProvider.CUSTOM) 2 else step + 1
        },
        selectProvider = { p ->
            prefs.update { it.copy(provider = p) }
            key = ""
            test = TestState.None
        },
        openKeyPage = {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(settings.provider.keyPage))
            runCatching { context.startActivity(intent) }
                .onFailure { Toast.makeText(context, noBrowser, Toast.LENGTH_LONG).show() }
        },
        editKey = {
            key = it
            test = TestState.None
        },
        editUrl = { url -> prefs.update { it.copy(customBaseUrl = url) }; test = TestState.None },
        editModel = { m -> prefs.update { it.copy(customModel = m) }; test = TestState.None },
        paste = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val text = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)
            if (!text.isNullOrBlank()) {
                key = KeyFormat.clean(text.toString())
                test = TestState.None
            }
        },
        test = {
            val current = prefs.current
            val base = current.llmBaseUrl
            val slot = SecretStore.slot(current)
            val cleaned = KeyFormat.clean(key)
            if (base == null || slot == null) {
                test = TestState.Failure(R.string.llm_bad_url)
            } else {
                test = TestState.Running
                scope.launch {
                    val fixed = if (current.provider == LlmProvider.CUSTOM) current.customModel.trim() else ""
                    when (val reply = llm.test(current.provider, base, cleaned, fixed)) {
                        is LlmReply.Ok -> {
                            test = if (secrets.put(slot, cleaned)) {
                                prefs.update { it.copy(model = reply.model) }
                                TestState.Success(reply.model)
                            } else TestState.Failure(R.string.wizard_store_failed)
                        }
                        is LlmReply.Failed -> {
                            // A rate limit means the key itself was accepted.
                            if (reply.error == LlmError.RATE_LIMIT) secrets.put(slot, cleaned)
                            test = TestState.Failure(llmErrorMessage(reply.error))
                        }
                    }
                }
            }
        },
        finish = onClose,
    )

    KeyWizardContent(step, settings, key, test, actions, modifier)
}

@Composable
fun KeyWizardContent(
    step: Int,
    settings: PrayerSettings,
    key: String,
    test: TestState,
    actions: WizardActions,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    val provider = settings.provider
    Page(title = stringResource(R.string.wizard_title), modifier = modifier, onBack = actions.back) {
        Text(
            stringResource(R.string.wizard_step, step + 1, WIZARD_STEPS),
            style = MaterialTheme.typography.labelMedium,
            color = k.ink3,
        )
        when (step) {
            0 -> {
                KolayCard {
                    Text(stringResource(R.string.wizard_what_title), style = MaterialTheme.typography.titleLarge, color = k.ink)
                    Text(
                        stringResource(R.string.wizard_what_body),
                        style = MaterialTheme.typography.bodyLarge,
                        color = k.ink2,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Text(stringResource(R.string.wizard_choose), style = MaterialTheme.typography.titleMedium, color = k.ink2)
                LlmProvider.entries.forEach { p ->
                    ChoiceRow(
                        label = if (p == LlmProvider.CUSTOM) stringResource(R.string.provider_custom) else p.label,
                        detail = stringResource(
                            when (p) {
                                LlmProvider.GEMINI -> R.string.provider_gemini_note
                                LlmProvider.GROQ -> R.string.provider_groq_note
                                LlmProvider.OPENROUTER -> R.string.provider_openrouter_note
                                LlmProvider.OPENAI -> R.string.provider_openai_note
                                LlmProvider.CUSTOM -> R.string.provider_custom_note
                            },
                        ),
                        selected = p == provider,
                        onClick = { actions.selectProvider(p) },
                    )
                }
                KolayPrimaryButton(stringResource(R.string.action_next), actions.next, Modifier.fillMaxWidth())
            }
            1 -> {
                KolayPrimaryButton(
                    stringResource(R.string.wizard_open_page),
                    actions.openKeyPage,
                    Modifier.fillMaxWidth(),
                    icon = KolayIcons.OpenApp,
                )
                Text(provider.keyPage.removePrefix("https://"), style = MaterialTheme.typography.bodySmall, color = k.ink3)
                val steps = listOf(
                    if (provider == LlmProvider.GEMINI) R.string.wizard_gemini_1 else R.string.wizard_other_1,
                    R.string.wizard_2_create,
                    R.string.wizard_3_copy,
                    R.string.wizard_4_return,
                )
                steps.forEachIndexed { i, text -> NumberedStep(i, stringResource(text)) }
                Notice(stringResource(R.string.wizard_secret_note), icon = KolayIcons.Lock)
                KolayTonalButton(stringResource(R.string.wizard_have_key), actions.next, Modifier.fillMaxWidth())
            }
            else -> {
                if (provider == LlmProvider.CUSTOM) {
                    KolayTextField(
                        settings.customBaseUrl, actions.editUrl,
                        label = stringResource(R.string.wizard_url), placeholder = "https://example.com/v1/",
                    )
                    if (settings.customBaseUrl.isNotBlank() && UrlPolicy.normalize(settings.customBaseUrl) == null) {
                        Notice(stringResource(R.string.llm_bad_url), icon = KolayIcons.Warning, warning = true)
                    }
                    KolayTextField(settings.customModel, actions.editModel, label = stringResource(R.string.wizard_model))
                }
                KolayTextField(key, actions.editKey, label = stringResource(R.string.wizard_key_label))
                KolayTonalButton(stringResource(R.string.wizard_paste), actions.paste, Modifier.fillMaxWidth(), icon = KolayIcons.Copy)
                val check = KeyFormat.check(provider, KeyFormat.clean(key))
                when (check) {
                    KeyCheck.HAS_SPACES -> Notice(stringResource(R.string.key_has_spaces), icon = KolayIcons.Warning, warning = true)
                    KeyCheck.TOO_SHORT -> Notice(stringResource(R.string.key_too_short), icon = KolayIcons.Warning, warning = true)
                    KeyCheck.UNEXPECTED_PREFIX -> Notice(
                        stringResource(R.string.key_prefix, provider.keyPrefixes.joinToString(" / ")),
                        icon = KolayIcons.Warning,
                        warning = true,
                    )
                    KeyCheck.EMPTY, KeyCheck.OK -> Unit
                }
                when (test) {
                    TestState.Running -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = k.primary, modifier = Modifier.size(24.dp))
                        Text(stringResource(R.string.wizard_testing), style = MaterialTheme.typography.bodyLarge, color = k.ink2)
                    }
                    is TestState.Success -> {
                        Notice(stringResource(R.string.wizard_success, test.model), icon = KolayIcons.Check)
                        KolayPrimaryButton(stringResource(R.string.action_done), actions.finish, Modifier.fillMaxWidth(), icon = KolayIcons.Check)
                    }
                    is TestState.Failure -> Notice(stringResource(test.message), icon = KolayIcons.Warning, warning = true)
                    TestState.None -> Unit
                }
                if (test !is TestState.Success) {
                    KolayPrimaryButton(
                        stringResource(R.string.wizard_test),
                        actions.test,
                        Modifier.fillMaxWidth(),
                        enabled = test != TestState.Running &&
                            (check == KeyCheck.OK || check == KeyCheck.UNEXPECTED_PREFIX),
                    )
                }
            }
        }
    }
}

@Composable
private fun NumberedStep(index: Int, text: String) {
    val k = KolayThemeTokens.colors
    KolayCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(k.primarySoft), contentAlignment = Alignment.Center) {
                Text("${index + 1}", style = MaterialTheme.typography.labelLarge, color = k.onPrimarySoft)
            }
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.bodyLarge, color = k.ink)
            }
            StepArt(index)
        }
    }
}

/** Small flat drawings: 0 sign in, 1 create button, 2 copy, 3 paste into the app. */
@Composable
private fun StepArt(index: Int) {
    val k = KolayThemeTokens.colors
    val base = k.surface2
    val body = k.primary
    val accent = k.accent
    Canvas(Modifier.size(56.dp).height(56.dp)) {
        val u = size.width / 56f
        fun box(x: Float, y: Float, w: Float, h: Float, color: androidx.compose.ui.graphics.Color, r: Float = 6f) =
            drawRoundRect(color, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(r * u))
        box(0f, 4f, 56f, 48f, base, 10f)
        when (index) {
            0 -> {
                drawCircle(body, 9f * u, Offset(28f * u, 22f * u))
                drawArc(body, 180f, 180f, true, Offset(13f * u, 34f * u), Size(30f * u, 24f * u))
                drawCircle(accent, 5f * u, Offset(41f * u, 18f * u))
            }
            1 -> {
                box(8f, 19f, 40f, 18f, body, 9f)
                box(24f, 26f, 8f, 4f, accent, 1f)
                box(26f, 24f, 4f, 8f, accent, 1f)
            }
            2 -> {
                box(13f, 11f, 22f, 26f, body)
                box(22f, 20f, 22f, 26f, accent)
            }
            else -> {
                box(7f, 20f, 42f, 16f, k.surface, 5f)
                for (i in 0..3) drawCircle(body, 2.6f * u, Offset((15f + i * 8f) * u, 28f * u))
                box(43f, 15f, 4f, 26f, accent, 1f)
            }
        }
    }
}
