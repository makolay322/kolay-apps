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
        Filters(options.getString("category", "").orEmpty(), options.getBoolean("unread", false))
    )
    val headlines = filters.flatMapLatest { filter ->
        dao.headlines(filter.favorites, filter.category, filter.unread, searchable(filter.query.trim()))
            .map { rows -> filter.favorites to rows }
    }.conflate().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            news.seed()
            if (app.getSystemService(ConnectivityManager::class.java).activeNetwork != null) {
                news.refresh.run(staleOnly = true)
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
    fun favorite(id: Long) { viewModelScope.launch { dao.favorite(id) } }
    fun read(id: Long, seen: Boolean) { viewModelScope.launch { dao.read(id, seen) } }
}
