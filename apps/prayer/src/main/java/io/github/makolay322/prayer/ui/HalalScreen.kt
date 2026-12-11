package io.github.makolay322.prayer.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import io.github.makolay322.core.ui.components.KolayBottomSheet
import io.github.makolay322.core.ui.components.KolayCard
import io.github.makolay322.core.ui.components.KolayListRow
import io.github.makolay322.core.ui.components.KolayPrimaryButton
import io.github.makolay322.core.ui.components.KolaySheetContent
import io.github.makolay322.core.ui.components.KolayTextField
import io.github.makolay322.core.ui.components.KolayTonalButton
import io.github.makolay322.core.ui.icons.KolayIcon
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.core.ui.theme.KolayThemeTokens
import io.github.makolay322.prayer.R
import io.github.makolay322.prayer.data.FoodDatabase
import io.github.makolay322.prayer.data.LabelImage
import io.github.makolay322.prayer.data.LlmClient
import io.github.makolay322.prayer.data.LlmReply
import io.github.makolay322.prayer.data.PrayerPrefs
import io.github.makolay322.prayer.data.PrayerSettings
import io.github.makolay322.prayer.data.ProductLookup
import io.github.makolay322.prayer.data.SecretStore
import io.github.makolay322.prayer.domain.HalalPrompt
import io.github.makolay322.prayer.domain.HalalResult
import io.github.makolay322.prayer.domain.LlmError
import io.github.makolay322.prayer.domain.Madhhab
import io.github.makolay322.prayer.domain.OpenFoodFacts
import io.github.makolay322.prayer.domain.Product
import io.github.makolay322.prayer.domain.UrlPolicy
import io.github.makolay322.prayer.domain.Verdict
import io.github.makolay322.prayer.domain.VerdictParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** What gets judged: an ingredient list from the food database, or a label photo. */
sealed interface HalalInput {
    data class Ingredients(val product: Product) : HalalInput
    data class Photo(val jpegBase64: String) : HalalInput
}

sealed interface HalalState {
    data object Idle : HalalState
    data class Working(val message: Int) : HalalState
    data class Problem(val message: Int) : HalalState
    /** Product found but there is no key yet: show what we have. */
    data class NeedsKey(val input: HalalInput) : HalalState
    data class Done(val result: HalalResult, val product: Product?) : HalalState
}

data class HalalActions(
    val scanBarcode: () -> Unit,
    val enterBarcode: (String) -> Unit,
    val takePhoto: () -> Unit,
    val pickImage: () -> Unit,
    val chooseMadhhab: () -> Unit,
    val setUpKey: () -> Unit,
    val reset: () -> Unit,
    val evaluate: (HalalInput) -> Unit,
)

fun llmErrorMessage(error: LlmError): Int = when (error) {
    LlmError.NO_KEY -> R.string.llm_no_key
    LlmError.BAD_KEY -> R.string.llm_bad_key
    LlmError.RATE_LIMIT -> R.string.llm_rate_limit
    LlmError.NO_NETWORK -> R.string.llm_no_network
    LlmError.BAD_MODEL -> R.string.llm_bad_model
    LlmError.NO_IMAGES -> R.string.llm_no_images
    LlmError.SERVER -> R.string.llm_server
    LlmError.BAD_URL -> R.string.llm_bad_url
    LlmError.OTHER -> R.string.llm_other
}

@Composable
fun HalalScreen(
    prefs: PrayerPrefs,
    settings: PrayerSettings,
    secrets: SecretStore,
    onSetUpKey: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = currentLocale()
    val scope = rememberCoroutineScope()
    val llm = remember { LlmClient() }
    val foods = remember { FoodDatabase() }
    var state by remember { mutableStateOf<HalalState>(HalalState.Idle) }
    var scanning by rememberSaveable { mutableStateOf(false) }
    var showMadhhab by remember { mutableStateOf(false) }
    var awaitingConsent by remember { mutableStateOf<HalalInput?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val slot = SecretStore.slot(settings)
    val hasKey = slot != null && secrets.has(slot)

    fun evaluate(input: HalalInput) {
        val base = settings.llmBaseUrl
        val key = slot?.let { secrets.get(it) }
        if (base == null || key == null) {
            state = HalalState.NeedsKey(input)
            return
        }
        if (!prefs.hasConsent(UrlPolicy.host(base))) {
            awaitingConsent = input
            return
        }
        job?.cancel()
        state = HalalState.Working(R.string.halal_thinking)
        job = scope.launch {
            val system = HalalPrompt.system(settings.madhhab, locale)
            val reply = when (input) {
                is HalalInput.Ingredients -> llm.chat(
                    base, key, settings.llmModel, system,
                    HalalPrompt.userText(input.product.name, input.product.ingredients),
                )
                is HalalInput.Photo -> llm.chat(base, key, settings.llmModel, system, HalalPrompt.PHOTO_TEXT, input.jpegBase64)
            }
            state = when (reply) {
                is LlmReply.Ok -> HalalState.Done(VerdictParser.parse(reply.text), (input as? HalalInput.Ingredients)?.product)
                is LlmReply.Failed -> HalalState.Problem(llmErrorMessage(reply.error))
            }
        }
    }

    fun lookUp(code: String) {
        job?.cancel()
        state = HalalState.Working(R.string.halal_looking_up)
        job = scope.launch {
            when (val found = foods.lookup(code.trim(), locale.language)) {
                is ProductLookup.Found ->
                    if (found.product.ingredients.isBlank()) state = HalalState.Problem(R.string.halal_no_ingredients)
                    else evaluate(HalalInput.Ingredients(found.product))
                ProductLookup.NotFound -> state = HalalState.Problem(R.string.halal_not_found)
                ProductLookup.NoNetwork -> state = HalalState.Problem(R.string.llm_no_network)
            }
        }
    }

    fun judgeImage(uri: Uri, temporary: File?) {
        job?.cancel()
        state = HalalState.Working(R.string.halal_reading_photo)
        job = scope.launch {
            val encoded = withContext(Dispatchers.IO) { LabelImage.encode(context, uri).also { temporary?.delete() } }
            if (encoded == null) state = HalalState.Problem(R.string.halal_photo_failed)
            else evaluate(HalalInput.Photo(encoded))
        }
    }

    val photoFile = remember { File(context.cacheDir, "label_photos/label.jpg") }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) {
            judgeImage(FileProvider.getUriForFile(context, context.packageName + ".fileprovider", photoFile), photoFile)
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) judgeImage(uri, null)
    }

    fun openCamera() {
        photoFile.parentFile?.mkdirs()
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", photoFile)
        runCatching { takePicture.launch(uri) }.onFailure { state = HalalState.Problem(R.string.halal_no_camera) }
    }

    var cameraPurpose by rememberSaveable { mutableStateOf("") }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        when {
            !granted -> state = HalalState.Problem(R.string.halal_camera_denied)
            cameraPurpose == "scan" -> scanning = true
            else -> openCamera()
        }
    }

    fun withCamera(purpose: String) {
        cameraPurpose = purpose
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            if (purpose == "scan") scanning = true else openCamera()
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    val actions = HalalActions(
        scanBarcode = { withCamera("scan") },
        enterBarcode = { lookUp(it) },
        takePhoto = { withCamera("photo") },
        pickImage = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        chooseMadhhab = { showMadhhab = true },
        setUpKey = onSetUpKey,
        reset = {
            job?.cancel()
            state = HalalState.Idle
        },
        evaluate = { evaluate(it) },
    )

    if (scanning) {
        BackHandler { scanning = false }
        Page(title = stringResource(R.string.halal_scan_barcode), modifier = modifier, onBack = { scanning = false }) {
            Text(
                stringResource(R.string.halal_scan_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = KolayThemeTokens.colors.ink2,
            )
            Box(Modifier.fillMaxWidth().height(420.dp).clip(RoundedCornerShape(24.dp))) {
                BarcodeCamera(
                    onCode = { code ->
                        scanning = false
                        lookUp(code)
                    },
                    onError = {
                        scanning = false
                        state = HalalState.Problem(R.string.halal_no_camera)
                    },
                )
            }
        }
    } else {
        HalalContent(state, settings.madhhab, hasKey, actions, modifier)
    }

    if (showMadhhab) {
        MadhhabSheet(settings.madhhab, onDismiss = { showMadhhab = false }) { choice ->
            prefs.update { it.copy(madhhab = choice) }
            showMadhhab = false
            // An old verdict belongs to the old school.
            state = HalalState.Idle
        }
    }

    val pending = awaitingConsent
    if (pending != null) {
        val host = UrlPolicy.host(settings.llmBaseUrl.orEmpty())
        KolayBottomSheet(onDismiss = { awaitingConsent = null; state = HalalState.Idle }) {
            KolaySheetContent(
                title = stringResource(R.string.consent_title),
                body = stringResource(R.string.consent_body, host),
                confirmLabel = stringResource(R.string.consent_accept),
                dismissLabel = stringResource(R.string.action_cancel),
                icon = KolayIcons.Lock,
                onConfirm = {
                    prefs.giveConsent(host)
                    awaitingConsent = null
                    evaluate(pending)
                },
                onDismiss = {
                    awaitingConsent = null
                    state = HalalState.Idle
                },
            )
        }
    }
}

@Composable
fun MadhhabSheet(selected: Madhhab, onDismiss: () -> Unit, onSelect: (Madhhab) -> Unit) {
    ChoiceSheet(stringResource(R.string.madhhab_title), onDismiss) {
        Madhhab.entries.forEach { m ->
            ChoiceRow(stringResource(madhhabName(m)), m == selected, { onSelect(m) })
        }
    }
}

@Composable
fun HalalContent(
    state: HalalState,
    madhhab: Madhhab,
    hasKey: Boolean,
    actions: HalalActions,
    modifier: Modifier = Modifier,
) {
    val k = KolayThemeTokens.colors
    var barcode by rememberSaveable { mutableStateOf("") }

    Page(title = stringResource(R.string.halal_title), modifier = modifier) {
        // Always visible, whatever the state.
        Notice(stringResource(R.string.halal_not_fatwa), icon = KolayIcons.Warning, warning = true)

        KolayListRow(
            title = stringResource(R.string.madhhab_title),
            subtitle = stringResource(madhhabName(madhhab)),
            leadingIcon = KolayIcons.Book,
            trailing = { KolayIcon(KolayIcons.Forward, contentDescription = null, size = 18.dp, tint = k.ink3) },
            onClick = actions.chooseMadhhab,
        )

        if (!hasKey) {
            KolayCard {
                Text(stringResource(R.string.halal_setup_title), style = MaterialTheme.typography.titleLarge, color = k.ink)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.halal_setup_body), style = MaterialTheme.typography.bodyLarge, color = k.ink2)
                Spacer(Modifier.height(12.dp))
                KolayPrimaryButton(
                    text = stringResource(R.string.halal_setup_action),
                    icon = KolayIcons.Key,
                    onClick = actions.setUpKey,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        when (state) {
            HalalState.Idle -> {
                val scanLabel = stringResource(R.string.halal_scan_barcode)
                if (hasKey) {
                    KolayPrimaryButton(scanLabel, actions.scanBarcode, Modifier.fillMaxWidth(), icon = KolayIcons.Barcode)
                } else {
                    KolayTonalButton(scanLabel, actions.scanBarcode, Modifier.fillMaxWidth(), icon = KolayIcons.Barcode)
                }
                KolayTonalButton(stringResource(R.string.halal_take_photo), actions.takePhoto, Modifier.fillMaxWidth(), icon = KolayIcons.Camera)
                KolayTonalButton(stringResource(R.string.halal_pick_image), actions.pickImage, Modifier.fillMaxWidth(), icon = KolayIcons.Gallery)
                KolayTextField(
                    value = barcode,
                    onValueChange = { v -> barcode = v.filter { it.isDigit() }.take(14) },
                    label = stringResource(R.string.halal_type_barcode),
                    placeholder = "4000000000000",
                )
                if (OpenFoodFacts.isBarcode(barcode)) {
                    KolayTonalButton(stringResource(R.string.halal_check), { actions.enterBarcode(barcode) }, Modifier.fillMaxWidth())
                }
            }
            is HalalState.Working -> {
                KolayCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        CircularProgressIndicator(color = k.primary)
                        Text(stringResource(state.message), style = MaterialTheme.typography.bodyLarge, color = k.ink)
                    }
                }
                KolayTonalButton(stringResource(R.string.action_cancel), actions.reset, Modifier.fillMaxWidth())
            }
            is HalalState.Problem -> {
                Notice(stringResource(state.message), icon = KolayIcons.Warning, warning = true)
                KolayTonalButton(stringResource(R.string.halal_take_photo), actions.takePhoto, Modifier.fillMaxWidth(), icon = KolayIcons.Camera)
                KolayTonalButton(stringResource(R.string.halal_again), actions.reset, Modifier.fillMaxWidth(), icon = KolayIcons.Refresh)
            }
            is HalalState.NeedsKey -> {
                (state.input as? HalalInput.Ingredients)?.let { ProductCard(it.product) }
                if (hasKey) {
                    KolayPrimaryButton(stringResource(R.string.halal_check), { actions.evaluate(state.input) }, Modifier.fillMaxWidth())
                }
                KolayTonalButton(stringResource(R.string.halal_again), actions.reset, Modifier.fillMaxWidth(), icon = KolayIcons.Refresh)
            }
            is HalalState.Done -> {
                ResultCard(state.result, madhhab)
                state.product?.let { ProductCard(it) }
                KolayPrimaryButton(stringResource(R.string.halal_again), actions.reset, Modifier.fillMaxWidth(), icon = KolayIcons.Refresh)
            }
        }
        Text(stringResource(R.string.halal_off_credit), style = MaterialTheme.typography.bodySmall, color = k.ink3)
    }
}

@Composable
private fun ResultCard(result: HalalResult, madhhab: Madhhab) {
    val k = KolayThemeTokens.colors
    val (label, color, icon) = when (result.verdict) {
        Verdict.HALAL -> Triple(R.string.verdict_halal, k.ok, KolayIcons.Check)
        Verdict.HARAM -> Triple(R.string.verdict_haram, k.danger, KolayIcons.Close)
        Verdict.DOUBTFUL -> Triple(R.string.verdict_doubtful, k.warn, KolayIcons.Warning)
        Verdict.UNKNOWN -> Triple(R.string.verdict_unknown, k.ink2, KolayIcons.Info)
    }
    KolayCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(color.copy(alpha = 0.14f))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            KolayIcon(icon, contentDescription = null, size = 28.dp, tint = color)
            Column {
                Text(stringResource(label), style = MaterialTheme.typography.headlineSmall, color = color)
                Text(stringResource(madhhabName(madhhab)), style = MaterialTheme.typography.bodySmall, color = k.ink2)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            if (result.parsed) result.summary else stringResource(R.string.verdict_unreadable),
            style = MaterialTheme.typography.bodyLarge,
            color = k.ink,
        )
        result.flagged.forEach { item ->
            Spacer(Modifier.height(10.dp))
            Text(item.ingredient, style = MaterialTheme.typography.labelLarge, color = k.ink)
            if (item.reason.isNotBlank()) Text(item.reason, style = MaterialTheme.typography.bodyMedium, color = k.ink2)
        }
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.halal_ai_may_err), style = MaterialTheme.typography.bodySmall, color = k.ink3)
    }
}

@Composable
private fun ProductCard(product: Product) {
    val k = KolayThemeTokens.colors
    KolayCard {
        if (product.name.isNotBlank()) {
            Text(product.name, style = MaterialTheme.typography.titleMedium, color = k.ink)
            Spacer(Modifier.height(6.dp))
        }
        Text(stringResource(R.string.halal_ingredients), style = MaterialTheme.typography.labelMedium, color = k.ink3)
        Text(product.ingredients, style = MaterialTheme.typography.bodyMedium, color = k.ink2)
    }
}
