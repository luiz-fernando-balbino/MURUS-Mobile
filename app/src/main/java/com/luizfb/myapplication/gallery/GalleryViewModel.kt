package com.luizfb.myapplication.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luizfb.myapplication.AppContainer
import com.luizfb.myapplication.backup.BackupState
import com.luizfb.myapplication.network.ConnectionResult
import com.luizfb.myapplication.network.DeleteResult
import com.luizfb.myapplication.network.MediaItem
import com.luizfb.myapplication.network.MediaListResult
import com.luizfb.myapplication.network.MediaType
import com.luizfb.myapplication.network.UploadFailure
import com.luizfb.myapplication.network.UploadResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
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
    /** `filename` dos itens marcados para apagar (modo de seleção). */
    val selected: Set<String> = emptySet(),
) {
    val notConfigured: Boolean get() = config != null && !config.isConfigured
    val sections: List<GallerySection> by lazy { GallerySections.group(items) }
}

/** Andamento do envio manual de arquivos. `null` no estado da tela = nenhum envio ativo ou pendente de leitura. */
data class UploadUiState(
    val running: Boolean = false,
    val total: Int = 0,
    /** Enviados com sucesso. */
    val uploaded: Int = 0,
    val failed: Int = 0,
    /** Fração do arquivo atual, de 0f a 1f; -1f quando o tamanho é desconhecido. */
    val currentProgress: Float = 0f,
    /** Primeiro motivo de falha, para explicar o resumo final. */
    val firstFailure: UploadFailure? = null,
    /** O envio terminou (ou foi cancelado) e o resumo ainda não foi dispensado. */
    val finished: Boolean = false,
) {
    /** Posição (1-based) do arquivo em andamento. */
    val currentIndex: Int get() = (uploaded + failed + 1).coerceAtMost(total)
}

/** Andamento da exclusão de mídias do servidor. */
data class DeleteUiState(
    val running: Boolean = false,
    val total: Int = 0,
    val deleted: Int = 0,
    val failed: Int = 0,
    val firstFailure: GalleryError? = null,
) {
    /** Posição (1-based) do item em andamento. */
    val currentIndex: Int get() = (deleted + failed + 1).coerceAtMost(total)
}

class GalleryViewModel(
    private val source: MediaSource,
    private val pageSize: Int = PAGE_SIZE,
    private val uploader: MediaUploader? = null,
    private val remover: MediaRemover? = null,
    backupState: Flow<BackupState> = flowOf(BackupState()),
) : ViewModel() {

    private val _state = MutableStateFlow(GalleryUiState())
    val uiState: StateFlow<GalleryUiState> = _state.asStateFlow()

    private val _upload = MutableStateFlow<UploadUiState?>(null)
    val uploadState: StateFlow<UploadUiState?> = _upload.asStateFlow()

    /** Status ao vivo do backup automático, mostrado no topo da galeria. */
    val backupState: StateFlow<BackupState> =
        backupState.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BackupState())

    /** `null` = sem exclusão em andamento nem falha para mostrar. */
    private val _delete = MutableStateFlow<DeleteUiState?>(null)
    val deleteState: StateFlow<DeleteUiState?> = _delete.asStateFlow()

    private var job: Job? = null
    private var uploadJob: Job? = null
    private var deleteJob: Job? = null

    /** Marca/desmarca um item (toque longo ou toque durante a seleção). */
    fun toggleSelection(filename: String) {
        _state.update { current ->
            if (current.items.none { it.filename == filename }) return@update current
            val selected = if (filename in current.selected) current.selected - filename else current.selected + filename
            current.copy(selected = selected)
        }
    }

    fun clearSelection() {
        _state.update { if (it.selected.isEmpty()) it else it.copy(selected = emptySet()) }
    }

    /** Apaga os itens marcados. A tela confirma com o usuário antes de chamar. */
    fun deleteSelected() = delete(_state.value.selected.toList())

    /**
     * Apaga mídias do servidor (definitivo), uma de cada vez. Os apagados somem
     * da tela na hora. Falhas gerais (token, rede, disco) interrompem o lote; os
     * itens que não foram apagados continuam na tela e marcados, para tentar de novo.
     */
    fun delete(filenames: List<String>) {
        val remover = remover ?: return
        val config = _state.value.config ?: return
        if (filenames.isEmpty() || !config.isConfigured || _delete.value?.running == true) return

        val targets = _state.value.items.filter { it.filename in filenames }
        if (targets.isEmpty()) return

        _delete.value = DeleteUiState(running = true, total = targets.size)
        deleteJob = viewModelScope.launch {
            val notDeleted = LinkedHashSet<String>()
            try {
                for ((index, item) in targets.withIndex()) {
                    when (val result = remover.delete(config, item)) {
                        DeleteResult.Success -> {
                            _delete.update { it?.copy(deleted = it.deleted + 1) }
                            _state.update { current ->
                                current.copy(
                                    items = current.items.filterNot { it.filename == item.filename },
                                    total = (current.total - 1).coerceAtLeast(0),
                                    selected = current.selected - item.filename,
                                )
                            }
                        }
                        is DeleteResult.Failure -> {
                            val error = result.reason.toGalleryError()
                            _delete.update { it?.copy(failed = it.failed + 1, firstFailure = it.firstFailure ?: error) }
                            notDeleted += item.filename
                            if (error.stopsBatch) {
                                // O que ficou sem tentar também não foi apagado.
                                targets.drop(index + 1).forEach { notDeleted += it.filename }
                                break
                            }
                        }
                    }
                }
            } finally {
                // Fica marcado só o que não foi apagado (também ao cancelar).
                _state.update { it.copy(selected = it.selected.intersect(notDeleted)) }
                val summary = _delete.value
                // Tudo certo: os itens sumindo da tela já dizem isso, sem banner.
                _delete.value = if (summary != null && summary.failed == 0) null else summary?.copy(running = false)
            }
        }
    }

    /** Fecha o aviso de falha da exclusão. */
    fun dismissDelete() {
        if (_delete.value?.running != true) _delete.value = null
    }

    /**
     * Envia os arquivos escolhidos, um de cada vez (poupa banda e memória).
     * Falhas de conexão/autenticação interrompem o lote; falhas de um arquivo
     * (formato, tamanho…) só o pulam. Ao final, recarrega a galeria.
     */
    fun upload(uris: List<String>) {
        val uploader = uploader ?: return
        val config = _state.value.config ?: return
        if (uris.isEmpty() || !config.isConfigured || _upload.value?.running == true) return

        _upload.value = UploadUiState(running = true, total = uris.size)
        uploadJob = viewModelScope.launch {
            try {
                for (uri in uris) {
                    _upload.update { it?.copy(currentProgress = 0f) }
                    val result = uploader.upload(config, uri) { fraction ->
                        _upload.update { it?.copy(currentProgress = fraction) }
                    }
                    when (result) {
                        UploadResult.Success -> _upload.update { it?.copy(uploaded = it.uploaded + 1) }
                        is UploadResult.Failure -> {
                            _upload.update {
                                it?.copy(failed = it.failed + 1, firstFailure = it.firstFailure ?: result.reason)
                            }
                            if (result.reason.stopsBatch) break
                        }
                    }
                }
            } finally {
                // Também roda ao cancelar: mostra o resumo do que já foi enviado.
                _upload.update { it?.copy(running = false, finished = true) }
                if ((_upload.value?.uploaded ?: 0) > 0) refresh()
            }
        }
    }

    /** Interrompe o envio em andamento (o arquivo atual é abandonado). */
    fun cancelUpload() {
        uploadJob?.cancel()
    }

    /** Fecha o resumo do envio. */
    fun dismissUpload() {
        if (_upload.value?.running != true) _upload.value = null
    }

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

    /** Falhas que valem para o lote todo: não adianta tentar os próximos arquivos. */
    private val UploadFailure.stopsBatch: Boolean
        get() = when (this) {
            UploadFailure.Unauthorized, UploadFailure.InvalidAddress, UploadFailure.Unreachable,
            UploadFailure.StorageUnavailable, UploadFailure.RateLimited -> true
            else -> false
        }

    private val GalleryError.stopsBatch: Boolean
        get() = when (this) {
            GalleryError.Unauthorized, GalleryError.InvalidAddress,
            GalleryError.Unreachable, GalleryError.StorageUnavailable -> true
            else -> false
        }

    private fun ConnectionResult.toGalleryError(): GalleryError = when (this) {
        ConnectionResult.Unauthorized -> GalleryError.Unauthorized
        ConnectionResult.StorageUnavailable -> GalleryError.StorageUnavailable
        ConnectionResult.Unreachable -> GalleryError.Unreachable
        ConnectionResult.EmptyAddress, ConnectionResult.InvalidAddress -> GalleryError.InvalidAddress
        is ConnectionResult.HttpError -> GalleryError.Http(httpCode)
        is ConnectionResult.Success -> GalleryError.MalformedResponse
    }

    private fun MediaListResult.toError(): GalleryError = when (this) {
        MediaListResult.MalformedResponse -> GalleryError.MalformedResponse
        is MediaListResult.Failure -> reason.toGalleryError()
        is MediaListResult.Success -> GalleryError.MalformedResponse
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(GalleryViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return GalleryViewModel(
                source = RemoteMediaSource(container.serverPreferences),
                uploader = container.mediaUploader,
                remover = container.mediaRemover,
                backupState = container.backupMonitor.state,
            ) as T
        }
    }

    companion object {
        const val PAGE_SIZE = 60
    }
}
