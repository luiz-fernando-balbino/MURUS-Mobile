package com.luizfb.myapplication.gallery

import com.luizfb.myapplication.network.ConnectionResult
import com.luizfb.myapplication.network.MediaItem
import com.luizfb.myapplication.network.MediaListResult
import com.luizfb.myapplication.network.MediaPage
import com.luizfb.myapplication.network.MediaType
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
import java.util.Locale

private fun item(n: Int, period: String = "2026-12", type: MediaType = MediaType.IMAGE) = MediaItem(
    filename = "f$n.jpg", urlPath = "/x/f$n.jpg", url = "/media/file/x/f$n.jpg",
    type = type, size = 10, uploadedAt = null, period = period,
)

/** Servidor falso: [all] itens, devolvidos em fatias conforme offset/limit. */
private class FakeSource(var all: List<MediaItem>, url: String = "http://srv:3000") : MediaSource {
    override val config = MutableStateFlow(ServerConfig(url, "token"))
    var nextFailure: ConnectionResult? = null
    val calls = mutableListOf<Triple<Int, Int, MediaType?>>()

    override suspend fun page(config: ServerConfig, offset: Int, limit: Int, type: MediaType?): MediaListResult {
        calls += Triple(offset, limit, type)
        nextFailure?.let { nextFailure = null; return MediaListResult.Failure(it) }
        val filtered = all.filter { type == null || it.type == type }
        return MediaListResult.Success(
            MediaPage(filtered.size, limit, offset, filtered.drop(offset).take(limit))
        )
    }
}

class GallerySectionsTest {
    @Test
    fun `agrupa itens consecutivos do mesmo mes preservando a ordem`() {
        val items = listOf(item(1, "2026-12"), item(2, "2026-12"), item(3, "2026-11"), item(4, "2026-10"))
        val sections = GallerySections.group(items)
        assertEquals(listOf("2026-12", "2026-11", "2026-10"), sections.map { it.period })
        assertEquals(listOf(0, 2, 3), sections.map { it.firstIndex })
        assertEquals(2, sections[0].items.size)
    }

    @Test
    fun `rotulo do mes por idioma`() {
        assertEquals("Dezembro de 2026", GallerySections.label("2026-12", Locale.forLanguageTag("pt-BR")))
        assertEquals("December 2026", GallerySections.label("2026-12", Locale.ENGLISH))
        assertEquals("abc", GallerySections.label("abc", Locale.ENGLISH))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class GalleryViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `carrega a primeira pagina e depois as seguintes ate o fim`() {
        val source = FakeSource((1..25).map { item(it) })
        val vm = GalleryViewModel(source, pageSize = 10)

        assertEquals(10, vm.uiState.value.items.size)
        assertEquals(25, vm.uiState.value.total)
        assertFalse(vm.uiState.value.endReached)

        vm.loadMore(); vm.loadMore()
        val s = vm.uiState.value
        assertEquals(25, s.items.size)
        assertTrue(s.endReached)
        vm.loadMore()
        assertEquals(3, source.calls.size) // não pede depois do fim
    }

    @Test
    fun `sem endereco mostra nao configurado e nao chama o servidor`() {
        val source = FakeSource(emptyList(), url = "")
        val vm = GalleryViewModel(source)
        assertTrue(vm.uiState.value.notConfigured)
        assertTrue(source.calls.isEmpty())
    }

    @Test
    fun `token recusado vira erro de tela e tentar de novo recupera`() {
        val source = FakeSource((1..3).map { item(it) })
        source.nextFailure = ConnectionResult.Unauthorized
        val vm = GalleryViewModel(source)
        assertEquals(GalleryError.Unauthorized, vm.uiState.value.error)

        vm.refresh()
        assertNull(vm.uiState.value.error)
        assertEquals(3, vm.uiState.value.items.size)
    }

    @Test
    fun `falha na pagina seguinte mantem os itens e mostra erro no rodape`() {
        val source = FakeSource((1..15).map { item(it) })
        val vm = GalleryViewModel(source, pageSize = 10)
        source.nextFailure = ConnectionResult.Unreachable
        vm.loadMore()
        assertEquals(10, vm.uiState.value.items.size)
        assertEquals(GalleryError.Unreachable, vm.uiState.value.loadMoreError)
        vm.loadMore()
        assertEquals(15, vm.uiState.value.items.size)
    }

    @Test
    fun `filtro recarrega so o tipo escolhido`() {
        val source = FakeSource(listOf(item(1), item(2, type = MediaType.VIDEO), item(3)))
        val vm = GalleryViewModel(source)
        vm.setFilter(GalleryFilter.VIDEOS)
        assertEquals(listOf("f2.jpg"), vm.uiState.value.items.map { it.filename })
        assertEquals(MediaType.VIDEO, source.calls.last().third)
    }

    @Test
    fun `mudar a configuracao recarrega do zero`() {
        val source = FakeSource((1..3).map { item(it) })
        val vm = GalleryViewModel(source)
        source.all = (10..11).map { item(it) }
        source.config.value = ServerConfig("http://outro:3000", "novo")
        assertEquals(listOf("f10.jpg", "f11.jpg"), vm.uiState.value.items.map { it.filename })
    }

    @Test
    fun `upload novo durante a paginacao nao duplica itens`() {
        val source = FakeSource((1..20).map { item(it) })
        val vm = GalleryViewModel(source, pageSize = 10)
        source.all = listOf(item(0)) + source.all // chegou uma mídia nova no topo
        vm.loadMore()
        val names = vm.uiState.value.items.map { it.filename }
        assertEquals(names.size, names.toSet().size)
    }
}
