package com.luizfb.myapplication.gallery

import com.luizfb.myapplication.network.ConnectionResult
import com.luizfb.myapplication.network.DeleteResult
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private fun media(n: Int) = MediaItem(
    filename = "f$n.jpg", urlPath = "/2026/12/f$n.jpg", url = "/media/file/2026/12/f$n.jpg",
    type = MediaType.IMAGE, size = 10, uploadedAt = null, period = "2026-12",
)

private class ListSource(items: List<MediaItem>, url: String = "http://srv:3000") : MediaSource {
    val all = items
    override val config = MutableStateFlow(ServerConfig(url, "token"))
    override suspend fun page(config: ServerConfig, offset: Int, limit: Int, type: MediaType?) =
        MediaListResult.Success(MediaPage(all.size, limit, offset, all.drop(offset).take(limit)))
}

/** Apaga "com sucesso" tudo, exceto o que estiver em [results] (por filename). */
private class FakeRemover(private val results: Map<String, DeleteResult> = emptyMap()) : MediaRemover {
    val asked = mutableListOf<String>()
    override suspend fun delete(config: ServerConfig, item: MediaItem): DeleteResult {
        asked += item.filename
        return results[item.filename] ?: DeleteResult.Success
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class GalleryDeleteTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm(remover: MediaRemover?, count: Int = 5) =
        GalleryViewModel(ListSource((1..count).map(::media)), remover = remover)

    @Test
    fun `selecionar e desmarcar itens`() {
        val vm = vm(FakeRemover())
        vm.toggleSelection("f1.jpg"); vm.toggleSelection("f3.jpg")
        assertEquals(setOf("f1.jpg", "f3.jpg"), vm.uiState.value.selected)
        vm.toggleSelection("f1.jpg")
        assertEquals(setOf("f3.jpg"), vm.uiState.value.selected)
        vm.toggleSelection("nao-existe.jpg") // ignorado
        assertEquals(setOf("f3.jpg"), vm.uiState.value.selected)
        vm.clearSelection()
        assertTrue(vm.uiState.value.selected.isEmpty())
    }

    @Test
    fun `apagar os selecionados tira da tela, ajusta o total e nao mostra aviso`() {
        val remover = FakeRemover()
        val vm = vm(remover)
        vm.toggleSelection("f2.jpg"); vm.toggleSelection("f4.jpg")

        vm.deleteSelected()

        assertEquals(listOf("f2.jpg", "f4.jpg"), remover.asked)
        val s = vm.uiState.value
        assertEquals(listOf("f1.jpg", "f3.jpg", "f5.jpg"), s.items.map { it.filename })
        assertEquals(3, s.total)
        assertTrue(s.selected.isEmpty())
        assertNull(vm.deleteState.value)
    }

    @Test
    fun `falha de um item mantem ele na tela e marcado, e mostra o aviso`() {
        val remover = FakeRemover(mapOf("f2.jpg" to DeleteResult.Failure(ConnectionResult.HttpError(500))))
        val vm = vm(remover)
        listOf("f1.jpg", "f2.jpg", "f3.jpg").forEach(vm::toggleSelection)

        vm.deleteSelected()

        val s = vm.uiState.value
        assertEquals(listOf("f2.jpg", "f4.jpg", "f5.jpg"), s.items.map { it.filename })
        assertEquals(setOf("f2.jpg"), s.selected)
        val d = vm.deleteState.value!!
        assertEquals(2, d.deleted)
        assertEquals(1, d.failed)
        assertEquals(GalleryError.Http(500), d.firstFailure)

        vm.dismissDelete()
        assertNull(vm.deleteState.value)
    }

    @Test
    fun `token recusado interrompe o lote e nada mais e apagado`() {
        val remover = FakeRemover(mapOf("f1.jpg" to DeleteResult.Failure(ConnectionResult.Unauthorized)))
        val vm = vm(remover)
        listOf("f1.jpg", "f2.jpg", "f3.jpg").forEach(vm::toggleSelection)

        vm.deleteSelected()

        assertEquals(listOf("f1.jpg"), remover.asked)
        assertEquals(5, vm.uiState.value.items.size)
        assertEquals(setOf("f1.jpg", "f2.jpg", "f3.jpg"), vm.uiState.value.selected)
        assertEquals(GalleryError.Unauthorized, vm.deleteState.value!!.firstFailure)
    }

    @Test
    fun `sem apagador ou sem itens nao faz nada`() {
        val semApagador = vm(remover = null)
        semApagador.delete(listOf("f1.jpg"))
        assertEquals(5, semApagador.uiState.value.items.size)
        assertNull(semApagador.deleteState.value)

        val remover = FakeRemover()
        val outro = vm(remover)
        outro.delete(listOf("nao-existe.jpg"))
        outro.delete(emptyList())
        assertTrue(remover.asked.isEmpty())
    }

    @Test
    fun `falha ao apagar pelo visualizador nao deixa a grade em modo de selecao`() {
        val remover = FakeRemover(mapOf("f2.jpg" to DeleteResult.Failure(ConnectionResult.Unreachable)))
        val vm = vm(remover)

        vm.delete(listOf("f2.jpg"))

        assertEquals(5, vm.uiState.value.items.size)
        assertTrue(vm.uiState.value.selected.isEmpty())
        assertEquals(GalleryError.Unreachable, vm.deleteState.value!!.firstFailure)
    }
}
