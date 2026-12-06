package com.luizfb.myapplication.network

import org.json.JSONException
import org.json.JSONObject
import java.time.Instant
import java.time.format.DateTimeParseException

/** Tipo de mídia, como o backend o identifica (`image` / `video`). */
enum class MediaType(val apiValue: String) {
    IMAGE("image"),
    VIDEO("video");

    companion object {
        fun fromApi(value: String): MediaType? = entries.firstOrNull { it.apiValue == value }
    }
}

/** Uma mídia do servidor, como retornada por GET /media/list (backend 0.2.0+). */
data class MediaItem(
    /** Nome gerado pelo servidor (UUID + extensão). */
    val filename: String,
    /** Caminho no armazenamento, ex.: /2026/05/<uuid>.jpg */
    val urlPath: String,
    /** Rota que entrega o arquivo, ex.: /media/file/2026/05/<uuid>.jpg (exige o token). */
    val url: String,
    /** `null` se o servidor enviar um tipo que esta versão do app não conhece. */
    val type: MediaType?,
    val size: Long,
    /** Data/hora de gravação no servidor; `null` se vier em formato inesperado. */
    val uploadedAt: Instant?,
    /** Pasta de origem no formato YYYY-MM. */
    val period: String,
)

/** Uma página da listagem: `{ total, limit, offset, items }`. */
data class MediaPage(
    val total: Int,
    val limit: Int,
    val offset: Int,
    val items: List<MediaItem>,
) {
    /** Há mais itens além desta página. */
    val hasMore: Boolean get() = offset + items.size < total

    /** Offset para pedir a próxima página. */
    val nextOffset: Int get() = offset + items.size
}

/** Lê o JSON de GET /media/list. Usa org.json, que já faz parte do Android. */
object MediaJson {

    /** @throws MalformedMediaResponse se o JSON não tiver o formato esperado. */
    fun parsePage(body: String): MediaPage = try {
        val root = JSONObject(body)
        val array = root.getJSONArray("items")
        val items = (0 until array.length()).map { index ->
            val obj = array.getJSONObject(index)
            MediaItem(
                filename = obj.getString("filename"),
                urlPath = obj.getString("urlPath"),
                url = obj.getString("url"),
                type = MediaType.fromApi(obj.optString("type")),
                size = obj.optLong("size", 0L),
                uploadedAt = parseInstant(obj.optString("uploadedAt")),
                period = obj.optString("period"),
            )
        }
        MediaPage(
            total = root.getInt("total"),
            limit = root.getInt("limit"),
            offset = root.getInt("offset"),
            items = items,
        )
    } catch (error: JSONException) {
        throw MalformedMediaResponse(error)
    }

    private fun parseInstant(value: String): Instant? = try {
        if (value.isBlank()) null else Instant.parse(value)
    } catch (_: DateTimeParseException) {
        null
    }
}

class MalformedMediaResponse(cause: Throwable) :
    RuntimeException("Resposta de /media/list em formato inesperado", cause)
