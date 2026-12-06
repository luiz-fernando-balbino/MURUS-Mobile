package com.luizfb.myapplication.backup

import com.luizfb.myapplication.gallery.MediaUploader
import com.luizfb.myapplication.gallery.ServerConfig
import com.luizfb.myapplication.network.UploadFailure
import com.luizfb.myapplication.network.UploadResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun candidate(id: Long, date: Long = id) = BackupCandidate(id, date, "content://media/$id")

/** Celular falso: devolve, em ordem, os candidatos posteriores à marca d'água. */
private class FakeScanner(private val all: List<BackupCandidate>) : MediaScanner {
    override suspend fun nextBatch(after: Watermark, limit: Int) =
        all.filter { after.isBefore(it) }.sortedWith(compareBy({ it.dateAdded }, { it.id })).take(limit)

    override suspend fun count(after: Watermark) = all.count { after.isBefore(it) }
}

private class FakeStore(var mark: Watermark = Watermark.START) : WatermarkStore {
    val saves = mutableListOf<Watermark>()
    override suspend fun watermark() = mark
    override suspend fun saveWatermark(watermark: Watermark) {
        mark = watermark
        saves += watermark
    }
}

/** Envia "com sucesso" tudo, exceto o que estiver em [results] (por uri). */
private class FakeUploader(private val results: Map<String, UploadResult> = emptyMap()) : MediaUploader {
    val sent = mutableListOf<String>()
    override suspend fun upload(config: ServerConfig, uri: String, onProgress: (Float) -> Unit): UploadResult {
        sent += uri
        return results[uri] ?: UploadResult.Success
    }
}

private val config = ServerConfig("http://srv:3000", "token")

class WatermarkTest {
    @Test
    fun `candidato e posterior pela data e, em empate, pelo id`() {
        val mark = Watermark(dateAdded = 100, id = 5)
        assertTrue(mark.isBefore(candidate(id = 1, date = 101)))
        assertTrue(mark.isBefore(candidate(id = 6, date = 100)))
        assertFalse(mark.isBefore(candidate(id = 5, date = 100)))
        assertFalse(mark.isBefore(candidate(id = 99, date = 99)))
    }

    @Test
    fun `sem incluir existentes a marca inicial deixa tudo que ja existe para tras`() {
        val mark = Watermark.initial(includeExisting = false, nowSeconds = 1_000)
        assertFalse(mark.isBefore(candidate(id = 1, date = 999)))
        assertFalse(mark.isBefore(candidate(id = 50, date = 1_000)))
        assertTrue(mark.isBefore(candidate(id = 1, date = 1_001)))
    }

    @Test
    fun `incluindo existentes a marca inicial pega tudo`() {
        assertEquals(Watermark.START, Watermark.initial(includeExisting = true, nowSeconds = 1_000))
        assertTrue(Watermark.START.isBefore(candidate(id = 1, date = 1)))
    }
}

class BackupRunnerTest {
    private fun run(scanner: MediaScanner, uploader: MediaUploader, store: FakeStore, batch: Int = 2) =
        runBlocking { BackupRunner(scanner, uploader, store, batchSize = batch).run(config) }

    @Test
    fun `envia tudo em ordem, em varios lotes, e avanca a marca a cada arquivo`() {
        val items = (1L..5L).map { candidate(it) }
        val uploader = FakeUploader()
        val store = FakeStore()

        val outcome = run(FakeScanner(items), uploader, store)

        assertEquals(BackupOutcome.Completed(uploaded = 5, skipped = 0), outcome)
        assertEquals(items.map { it.uri }, uploader.sent)
        assertEquals(Watermark(5, 5), store.mark)
        assertEquals(5, store.saves.size)
    }

    @Test
    fun `segunda execucao nao repete o que ja foi enviado`() {
        val items = (1L..3L).map { candidate(it) }
        val store = FakeStore()
        run(FakeScanner(items), FakeUploader(), store)

        val second = FakeUploader()
        val outcome = run(FakeScanner(items + candidate(4)), second, store)

        assertEquals(listOf("content://media/4"), second.sent)
        assertEquals(1, outcome.uploaded)
    }

    @Test
    fun `problema do arquivo e pulado e nao trava os seguintes`() {
        val items = (1L..3L).map { candidate(it) }
        val uploader = FakeUploader(mapOf("content://media/2" to UploadResult.Failure(UploadFailure.UnsupportedFormat)))
        val store = FakeStore()

        val outcome = run(FakeScanner(items), uploader, store)

        assertEquals(BackupOutcome.Completed(uploaded = 2, skipped = 1), outcome)
        assertEquals(Watermark(3, 3), store.mark)
    }

    @Test
    fun `rede fora para sem avancar a marca e pede nova tentativa`() {
        val items = (1L..4L).map { candidate(it) }
        val uploader = FakeUploader(mapOf("content://media/3" to UploadResult.Failure(UploadFailure.Unreachable)))
        val store = FakeStore()

        val outcome = run(FakeScanner(items), uploader, store)

        assertEquals(BackupOutcome.Interrupted(uploaded = 2, skipped = 0, issue = BackupIssue.UNREACHABLE, retry = true), outcome)
        assertEquals(listOf("content://media/1", "content://media/2", "content://media/3"), uploader.sent)
        // O arquivo 3 falhou: a marca fica no 2 e ele será o primeiro da próxima vez.
        assertEquals(Watermark(2, 2), store.mark)
    }

    @Test
    fun `token recusado para e nao pede nova tentativa automatica`() {
        val uploader = FakeUploader(mapOf("content://media/1" to UploadResult.Failure(UploadFailure.Unauthorized)))
        val outcome = run(FakeScanner(listOf(candidate(1), candidate(2))), uploader, FakeStore())

        assertEquals(BackupOutcome.Interrupted(0, 0, BackupIssue.UNAUTHORIZED, retry = false), outcome)
        assertEquals(1, uploader.sent.size)
    }

    @Test
    fun `sem novidades termina sem enviar nada`() {
        val store = FakeStore(Watermark(10, 10))
        val uploader = FakeUploader()
        val outcome = run(FakeScanner(listOf(candidate(1, 5))), uploader, store)

        assertEquals(BackupOutcome.Completed(0, 0), outcome)
        assertTrue(uploader.sent.isEmpty())
        assertTrue(store.saves.isEmpty())
    }

    @Test
    fun `informa o progresso com o total previsto, contando tambem os pulados`() {
        val items = (1L..3L).map { candidate(it) }
        val uploader = FakeUploader(mapOf("content://media/2" to UploadResult.Failure(UploadFailure.TooLarge)))
        val seen = mutableListOf<Pair<Int, Int>>()

        runBlocking {
            BackupRunner(FakeScanner(items), uploader, FakeStore(), batchSize = 2)
                .run(config) { done, total, _ -> seen += done to total }
        }

        // done = enviados + pulados, antes de cada arquivo; total = o que havia no início.
        assertEquals(listOf(0 to 3, 1 to 3, 2 to 3), seen.distinct())
    }

    @Test
    fun `se chegam fotos durante o envio o total nunca fica menor que o andamento`() {
        // O scanner conta 1, mas depois entrega 3: o total exibido acompanha.
        val items = (1L..3L).map { candidate(it) }
        val scanner = object : MediaScanner {
            override suspend fun nextBatch(after: Watermark, limit: Int) =
                items.filter { after.isBefore(it) }.take(limit)
            override suspend fun count(after: Watermark) = 1
        }
        val totals = mutableListOf<Int>()
        val dones = mutableListOf<Int>()
        runBlocking {
            BackupRunner(scanner, FakeUploader(), FakeStore(), batchSize = 10)
                .run(config) { done, total, _ -> dones += done; totals += total }
        }
        assertTrue(totals.zip(dones).all { (t, d) -> t > d })
    }

    @Test
    fun `classificacao das falhas`() {
        with(BackupRunner) {
            assertTrue(UploadFailure.TooLarge.isFileProblem)
            assertTrue(UploadFailure.Rejected.isFileProblem)
            assertTrue(UploadFailure.Unreadable.isFileProblem)
            assertFalse(UploadFailure.Unauthorized.isFileProblem)
            assertFalse(UploadFailure.Http(500).isFileProblem)
            assertEquals(BackupIssue.HTTP to true, UploadFailure.Http(500).toIssue())
            assertEquals(BackupIssue.RATE_LIMITED to true, UploadFailure.RateLimited.toIssue())
            assertEquals(BackupIssue.INVALID_ADDRESS to false, UploadFailure.InvalidAddress.toIssue())
        }
    }
}

class BackupStatusResolverTest {
    private val on = BackupSettings(enabled = true, wifiOnly = true, lastRunAt = 1_000, lastUploaded = 3)

    @Test
    fun `desligado nao mostra nada`() {
        assertEquals(BackupStatus.Disabled, BackupStatusResolver.resolve(BackupSettings(), WorkSnapshot(running = true), true))
    }

    @Test
    fun `enviando mostra o andamento`() {
        val status = BackupStatusResolver.resolve(on, WorkSnapshot(running = true, done = 2, total = 10, fraction = 0.5f), true)
        assertEquals(BackupStatus.Running(2, 10, 0.5f), status)
        assertEquals(0.25f, (status as BackupStatus.Running).progress!!, 0.0001f)
    }

    @Test
    fun `progresso e desconhecido enquanto conta`() {
        assertEquals(null, BackupStatus.Running(0, 0, 0f).progress)
    }

    @Test
    fun `pedido esperando explica o motivo`() {
        val pending = WorkSnapshot(requestPending = true)
        assertEquals(BackupStatus.Waiting(WaitReason.WIFI), BackupStatusResolver.resolve(on, pending, onUnmeteredNetwork = false))
        assertEquals(BackupStatus.Waiting(WaitReason.QUEUED), BackupStatusResolver.resolve(on, pending, onUnmeteredNetwork = true))
        assertEquals(
            BackupStatus.Waiting(WaitReason.RETRY),
            BackupStatusResolver.resolve(on.copy(lastIssue = BackupIssue.UNREACHABLE), pending, onUnmeteredNetwork = true),
        )
        // Sem a regra de Wi-Fi, a rede móvel não é motivo de espera.
        assertEquals(
            BackupStatus.Waiting(WaitReason.QUEUED),
            BackupStatusResolver.resolve(on.copy(wifiOnly = false), pending, onUnmeteredNetwork = false),
        )
    }

    @Test
    fun `parado mostra o resultado da ultima verificacao`() {
        assertEquals(
            BackupStatus.Idle(1_000, 3, null),
            BackupStatusResolver.resolve(on, WorkSnapshot(), true),
        )
        assertEquals(
            BackupStatus.Idle(1_000, 0, BackupIssue.UNAUTHORIZED),
            BackupStatusResolver.resolve(on.copy(lastUploaded = 0, lastIssue = BackupIssue.UNAUTHORIZED), WorkSnapshot(), true),
        )
    }
}

class BackupPermissionsTest {
    @Test
    fun `permissoes por versao do Android`() {
        assertEquals(listOf("android.permission.READ_EXTERNAL_STORAGE"), BackupPermissions.media(sdk = 31))
        assertEquals(
            listOf("android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO"),
            BackupPermissions.media(sdk = 33),
        )
        assertTrue("android.permission.READ_MEDIA_VISUAL_USER_SELECTED" in BackupPermissions.media(sdk = 34))
        assertTrue(BackupPermissions.notifications(sdk = 32).isEmpty())
        assertEquals(listOf("android.permission.POST_NOTIFICATIONS"), BackupPermissions.notifications(sdk = 33))
    }

    @Test
    fun `nivel de acesso as fotos`() {
        val onlySelected = { p: String -> p == "android.permission.READ_MEDIA_VISUAL_USER_SELECTED" }
        val images = { p: String -> p == "android.permission.READ_MEDIA_IMAGES" }
        val storage = { p: String -> p == "android.permission.READ_EXTERNAL_STORAGE" }

        assertEquals(MediaAccess.PARTIAL, BackupPermissions.accessLevel(sdk = 34, isGranted = onlySelected))
        assertEquals(MediaAccess.FULL, BackupPermissions.accessLevel(sdk = 34, isGranted = images))
        assertEquals(MediaAccess.NONE, BackupPermissions.accessLevel(sdk = 34) { false })
        assertEquals(MediaAccess.FULL, BackupPermissions.accessLevel(sdk = 33, isGranted = images))
        assertEquals(MediaAccess.FULL, BackupPermissions.accessLevel(sdk = 30, isGranted = storage))
        assertEquals(MediaAccess.NONE, BackupPermissions.accessLevel(sdk = 30) { false })
    }

    @Test
    fun `acesso parcial no Android 14 conta como acesso`() {
        val onlySelected = { p: String -> p == "android.permission.READ_MEDIA_VISUAL_USER_SELECTED" }
        assertTrue(BackupPermissions.hasMediaAccess(sdk = 34, isGranted = onlySelected))
        assertFalse(BackupPermissions.hasMediaAccess(sdk = 33, isGranted = onlySelected))
        assertFalse(BackupPermissions.hasMediaAccess(sdk = 34) { false })
    }
}
