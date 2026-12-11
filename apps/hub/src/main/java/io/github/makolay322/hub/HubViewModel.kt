package io.github.makolay322.hub

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.makolay322.core.update.AppUpdater
import io.github.makolay322.core.update.RemoteInstaller
import io.github.makolay322.core.update.RemoteTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HubRow(
    val app: CatalogApp,
    val installedName: String?,
    val installedCode: Long?,
    val isSelf: Boolean,
) {
    val status: AppStatus get() = Catalog.status(installedCode, app.versionCode)
    val compatible: Boolean get() = Build.VERSION.SDK_INT >= app.minSdk
}

sealed interface HubMessage {
    data object HandedOff : HubMessage
    data object UpToDate : HubMessage
    data class Error(val detail: String) : HubMessage
}

data class HubUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val rows: List<HubRow> = emptyList(),
    val confirm: HubRow? = null,
    val workingPackage: String? = null,
    val message: HubMessage? = null,
)

class HubViewModel(application: Application) : AndroidViewModel(application) {
    private val _state = MutableStateFlow(HubUiState())
    val state: StateFlow<HubUiState> = _state.asStateFlow()

    private var catalog: List<CatalogApp> = emptyList()
    private var offeredSelfUpdate = false
    private val prefs = application.getSharedPreferences("hub_catalog", 0)

    init {
        prefs.getString("raw", null)?.let { cached ->
            runCatching { Catalog.parse(cached) }.onSuccess { catalog = it.apps; rebuild(loading = true) }
        }
        refresh()
    }

    fun refresh() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = String(AppUpdater.fetch(CATALOG_URL, "kolay-hub", 512 shl 10), Charsets.UTF_8)
                    val parsed = Catalog.parse(raw)
                    prefs.edit().putString("raw", raw).apply()
                    parsed
                }
            }
            result.onSuccess {
                catalog = it.apps
                rebuild(loading = false)
                offerSelfUpdateOnce()
            }.onFailure { e ->
                val detail = e.message?.takeIf { m -> m.isNotBlank() } ?: e.javaClass.simpleName
                rebuild(loading = false, error = if (catalog.isEmpty()) detail else null)
            }
        }
    }

    /** Re-reads installed versions (call from onResume, e.g. after the system installer finishes). */
    fun refreshInstalled() = rebuild(loading = _state.value.loading, error = _state.value.error)

    fun requestInstall(row: HubRow) = _state.update { it.copy(confirm = row, message = null) }

    fun dismissConfirm() = _state.update { it.copy(confirm = null) }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    fun confirmInstall() {
        val row = _state.value.confirm ?: return
        val app = row.app
        _state.update { it.copy(confirm = null, workingPackage = app.packageName, message = null) }
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val target = RemoteTarget(
                        packageName = app.packageName,
                        label = app.name,
                        repoBase = app.repoBase,
                        manifestUrl = app.manifestUrl,
                        publicKeyB64 = app.pubkey,
                    )
                    val prepared = RemoteInstaller.prepare(ctx, target)
                    if (prepared != null) RemoteInstaller.commit(ctx, prepared)
                    prepared != null
                }
            }
            _state.update {
                it.copy(
                    workingPackage = null,
                    message = outcome.fold(
                        onSuccess = { started -> if (started) HubMessage.HandedOff else HubMessage.UpToDate },
                        onFailure = { e -> HubMessage.Error(e.message?.takeIf { m -> m.isNotBlank() } ?: e.javaClass.simpleName) },
                    ),
                )
            }
            rebuild(loading = false)
        }
    }

    private fun offerSelfUpdateOnce() {
        if (offeredSelfUpdate) return
        val self = _state.value.rows.firstOrNull { it.isSelf && it.status == AppStatus.UPDATE_AVAILABLE } ?: return
        offeredSelfUpdate = true
        _state.update { it.copy(confirm = self) }
    }

    private fun rebuild(loading: Boolean, error: String? = null) {
        val ctx = getApplication<Application>()
        val rows = catalog.map { app ->
            HubRow(
                app = app,
                installedName = RemoteInstaller.installedVersionName(ctx, app.packageName),
                installedCode = RemoteInstaller.installedVersionCode(ctx, app.packageName),
                isSelf = app.packageName == ctx.packageName,
            )
        }.sortedWith(compareByDescending<HubRow> { it.isSelf }.thenBy { it.app.name.lowercase() })
        _state.update { it.copy(loading = loading, error = error, rows = rows) }
    }
}
