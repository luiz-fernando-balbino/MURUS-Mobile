package com.luizfb.myapplication.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MediaJsonTest {

    @Test
    fun `le a pagina no formato do backend 0_2_0`() {
        val body = """
            {"total":3,"limit":2,"offset":0,"items":[
              {"filename":"a.jpg","urlPath":"/2026/12/a.jpg","url":"/media/file/2026/12/a.jpg",
               "type":"image","size":1234,"uploadedAt":"2026-12-06T18:10:53.123Z","period":"2026-12"},
              {"filename":"b.mp4","urlPath":"/2026/11/b.mp4","url":"/media/file/2026/11/b.mp4",
               "type":"video","size":99,"uploadedAt":"2026-11-01T10:00:00.000Z","period":"2026-11"}
            ]}
        """.trimIndent()

        val page = MediaJson.parsePage(body)

        assertEquals(3, page.total)
        assertEquals(2, page.items.size)
        assertTrue(page.hasMore)
        assertEquals(2, page.nextOffset)
        val first = page.items[0]
        assertEquals(MediaType.IMAGE, first.type)
        assertEquals(1234L, first.size)
        assertEquals("/media/file/2026/12/a.jpg", first.url)
        assertEquals(Instant.parse("2026-12-06T18:10:53.123Z"), first.uploadedAt)
        assertEquals("2026-12", first.period)
        assertEquals(MediaType.VIDEO, page.items[1].type)
    }

    @Test
    fun `pagina vazia nao tem mais itens`() {
        val page = MediaJson.parsePage("""{"total":0,"limit":100,"offset":0,"items":[]}""")
        assertTrue(page.items.isEmpty())
        assertFalse(page.hasMore)
    }

    @Test
    fun `tipo desconhecido e data invalida viram null sem quebrar`() {
        val body = """{"total":1,"limit":1,"offset":0,"items":[
            {"filename":"c.xyz","urlPath":"/2026/01/c.xyz","url":"/media/file/2026/01/c.xyz",
             "type":"audio","size":1,"uploadedAt":"2026-01","period":"2026-01"}]}"""
        val item = MediaJson.parsePage(body).items.single()
        assertNull(item.type)
        assertNull(item.uploadedAt)
    }

    @Test(expected = MalformedMediaResponse::class)
    fun `formato antigo (array) e rejeitado`() {
        MediaJson.parsePage("""[{"filename":"a.jpg","uploadedAt":"2026-05"}]""")
    }
}
