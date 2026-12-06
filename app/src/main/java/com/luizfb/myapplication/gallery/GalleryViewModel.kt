package com.luizfb.myapplication.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luizfb.myapplication.AppContainer
import com.luizfb.myapplication.network.ConnectionResult
import com.luizfb.myapplication.network.MediaItem
import com.luizfb.myapplication.network.MediaListResult
import com.luizfb.myapplication.network.MediaType
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class GalleryFilter(val type: MediaType?) {
    ALL(null),
    IMAGES(MediaType.IMAGE),
    VIDEOS(MediaType.VIDEO),
}

/** Por que a galeria não conseguiu carregar. A UI traduz cada caso. */
sealed interface GalleryError {
    data object InvalidAddress : GalleryError
    data object Unauthorized : GalleryError
    data object Unreachable : GalleryError
    data object StorageUnavailable : GalleryError
    data object MalformedResponse : GalleryError
    data class Http(val code: Int) : GalleryError
}

data class GalleryUiState(
    /** `null` enquanto as configurações ainda não foram lidas. */
    val config: ServerConfig? = null,
    val filter: GalleryFilter = GalleryFilter.ALL,
    val items: List<MediaItem> = emptyList(),
    val total: Int = 0,
    /** Primeira página carregando (tela inteira). */
    val loading: Boolean = false,
    /** Puxar para atualizar em andamento. */
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val endReached: Boolean = false,
    /** Erro ao carregar a primeira página (tela inteira). */
    val error: GalleryError? = null,
    /** Erro ao carregar as páginas seguintes (rodapé com "tentar de novo"). */
    val loadMoreError: GalleryError? = null,
) {
    val notConfigured: Boolean get() = config != null && !config.isConfigured
    val sections: List<GallerySection> by lazy { GallerySections.group(items) }
}

class GalleryViewModel(
    private val source: MediaSource,
    private val pageSize: Int = PAGE_SIZE,
) : ViewModel() {

    private val _state = MutableStateFlow(GalleryUiState())
    val uiState: StateFlow<GalleryUiState> = _state.asStateFlow()

    private var job: Job? = null

    init {
        viewModelScope.launch {
            // Cada mudança de endereço/token nas configurações recarrega a galeria.
            source.config.collect { config ->
                _state.update { GalleryUiState(config = config, filter = it.filter) }
                if (config.isConfigured) loadFirstPage(refreshing = false)
            }
        }
    }

    fun setFilter(filter: GalleryFilter) {
        val current = _state.value
        if (filter == current.filter) return
        _state.value = GalleryUiState(config = current.config, filter = filter)
        if (current.config?.isConfigured == true) loadFirstPage(refreshing = false)
    }

    /** Recarrega do início (puxar para atualizar ou "tentar de novo"). */
    fun refresh() {
        if (_state.value.config?.isConfigured != true) return
        loadFirstPage(refreshing = _state.value.items.isNotEmpty())
    }

    /** Pede a próxima página; ignorado se já está carregando ou se acabou. */
    fun loadMore() {
        val s = _state.value
        val config = s.config ?: return
        if (!config.isConfigured || s.loading || s.refreshing || s.loadingMore ||
            s.endReached || s.error != null || s.items.isEmpty()
        ) return

        _state.update { it.copy(loadingMore = true, loadMoreError = null) }
        job = viewModelScope.launch {
            when (val result = source.page(config, s.items.size, pageSize, s.filter.type)) {
                is MediaListResult.Success -> _state.update { current ->
                    // Uploads novos deslocam o offset: evita repetir itens já exibidos.
                    val known = current.items.mapTo(HashSet()) { it.filename }
                    val merged = current.items + result.page.items.filterNot { it.filename in known }
                    current.copy(
                        items = merged,
                        total = result.page.total,
                        loadingMore = false,
                        endReached = result.page.items.isEmpty() || merged.size >= result.page.total,
                    )
                }
                else -> _state.update { it.copy(loadingMore = false, loadMoreError = result.toError()) }
            }
        }
    }

    private fun loadFirstPage(refreshing: Boolean) {
        val config = _state.value.config ?: return
        val filter = _state.value.filter
        job?.cancel()
        _state.update {
            it.copy(
                loading = !refreshing,
                refreshing = refreshing,
                loadingMore = false,
                error = null,
                loadMoreError = null,
            )
        }
        job = viewModelScope.launch {
            when (val result = source.page(config, 0, pageSize, filter.type)) {
                is MediaListResult.Success -> _state.update {
                    it.copy(
                        items = result.page.items,
                        total = result.page.total,
                        loading = false,
                        refreshing = false,
                        endReached = !result.page.hasMore,
                    )
                }
                else -> _state.update {
                    // Falha ao atualizar com itens na tela: mantém os itens e mostra o erro no rodapé.
                    if (refreshing) {
                        it.copy(refreshing = false, loadMoreError = result.toError())
                    } else {
                        it.copy(loading = false, items = emptyList(), total = 0, error = result.toError())
                    }
                }
            }
        }
    }

    private fun MediaListResult.toError(): GalleryError = when (this) {
        MediaListResult.MalformedResponse -> GalleryError.MalformedResponse
        is MediaListResult.Failure -> when (val r = reason) {
            ConnectionResult.Unauthorized -> GalleryError.Unauthorized
            ConnectionResult.StorageUnavailable -> GalleryError.StorageUnavailable
            ConnectionResult.Unreachable -> GalleryError.Unreachable
            ConnectionResult.EmptyAddress, ConnectionResult.InvalidAddress -> GalleryError.InvalidAddress
            is ConnectionResult.HttpError -> GalleryError.Http(r.httpCode)
            is ConnectionResult.Success -> GalleryError.MalformedResponse
        }
        is MediaListResult.Success -> GalleryError.MalformedResponse
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(GalleryViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return GalleryViewModel(RemoteMediaSource(container.serverPreferences)) as T
        }
    }

    companion object {
        const val PAGE_SIZE = 60
    }
}
