package com.example.data

import android.content.Context
import android.util.Log
import com.example.model.DownloadQueueTask
import com.example.model.DownloadTaskStatus
import com.example.model.MediaItem
import com.example.model.MediaSource
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Atomic device-local JSON persistence store for TRICK A4IF TUBE's resumable Download Queue.
 *
 * Persists incomplete download tasks (QUEUED, DOWNLOADING, PAUSED, FAILED) alongside their
 * `.part` files inside `filesDir/offline_media/` so pausing or closing the app never loses
 * already-downloaded bytes. On restart, every restored task is reconciled against its real
 * `.part` file size on disk and converted to PAUSED so users can resume byte-for-byte on demand.
 */
object DownloadQueuePersistenceStore {
    private const val TAG = "DownloadQueueStore"
    private const val QUEUE_FILE_NAME = "download_queue_v1.json"
    private const val MAX_PERSISTED_TASKS = 25
    private const val ORPHAN_PART_TTL_MS = 12L * 60L * 60L * 1000L

    private val fileLock = Any()

    private fun queueFile(context: Context): File {
        val dir = File(context.filesDir, "offline_media").apply { mkdirs() }
        return File(dir, QUEUE_FILE_NAME)
    }

    /**
     * Atomically writes persistable (incomplete) tasks to disk.
     * Completed and cancelled entries are omitted so next launch only shows actionable downloads.
     */
    fun saveQueue(context: Context, tasks: List<DownloadQueueTask>, forceDownloadingToPaused: Boolean = false) {
        synchronized(fileLock) {
            runCatching {
                val target = queueFile(context)
                val persistable = tasks
                    .filter {
                        it.status == DownloadTaskStatus.PAUSED ||
                            it.status == DownloadTaskStatus.DOWNLOADING ||
                            it.status == DownloadTaskStatus.QUEUED ||
                            it.status == DownloadTaskStatus.FAILED
                    }
                    .take(MAX_PERSISTED_TASKS)

                if (persistable.isEmpty()) {
                    if (target.exists()) target.delete()
                    return@runCatching
                }

                val arr = JSONArray()
                for (task in persistable) {
                    val effectiveStatus = if (
                        forceDownloadingToPaused &&
                        (task.status == DownloadTaskStatus.DOWNLOADING || task.status == DownloadTaskStatus.QUEUED)
                    ) {
                        DownloadTaskStatus.PAUSED
                    } else {
                        task.status
                    }
                    val diskBytes = task.partialFilePath
                        .takeIf { it.isNotBlank() }
                        ?.let { runCatching { File(it).takeIf { f -> f.exists() }?.length() ?: 0L }.getOrDefault(0L) }
                        ?: 0L
                    val effectiveBytes = diskBytes.coerceAtLeast(task.downloadedBytes)
                    val effectiveTotal = task.totalBytes.coerceAtLeast(0L)
                    val effectivePct = if (effectiveTotal > 0L) {
                        ((effectiveBytes * 100L) / effectiveTotal).toInt().coerceIn(0, 99)
                    } else {
                        task.progressPercent.coerceIn(0, 99)
                    }

                    val itemObj = JSONObject().apply {
                        put("id", task.item.id)
                        put("title", task.item.title)
                        put("channel", task.item.channel)
                        put("thumbnailUrl", task.item.thumbnailUrl)
                        put("durationSec", task.item.durationSec)
                        put("durationText", task.item.durationText)
                        put("viewsText", task.item.viewsText)
                        put("viewsCount", task.item.viewsCount)
                        put("uploadedTimestamp", task.item.uploadedTimestamp)
                        put("source", task.item.source.name)
                    }

                    val taskObj = JSONObject().apply {
                        put("taskId", task.taskId)
                        put("item", itemObj)
                        put("format", task.format)
                        put("qualityLabel", task.qualityLabel)
                        put("status", effectiveStatus.name)
                        put("progressPercent", effectivePct)
                        put("downloadedBytes", effectiveBytes)
                        put("totalBytes", effectiveTotal)
                        put("partialFilePath", task.partialFilePath)
                        put("resumableUrl", task.resumableUrl)
                        put("resumableUserAgent", task.resumableUserAgent)
                        put("resumableContentType", task.resumableContentType)
                        put("statusMessage", task.statusMessage)
                        put("createdAtMs", task.createdAtMs)
                    }
                    arr.put(taskObj)
                }

                val root = JSONObject().apply {
                    put("version", 1)
                    put("updatedAtMs", System.currentTimeMillis())
                    put("tasks", arr)
                }

                val tmp = File(target.parentFile, "$QUEUE_FILE_NAME.tmp")
                tmp.writeText(root.toString(), Charsets.UTF_8)
                if (!tmp.renameTo(target)) {
                    target.writeText(root.toString(), Charsets.UTF_8)
                    tmp.delete()
                }
            }.onFailure { err ->
                Log.w(TAG, "Failed to persist download queue: ${err.message}")
            }
        }
    }

    /**
     * Restores incomplete tasks from disk, reconciles every `.part` file size, converts
     * interrupted DOWNLOADING/QUEUED tasks into PAUSED, and prunes stale orphaned `.part` files.
     */
    fun restoreQueueAndCleanupOrphans(context: Context): List<DownloadQueueTask> {
        synchronized(fileLock) {
            val target = queueFile(context)
            val restored = mutableListOf<DownloadQueueTask>()
            val referencedPartPaths = mutableSetOf<String>()

            if (target.exists() && target.length() > 0L) {
                runCatching {
                    val root = JSONObject(target.readText(Charsets.UTF_8))
                    val arr = root.optJSONArray("tasks") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val taskId = obj.optString("taskId", "").trim()
                        val itemObj = obj.optJSONObject("item") ?: continue
                        val itemId = itemObj.optString("id", "").trim()
                        val title = itemObj.optString("title", "").trim()
                        if (taskId.isBlank() || itemId.isBlank() || title.isBlank()) continue

                        val sourceName = itemObj.optString("source", MediaSource.YOUTUBE.name)
                        val source = runCatching { MediaSource.valueOf(sourceName) }.getOrDefault(MediaSource.YOUTUBE)
                        val mediaItem = MediaItem(
                            id = itemId,
                            title = title,
                            channel = itemObj.optString("channel", ""),
                            thumbnailUrl = itemObj.optString("thumbnailUrl", ""),
                            durationSec = itemObj.optLong("durationSec", 0L),
                            durationText = itemObj.optString("durationText", ""),
                            viewsText = itemObj.optString("viewsText", ""),
                            viewsCount = itemObj.optLong("viewsCount", 0L),
                            uploadedTimestamp = itemObj.optLong("uploadedTimestamp", 0L),
                            source = source
                        )

                        val rawStatus = runCatching {
                            DownloadTaskStatus.valueOf(obj.optString("status", DownloadTaskStatus.PAUSED.name))
                        }.getOrDefault(DownloadTaskStatus.PAUSED)

                        if (rawStatus == DownloadTaskStatus.COMPLETED || rawStatus == DownloadTaskStatus.CANCELLED) {
                            continue
                        }

                        // Interrupted DOWNLOADING/QUEUED tasks restore as PAUSED so users decide when to resume
                        val restoredStatus = when (rawStatus) {
                            DownloadTaskStatus.FAILED -> DownloadTaskStatus.FAILED
                            else -> DownloadTaskStatus.PAUSED
                        }

                        val savedPartPath = obj.optString("partialFilePath", "").trim()
                        val partFile = savedPartPath.takeIf { it.isNotBlank() }?.let { File(it) }
                        val hasValidPart = partFile != null && partFile.exists() && partFile.length() > 0L
                        val realBytes = if (hasValidPart) partFile!!.length() else 0L
                        val savedTotal = obj.optLong("totalBytes", 0L).coerceAtLeast(0L)
                        val effectiveTotal = if (savedTotal >= realBytes) savedTotal else 0L
                        val effectivePct = if (hasValidPart && effectiveTotal > 0L) {
                            ((realBytes * 100L) / effectiveTotal).toInt().coerceIn(0, 99)
                        } else if (hasValidPart) {
                            obj.optInt("progressPercent", 0).coerceIn(1, 99)
                        } else {
                            0
                        }

                        if (hasValidPart) {
                            referencedPartPaths.add(partFile!!.absolutePath)
                        }

                        val statusMessage = when {
                            restoredStatus == DownloadTaskStatus.FAILED ->
                                obj.optString("statusMessage", "Download failed").ifBlank { "Download failed" }
                            hasValidPart -> {
                                val totalPart = if (effectiveTotal > 0L) " / ${MediaApiClient.formatSize(effectiveTotal)}" else ""
                                "Paused at $effectivePct% (${MediaApiClient.formatSize(realBytes)}$totalPart) — tap Resume"
                            }
                            else -> "Paused — tap Resume"
                        }

                        restored.add(
                            DownloadQueueTask(
                                taskId = taskId,
                                item = mediaItem,
                                format = obj.optString("format", "mp4").ifBlank { "mp4" },
                                qualityLabel = obj.optString("qualityLabel", "HD 720p").ifBlank { "HD 720p" },
                                status = restoredStatus,
                                progressPercent = effectivePct,
                                downloadedBytes = realBytes,
                                totalBytes = effectiveTotal,
                                partialFilePath = if (hasValidPart) partFile!!.absolutePath else "",
                                resumableUrl = if (hasValidPart) obj.optString("resumableUrl", "") else "",
                                resumableUserAgent = if (hasValidPart) obj.optString("resumableUserAgent", "") else "",
                                resumableContentType = if (hasValidPart) obj.optString("resumableContentType", "") else "",
                                statusMessage = statusMessage,
                                completedMedia = null,
                                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
                            )
                        )
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Failed to restore download queue: ${err.message}")
                }
            }

            // Clean up stale orphaned .part files that no longer belong to any persisted task
            runCatching {
                val offlineDir = File(context.filesDir, "offline_media")
                val now = System.currentTimeMillis()
                offlineDir.listFiles { f -> f.isFile && f.name.endsWith(".part") }?.forEach { file ->
                    val isReferenced = file.absolutePath in referencedPartPaths
                    val isStale = (now - file.lastModified()) > ORPHAN_PART_TTL_MS
                    if (!isReferenced && isStale) {
                        file.delete()
                    }
                }
            }

            if (restored.isNotEmpty()) {
                saveQueue(context, restored, forceDownloadingToPaused = true)
            } else if (target.exists()) {
                runCatching { target.delete() }
            }

            return restored
        }
    }
}
