package com.luizfb.myapplication.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UploadRulesTest {

    @Test
    fun `usa a extensao do nome quando aceita e descarta o resto do nome`() {
        assertEquals("media.jpg", UploadRules.uploadFileName("Minhas Férias 2026.JPG", "image/jpeg"))
        assertEquals("media.heic", UploadRules.uploadFileName("IMG_0001.heic", null))
    }

    @Test
    fun `deduz a extensao do tipo MIME quando o nome nao tem extensao valida`() {
        assertEquals("media.mp4", UploadRules.uploadFileName("1000012345", "video/mp4"))
        assertEquals("media.mov", UploadRules.uploadFileName(null, "video/quicktime"))
        assertEquals("media.png", UploadRules.uploadFileName("foto.bin", "image/png; charset=binary"))
    }

    @Test
    fun `formatos nao suportados retornam nulo`() {
        assertNull(UploadRules.uploadFileName("clip.avi", "video/x-msvideo"))
        assertNull(UploadRules.uploadFileName("script.sh", "application/x-sh"))
        assertNull(UploadRules.uploadFileName(null, null))
    }

    @Test
    fun `content type so passa imagem ou video`() {
        assertEquals("image/jpeg", UploadRules.contentType("image/JPEG"))
        assertEquals("video/mp4", UploadRules.contentType("video/mp4; codecs=avc1"))
        assertEquals("application/octet-stream", UploadRules.contentType("text/html"))
        assertEquals("application/octet-stream", UploadRules.contentType(null))
    }

    @Test
    fun `codigos HTTP viram motivos de falha`() {
        assertEquals(UploadFailure.Unauthorized, UploadRules.failureForHttp(401))
        assertEquals(UploadFailure.TooLarge, UploadRules.failureForHttp(413))
        assertEquals(UploadFailure.Rejected, UploadRules.failureForHttp(415))
        assertEquals(UploadFailure.Rejected, UploadRules.failureForHttp(400))
        assertEquals(UploadFailure.RateLimited, UploadRules.failureForHttp(429))
        assertEquals(UploadFailure.StorageUnavailable, UploadRules.failureForHttp(503))
        assertEquals(UploadFailure.Http(500), UploadRules.failureForHttp(500))
    }
}
