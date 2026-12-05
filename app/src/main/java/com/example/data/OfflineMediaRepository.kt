package com.example.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.util.UrlSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class OfflineExportResult(
    val ok: Boolean,
    val exportedCount: Int,
    val totalBytes: Long,
    val locationLabel: String,
    val error: String? = null
)

class OfflineMediaRepository(private val dao: OfflineMediaDao) {
    val offlineMediaFlow: Flow<List<OfflineMediaEntity>> = dao.observeAll()

    suspend fun saveEntity(entity: OfflineMediaEntity) {
        dao.upsert(entity)
    }

    suspend fun deleteEntity(entity: OfflineMediaEntity) = withContext(Dispatchers.IO) {
        runCatching {
            val f = File(entity.filePath)
            if (f.exists()) f.delete()
        }
        dao.deleteById(entity.id)
    }

    suspend fun deleteEntities(entities: List<OfflineMediaEntity>): Int = withContext(Dispatchers.IO) {
        if (entities.isEmpty()) return@withContext 0
        for (entity in entities) {
            runCatching {
                val f = File(entity.filePath)
                if (f.exists()) f.delete()
            }
        }
        val ids = entities.map { it.id }.distinct()
        ids.chunked(500).forEach { batch ->
            dao.deleteByIds(batch)
        }
        ids.size
    }

    suspend fun importLocalUris(context: Context, uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        val offlineDir = File(context.filesDir, "offline_media").apply { mkdirs() }
        var importedCount = 0

        for (uri in uris) {
            runCatching {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri) ?: "video/mp4"
                var displayName = "Imported_${System.currentTimeMillis()}"
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            displayName = c.getString(idx) ?: displayName
                        }
                    }
                }
                val ext = if (mimeType.startsWith("audio/")) "mp3" else "mp4"
                val safeName = UrlSecurity.sanitizeFilename(
                    displayName.substringBeforeLast('.'),
                    ext
                )
                val destFile = File(offlineDir, "${System.currentTimeMillis()}_$safeName")
                if (!destFile.canonicalPath.startsWith(offlineDir.canonicalPath + File.separator)) {
                    return@runCatching
                }

                var sizeBytes = 0L
                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            sizeBytes += read
                        }
                    }
                }

                if (sizeBytes > 0L) {
                    dao.upsert(
                        OfflineMediaEntity(
                            id = "local_${System.currentTimeMillis()}_$importedCount",
                            title = displayName,
                            channel = "Local Import",
                            mimeType = mimeType,
                            sizeBytes = sizeBytes,
                            filePath = destFile.absolutePath,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                    importedCount++
                }
            }
        }
        importedCount
    }

    suspend fun exportEntityToDeviceStorage(
        context: Context,
        entity: OfflineMediaEntity
    ): OfflineExportResult = withContext(Dispatchers.IO) {
        val source = File(entity.filePath)
        if (!source.exists() || !source.isFile) {
            return@withContext OfflineExportResult(
                ok = false,
                exportedCount = 0,
                totalBytes = 0L,
                locationLabel = "",
                error = "Local file is no longer available on disk."
            )
        }
        val ext = inferExt(entity.mimeType)
        val safeName = UrlSecurity.sanitizeFilename(entity.title.substringBeforeLast('.'), ext)
        val written = writeStreamedFileToBackupFolder(
            context = context,
            displayName = safeName,
            mimeType = entity.mimeType,
            sourceFile = source
        )
        if (written > 0L) {
            OfflineExportResult(
                ok = true,
                exportedCount = 1,
                totalBytes = written,
                locationLabel = "Downloads/TRICK_A4IF_Backup/$safeName"
            )
        } else {
            OfflineExportResult(
                ok = false,
                exportedCount = 0,
                totalBytes = 0L,
                locationLabel = "",
                error = "Could not export file to device storage."
            )
        }
    }

    suspend fun exportLibraryBackupToDeviceStorage(
        context: Context,
        entities: List<OfflineMediaEntity>
    ): OfflineExportResult = withContext(Dispatchers.IO) {
        if (entities.isEmpty()) {
            return@withContext OfflineExportResult(
                ok = false,
                exportedCount = 0,
                totalBytes = 0L,
                locationLabel = "",
                error = "Offline library is empty."
            )
        }
        var exportedCount = 0
        var totalBytes = 0L
        val itemsJson = JSONArray()

        for (entity in entities) {
            val source = File(entity.filePath)
            if (!source.exists() || !source.isFile) continue
            val ext = inferExt(entity.mimeType)
            val safeName = UrlSecurity.sanitizeFilename(entity.title.substringBeforeLast('.'), ext)
            val written = writeStreamedFileToBackupFolder(
                context = context,
                displayName = safeName,
                mimeType = entity.mimeType,
                sourceFile = source
            )
            if (written > 0L) {
                exportedCount++
                totalBytes += written
                itemsJson.put(
                    JSONObject().apply {
                        put("id", entity.id)
                        put("filename", safeName)
                        put("title", entity.title)
                        put("channel", entity.channel)
                        put("mimeType", entity.mimeType)
                        put("sizeBytes", written)
                        put("createdAt", entity.createdAt)
                    }
                )
            }
        }

        if (exportedCount > 0) {
            val manifestJson = JSONObject().apply {
                put("app", "TRICK A4IF TUBE")
                put("exportedAtMs", System.currentTimeMillis())
                put("itemCount", exportedCount)
                put("items", itemsJson)
            }.toString(2)
            writeBytesToBackupFolder(
                context = context,
                displayName = "TRICK-A4IF-Backup-Manifest.json",
                mimeType = "application/json",
                bytes = manifestJson.toByteArray(Charsets.UTF_8)
            )
            OfflineExportResult(
                ok = true,
                exportedCount = exportedCount,
                totalBytes = totalBytes,
                locationLabel = "Downloads/TRICK_A4IF_Backup"
            )
        } else {
            OfflineExportResult(
                ok = false,
                exportedCount = 0,
                totalBytes = 0L,
                locationLabel = "",
                error = "No readable offline files were found to back up."
            )
        }
    }

    private fun inferExt(mimeType: String): String {
        val m = mimeType.lowercase()
        return when {
            m.contains("audio/mpeg") || m.contains("mp3") -> "mp3"
            m.contains("audio/mp4") || m.contains("m4a") -> "m4a"
            m.contains("audio/webm") -> "weba"
            m.contains("video/webm") -> "webm"
            else -> "mp4"
        }
    }

    private fun writeStreamedFileToBackupFolder(
        context: Context,
        displayName: String,
        mimeType: String,
        sourceFile: File
    ): Long {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        "${Environment.DIRECTORY_DOWNLOADS}/TRICK_A4IF_Backup"
                    )
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching 0L
                var written = 0L
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            written += read
                        }
                    }
                }
                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                written
            } else {
                val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: context.filesDir
                val backupDir = File(baseDir, "TRICK_A4IF_Backup").apply { mkdirs() }
                val dest = File(backupDir, displayName)
                if (!dest.canonicalPath.startsWith(backupDir.canonicalPath + File.separator)) {
                    return@runCatching 0L
                }
                var written = 0L
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(dest).use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            written += read
                        }
                    }
                }
                written
            }
        }.getOrDefault(0L)
    }

    private fun writeBytesToBackupFolder(
        context: Context,
        displayName: String,
        mimeType: String,
        bytes: ByteArray
    ) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        "${Environment.DIRECTORY_DOWNLOADS}/TRICK_A4IF_Backup"
                    )
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
                    null,
                    null
                )
            } else {
                val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: context.filesDir
                val backupDir = File(baseDir, "TRICK_A4IF_Backup").apply { mkdirs() }
                val dest = File(backupDir, displayName)
                if (dest.canonicalPath.startsWith(backupDir.canonicalPath + File.separator)) {
                    dest.writeBytes(bytes)
                }
            }
        }
    }
}
