package com.luizfb.myapplication.gallery

import com.luizfb.myapplication.data.ServerPreferences
import com.luizfb.myapplication.network.DeleteResult
import com.luizfb.myapplication.network.MediaItem
import com.luizfb.myapplication.network.MediaListResult
import com.luizfb.myapplication.network.MediaType
import com.luizfb.myapplication.network.MurusApiClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Endereço e token do servidor MURUS, como salvos nas configurações. */
data class ServerConfig(val baseUrl: String, val token: String) {
    val isConfigured: Boolean get() = baseUrl.isNotBlank()

    /** URL absoluta de uma rota do servidor (ex.: o `url` de um [com.luizfb.myapplication.network.MediaItem]). */
    fun absolute(path: String): String = (MurusApiClient.normalize(baseUrl) ?: baseUrl) + path
}

/** De onde a galeria lê as mídias. Interface para permitir testes sem rede. */
interface MediaSource {
    /** Emite a configuração atual e cada mudança feita nas configurações. */
    val config: Flow<ServerConfig>

    suspend fun page(config: ServerConfig, offset: Int, limit: Int, type: MediaType?): MediaListResult
}

/** Apaga mídias do servidor. Interface para permitir testes sem rede. */
interface MediaRemover {
    suspend fun delete(config: ServerConfig, item: MediaItem): DeleteResult
}

class RemoteMediaRemover : MediaRemover {
    override suspend fun delete(config: ServerConfig, item: MediaItem): DeleteResult =
        MurusApiClient.deleteMedia(config.baseUrl, config.token, item.url)
}

class RemoteMediaSource(preferences: ServerPreferences) : MediaSource {

    override val config: Flow<ServerConfig> =
        combine(preferences.serverUrlFlow, preferences.apiTokenFlow, ::ServerConfig)
            .distinctUntilChanged()

    override suspend fun page(
        config: ServerConfig,
        offset: Int,
        limit: Int,
        type: MediaType?,
    ): MediaListResult = MurusApiClient.listMedia(config.baseUrl, config.token, limit, offset, type)
}
