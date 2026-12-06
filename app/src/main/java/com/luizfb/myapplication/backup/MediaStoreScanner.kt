package com.luizfb.myapplication.backup

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lê as fotos e vídeos do celular direto do MediaStore (exige permissão de mídia). */
class MediaStoreScanner(context: Context) : MediaScanner {
    private val resolver = context.applicationContext.contentResolver

    private val selection = "(${MediaStore.Files.FileColumns.MEDIA_TYPE}=? OR " +
        "${MediaStore.Files.FileColumns.MEDIA_TYPE}=?) AND " +
        "(${MediaStore.Files.FileColumns.DATE_ADDED}>? OR " +
        "(${MediaStore.Files.FileColumns.DATE_ADDED}=? AND ${MediaStore.Files.FileColumns._ID}>?))"

    private fun args(after: Watermark) = arrayOf(
        MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
        MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
        after.dateAdded.toString(),
        after.dateAdded.toString(),
        after.id.toString(),
    )

    override suspend fun count(after: Watermark): Int = withContext(Dispatchers.IO) {
        resolver.query(
            MediaStore.Files.getContentUri("external"),
            arrayOf(MediaStore.Files.FileColumns._ID),
            selection,
            args(after),
            null,
        )?.use { it.count } ?: 0
    }

    override suspend fun nextBatch(after: Watermark, limit: Int): List<BackupCandidate> =
        withContext(Dispatchers.IO) {
            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DATE_ADDED,
                MediaStore.Files.FileColumns.MEDIA_TYPE,
            )
            val args = args(after)
            val sort = "${MediaStore.Files.FileColumns.DATE_ADDED} ASC, ${MediaStore.Files.FileColumns._ID} ASC"

            val result = ArrayList<BackupCandidate>()
            resolver.query(MediaStore.Files.getContentUri("external"), projection, selection, args, sort)
                ?.use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                    val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_ADDED)
                    val typeColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
                    // Lê só o necessário: o cursor busca as linhas aos poucos.
                    while (result.size < limit && cursor.moveToNext()) {
                        val id = cursor.getLong(idColumn)
                        val collection = if (cursor.getInt(typeColumn) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO) {
                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                        } else {
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                        }
                        result += BackupCandidate(
                            id = id,
                            dateAdded = cursor.getLong(dateColumn),
                            uri = ContentUris.withAppendedId(collection, id).toString(),
                        )
                    }
                }
            result
        }
}
