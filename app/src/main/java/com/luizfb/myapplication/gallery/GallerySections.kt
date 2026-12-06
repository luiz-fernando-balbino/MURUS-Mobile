package com.luizfb.myapplication.gallery

import com.luizfb.myapplication.network.MediaItem
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/** Mídias de um mesmo mês (pasta ANO/MÊS do servidor). */
data class GallerySection(
    /** Período no formato YYYY-MM (ou "" se o servidor não informou). */
    val period: String,
    val items: List<MediaItem>,
    /** Posição do primeiro item desta seção na lista completa (para abrir o visualizador). */
    val firstIndex: Int,
)

object GallerySections {

    /**
     * Agrupa itens consecutivos do mesmo período, preservando a ordem do
     * servidor (mais recentes primeiro).
     */
    fun group(items: List<MediaItem>): List<GallerySection> {
        val sections = mutableListOf<GallerySection>()
        var start = 0
        while (start < items.size) {
            val period = items[start].period
            var end = start + 1
            while (end < items.size && items[end].period == period) end++
            sections += GallerySection(period, items.subList(start, end), start)
            start = end
        }
        return sections
    }

    /** "2026-12" → "Dezembro de 2026" (pt), "December 2026" (en)…; texto original se inválido. */
    fun label(period: String, locale: Locale = Locale.getDefault()): String {
        val month = try {
            YearMonth.parse(period)
        } catch (_: DateTimeParseException) {
            return period
        }
        val pattern = when (locale.language) {
            "pt", "es" -> "LLLL 'de' yyyy"
            else -> "LLLL yyyy"
        }
        return month.format(DateTimeFormatter.ofPattern(pattern, locale))
            .replaceFirstChar { it.titlecase(locale) }
    }
}
