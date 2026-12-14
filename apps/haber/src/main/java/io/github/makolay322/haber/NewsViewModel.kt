package io.github.makolay322.haber

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.widget.Toast
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

internal data class Filters(
    val category: String = "",
    val unread: Boolean = false,
    val query: String = "",
    val favorites: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class NewsViewModel(app: Application) : AndroidViewModel(app) {
    val news = (app as HaberApplication).news
    private val dao = news.dao
    private val options = news.options
    val sources = dao.sources().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val filters = MutableStateFlow(
        Filters(
            options.getString("category", "").orEmpty().let { if (it == "Türkiye") "Gündem" else it },
            options.getBoolean("unread", false),
        )
    )
    val headlines = filters.flatMapLatest { filter ->
        dao.headlines(filter.favorites, filter.category, false, searchable(filter.query.trim()))
            .conflate()
            .map { rows ->
                val groups = if (filter.favorites) {
                    rows.map { StoryGroup(it, listOf(it)) }
                } else {
                    val limit = if (filter.query.isBlank()) SOURCE_LIMIT else Int.MAX_VALUE
                    rank(cluster(rows), System.currentTimeMillis(), limit)
                }
                filter.favorites to groups.filterNot { filter.unread && it.seen }
            }.flowOn(Dispatchers.Default)
    }.conflate().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    suspend fun refreshWhileVisible() = withContext(Dispatchers.IO) {
        news.seed()
        val connected = callbackFlow<Network?> {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    trySend(network.takeIf { caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) })
                }
                override fun onLost(network: Network) { trySend(null) }
            }
            news.network.registerDefaultNetworkCallback(callback)
            awaitClose { news.network.unregisterNetworkCallback(callback) }
        }.distinctUntilChanged()
        connected.collectLatest { network ->
            if (network == null) return@collectLatest
            var previous = emptySet<String>()
            dao.sources().map { feeds -> feeds.filter { it.enabled }.map { it.url }.toSet() }
                .distinctUntilChanged().collect { urls ->
                    if (urls.any { it !in previous }) news.refresh.run(staleOnly = true)
                    previous = urls
                }
        }
    }

    fun filter(value: Filters) {
        if (value.category != filters.value.category || value.unread != filters.value.unread) {
            options.edit {
                putString("category", value.category)
                putBoolean("unread", value.unread)
            }
        }
        filters.value = value
    }

    fun refresh() {
        if (news.online()) viewModelScope.launch { news.refresh.run() }
        else Toast.makeText(getApplication(), R.string.offline, Toast.LENGTH_SHORT).show()
    }
    fun select(source: Source, enabled: Boolean) { viewModelScope.launch { dao.select(source.url, enabled) } }
    fun selectGroup(category: String, enabled: Boolean) {
        viewModelScope.launch { dao.selectGroup(category, enabled) }
    }
    fun favorite(ids: LongArray) { viewModelScope.launch { dao.toggleSaved(ids.toList()) } }
    fun read(ids: LongArray, seen: Boolean) {
        viewModelScope.launch { ids.toList().chunked(900).forEach { dao.readGroup(it, seen) } }
    }
}
