package io.github.makolay322.hub

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.makolay322.core.update.RemoteInstaller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

data class HubRow(
    val app: CatalogApp,
    val installedName: String?,
    val installedCode: Long?,
    val isSelf: Boolean,
) {
    val status: AppStatus get() = Catalog.status(installedCode, app.versionCode)
    val compatible: Boolean get() = Build.VERSION.SDK_INT >= app.minSdk
}

data class HubUiState(
    val loading: Boolean = true,
    val error: String? = null,
    /** The last catalog fetch failed for lack of a network connection (not a server or format error). */
    val offline: Boolean = false,
    val rows: List<HubRow> = emptyList(),
    val confirm: HubRow? = null,
    val workingPackage: String? = null,
    val message: String? = null,
    val autoUpdate: Boolean = true,
)

/** No route to the catalog host at all, as opposed to an HTTP, TLS or parse failure. */
internal fun isOffline(e: Throwable): Boolean =
    e is UnknownHostException || e is SocketException || e is SocketTimeoutException

class HubViewModel(application: Application) : AndroidViewModel(application) {
    private val _state = MutableStateFlow(HubUiState())
    val state: StateFlow<HubUiState> = _state.asStateFlow()

    private val context = application.applicationContext
    private val queue = (application as HubApplication).queue
    private var catalog = DailyUpdates.cached(context).orEmpty()
    private var loading: Job? = null

    init {
        DailyUpdates.schedule(context)
        _state.update { it.copy(autoUpdate = DailyUpdates.enabled(context)) }
        viewModelScope.launch {
            queue.state.collect { status ->
                _state.update { it.copy(workingPackage = status.current, message = status.message) }
                rebuild()
            }
        }
    }

    fun refresh() = load(force = true)

    fun resume() {
        rebuild()
        load(force = false)
    }

    private fun load(force: Boolean) {
        if (loading?.isActive == true) return
        _state.update { it.copy(loading = true, error = null, offline = false) }
        loading = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { DailyUpdates.check(context, force) } }
            result.onSuccess { catalog = it }
            val failure = result.exceptionOrNull()
            val error = failure?.let { it.message ?: it.javaClass.simpleName }
            _state.update { it.copy(loading = false, error = error, offline = failure != null && isOffline(failure)) }
            rebuild()
        }
    }

    fun requestInstall(row: HubRow) = _state.update { it.copy(confirm = row) }

    fun dismissConfirm() = _state.update { it.copy(confirm = null) }

    fun consumeMessage() = queue.consumeMessage()

    fun confirmInstall() {
        val row = _state.value.confirm ?: return
        dismissConfirm()
        queue.begin(listOf(row.app), updateOnly = row.installedCode != null)
    }

    fun setAutoUpdate(enabled: Boolean) {
        DailyUpdates.setEnabled(context, enabled)
        _state.update { it.copy(autoUpdate = enabled) }
        if (enabled) load(force = false)
    }

    private fun rebuild() {
        val rows = catalog.map { app ->
            HubRow(
                app = app,
                installedName = RemoteInstaller.installedVersionName(context, app.packageName),
                installedCode = RemoteInstaller.installedVersionCode(context, app.packageName),
                isSelf = app.packageName == context.packageName,
            )
        }.sortedWith(compareByDescending<HubRow> { it.isSelf }.thenBy { it.app.name.lowercase() })
        _state.update { it.copy(rows = rows) }
    }
}
