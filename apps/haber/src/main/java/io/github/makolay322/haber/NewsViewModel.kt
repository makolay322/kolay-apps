package io.github.makolay322.haber

import android.app.Application
import android.net.ConnectivityManager
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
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

    init {
        viewModelScope.launch(Dispatchers.IO) {
            news.seed()
            val network = app.getSystemService(ConnectivityManager::class.java)
            var previous = emptySet<String>()
            sources.map { feeds -> feeds.filter { it.enabled }.map { it.url }.toSet() }
                .distinctUntilChanged().collect { enabled ->
                    if (enabled.any { it !in previous } && network.activeNetwork != null) {
                        news.refresh.refreshing.first { !it }
                        news.refresh.run(staleOnly = true)
                    }
                    previous = enabled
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

    fun refresh() { viewModelScope.launch { news.refresh.run() } }
    fun select(source: Source, enabled: Boolean) { viewModelScope.launch { dao.select(source.url, enabled) } }
    fun selectGroup(category: String, enabled: Boolean) {
        viewModelScope.launch { dao.selectGroup(category, enabled) }
    }
    fun favorite(id: Long) { viewModelScope.launch { dao.favorite(id) } }
    fun read(ids: LongArray, seen: Boolean) {
        viewModelScope.launch { ids.toList().chunked(900).forEach { dao.readGroup(it, seen) } }
    }
}
