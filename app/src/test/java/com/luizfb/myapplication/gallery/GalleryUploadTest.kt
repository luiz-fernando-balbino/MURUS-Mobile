package com.luizfb.myapplication.gallery

import com.luizfb.myapplication.network.MediaListResult
import com.luizfb.myapplication.network.MediaPage
import com.luizfb.myapplication.network.MediaType
import com.luizfb.myapplication.network.UploadFailure
import com.luizfb.myapplication.network.UploadResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class CountingSource(url: String = "http://srv:3000") : MediaSource {
    override val config = MutableStateFlow(ServerConfig(url, "token"))
    var pageCalls = 0

    override suspend fun page(config: ServerConfig, offset: Int, limit: Int, type: MediaType?): MediaListResult {
        pageCalls++
        return MediaListResult.Success(MediaPage(0, limit, offset, emptyList()))
    }
}

/** Envia "com sucesso" tudo, exceto o que estiver em [results] (por uri). */
private class FakeUploader(private val results: Map<String, UploadResult> = emptyMap()) : MediaUploader {
    val sent = mutableListOf<String>()

    override suspend fun upload(config: ServerConfig, uri: String, onProgress: (Float) -> Unit): UploadResult {
        sent += uri
        onProgress(0.5f)
        return results[uri] ?: UploadResult.Success
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class GalleryUploadTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `envia todos em ordem e recarrega a galeria`() {
        val source = CountingSource()
        val uploader = FakeUploader()
        val vm = GalleryViewModel(source, uploader = uploader)
        val before = source.pageCalls

        vm.upload(listOf("a", "b", "c"))

        assertEquals(listOf("a", "b", "c"), uploader.sent)
        val s = vm.uploadState.value!!
        assertFalse(s.running)
        assertTrue(s.finished)
        assertEquals(3, s.uploaded)
        assertEquals(0, s.failed)
        assertEquals(before + 1, source.pageCalls)
    }

    @Test
    fun `falha de um arquivo nao interrompe o lote`() {
        val uploader = FakeUploader(mapOf("b" to UploadResult.Failure(UploadFailure.UnsupportedFormat)))
        val vm = GalleryViewModel(CountingSource(), uploader = uploader)

        vm.upload(listOf("a", "b", "c"))

        assertEquals(listOf("a", "b", "c"), uploader.sent)
        val s = vm.uploadState.value!!
        assertEquals(2, s.uploaded)
        assertEquals(1, s.failed)
        assertEquals(UploadFailure.UnsupportedFormat, s.firstFailure)
    }

    @Test
    fun `token recusado interrompe o lote`() {
        val uploader = FakeUploader(mapOf("a" to UploadResult.Failure(UploadFailure.Unauthorized)))
        val source = CountingSource()
        val vm = GalleryViewModel(source, uploader = uploader)
        val before = source.pageCalls

        vm.upload(listOf("a", "b", "c"))

        assertEquals(listOf("a"), uploader.sent)
        val s = vm.uploadState.value!!
        assertEquals(0, s.uploaded)
        assertEquals(UploadFailure.Unauthorized, s.firstFailure)
        assertEquals(before, source.pageCalls) // nada enviado: não precisa recarregar
    }

    @Test
    fun `sem endereco configurado nao envia nada`() {
        val uploader = FakeUploader()
        val vm = GalleryViewModel(CountingSource(url = ""), uploader = uploader)
        vm.upload(listOf("a"))
        assertTrue(uploader.sent.isEmpty())
        assertNull(vm.uploadState.value)
    }

    @Test
    fun `dispensar fecha o resumo`() {
        val vm = GalleryViewModel(CountingSource(), uploader = FakeUploader())
        vm.upload(listOf("a"))
        vm.dismissUpload()
        assertNull(vm.uploadState.value)
    }
}
