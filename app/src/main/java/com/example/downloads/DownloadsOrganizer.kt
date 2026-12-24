package com.example.downloads

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.example.config.AppConfig
import com.example.data.local.DownloadEntity
import com.example.data.preferences.PreferencesManager
import com.example.data.repository.LumenRepository
import com.example.diagnostics.DiagnosticsLogger
import com.example.model.DownloadStatus
import com.example.model.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class OrganizerPlannedAction(
    val entity: DownloadEntity,
    val targetSubfolder: String?,
    val targetFileName: String,
    val needsMove: Boolean,
    val needsRename: Boolean,
    val isMissingOnDisk: Boolean,
    val isCurrentlyPlaying: Boolean,
)

data class OrganizerDryRunReport(
    val actions: List<OrganizerPlannedAction>,
    val playlistToMoveCount: Int,
    val standaloneAlreadyCleanCount: Int,
    val extensionFixCount: Int,
    val brokenEntriesCount: Int,
    val skippedPlayingCount: Int,
) {
    val totalPendingChanges: Int
        get() = actions.count { (it.needsMove || it.needsRename) && !it.isMissingOnDisk && !it.isCurrentlyPlaying }
}

data class OrganizerProgress(
    val current: Int,
    val total: Int,
    val currentTitle: String,
)

data class OrganizerSummary(
    val movedCount: Int,
    val renamedCount: Int,
    val removedBrokenCount: Int,
    val skippedCount: Int,
    val errorCount: Int,
    val skippedPlayingTitles: List<String>,
    val errorMessages: List<String>,
    val completedAtFormatted: String,
) {
    fun toDisplayMessage(): String {
        return buildString {
            append("Moved $movedCount, renamed $renamedCount, removed $removedBrokenCount, skipped $skippedCount")
            if (errorCount > 0) append(" ($errorCount failed)")
            append(" · $completedAtFormatted")
        }
    }
}

data class MoveBatchResult(
    val movedCount: Int,
    val failedCount: Int,
    val skippedPlayingTitles: List<String>,
)

class DownloadsOrganizer(
    private val context: Context,
    private val repository: LumenRepository,
    private val preferencesManager: PreferencesManager,
) {
    private val defaultDownloadDir: File by lazy {
        File(context.getExternalFilesDir(null) ?: context.filesDir, AppConfig.DEFAULT_DOWNLOADS_DIR)
            .apply { mkdirs() }
    }

    companion object {
        /**
         * Pure helper: fixes missing, wrong, or doubled extensions (e.g., ".mp4.mp4", ".m4a.mp4", no extension).
         */
        fun normalizeMediaFileName(
            currentFileName: String,
            title: String,
            channelName: String,
            isAudioOnly: Boolean,
        ): String {
            val desiredExt = if (isAudioOnly) "m4a" else "mp4"
            val fallbackBase = "${FormatUtils.sanitizeFileName(title, 65)} - ${FormatUtils.sanitizeFileName(channelName, 32)}"
            var stem = currentFileName.trim().ifBlank { fallbackBase }
            val extRegex = Regex("(?i)(\\.(mp4|m4a|mkv|webm|mp3))+$")
            stem = stem.replace(extRegex, "").trim().trimEnd('.')
            val sanitizedStem = FormatUtils.sanitizeFileName(stem.ifBlank { fallbackBase }, 96)
            return "$sanitizedStem.$desiredExt"
        }

        /**
         * Pure helper: deduplicates colliding filenames using " (2)", " (3)", ... before the extension.
         */
        fun deduplicateFileName(
            desiredName: String,
            existingNamesLower: Set<String>,
        ): String {
            if (desiredName.lowercase(Locale.US) !in existingNamesLower) return desiredName
            val dotIdx = desiredName.lastIndexOf('.')
            val stem = if (dotIdx > 0) desiredName.substring(0, dotIdx) else desiredName
            val ext = if (dotIdx > 0) desiredName.substring(dotIdx) else ""
            var counter = 2
            while (counter < 9999) {
                val candidate = "$stem ($counter)$ext"
                if (candidate.lowercase(Locale.US) !in existingNamesLower) return candidate
                counter++
            }
            return "${stem}_${System.currentTimeMillis()}$ext"
        }

        /**
         * Pure helper: checks whether a child folder name represents a real child playlist subfolder
         * and NEVER the root download folder itself.
         */
        fun isSafeChildSubfolderName(subfolderName: String?): Boolean {
            if (subfolderName.isNullOrBlank()) return false
            val trimmed = subfolderName.trim()
            return trimmed != "." && trimmed != ".." && !trimmed.contains('/') && !trimmed.contains('\\')
        }

        /**
         * Pure helper: builds a dry-run report from download entities and pluggable existence check.
         */
        fun buildDryRunReport(
            completedDownloads: List<DownloadEntity>,
            activePlayingUri: String?,
            existsCheck: (DownloadEntity) -> Boolean,
        ): OrganizerDryRunReport {
            var playlistToMove = 0
            var standaloneClean = 0
            var extFixes = 0
            var brokenCount = 0
            var skippedPlaying = 0

            val actions = completedDownloads.map { entity ->
                val exists = existsCheck(entity)
                val isPlaying = !activePlayingUri.isNullOrBlank() &&
                    !entity.fileUri.isNullOrBlank() &&
                    entity.fileUri == activePlayingUri

                val targetSubfolder = if (!entity.playlistId.isNullOrBlank()) {
                    val plName = entity.playlistName?.takeIf { it.isNotBlank() } ?: entity.subfolderName ?: "Offline Playlist"
                    FormatUtils.sanitizeFileName(plName, 60)
                } else {
                    null
                }

                val targetFileName = normalizeMediaFileName(
                    currentFileName = entity.fileName,
                    title = entity.title,
                    channelName = entity.channelName,
                    isAudioOnly = entity.isAudioOnly,
                )

                val currentSub = entity.subfolderName?.takeIf { it.isNotBlank() }
                val needsMove = currentSub != targetSubfolder
                val needsRename = entity.fileName != targetFileName

                when {
                    !exists -> brokenCount++
                    isPlaying -> skippedPlaying++
                    needsMove && targetSubfolder != null -> playlistToMove++
                    !needsMove && targetSubfolder == null && !needsRename -> standaloneClean++
                }
                if (exists && !isPlaying && needsRename) extFixes++

                OrganizerPlannedAction(
                    entity = entity,
                    targetSubfolder = targetSubfolder,
                    targetFileName = targetFileName,
                    needsMove = needsMove,
                    needsRename = needsRename,
                    isMissingOnDisk = !exists,
                    isCurrentlyPlaying = isPlaying,
                )
            }

            return OrganizerDryRunReport(
                actions = actions,
                playlistToMoveCount = playlistToMove,
                standaloneAlreadyCleanCount = standaloneClean,
                extensionFixCount = extFixes,
                brokenEntriesCount = brokenCount,
                skippedPlayingCount = skippedPlaying,
            )
        }

        private fun formatNowTimestamp(): String {
            return SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(Date())
        }
    }

    suspend fun scanDryRun(activePlayingUri: String?): OrganizerDryRunReport = withContext(Dispatchers.IO) {
        val completed = repository.getCompletedDownloads()
        buildDryRunReport(
            completedDownloads = completed,
            activePlayingUri = activePlayingUri,
            existsCheck = { entity -> checkBackingFileExists(entity.fileUri) },
        )
    }

    suspend fun verifyFiles(downloads: List<DownloadEntity>): Pair<Int, Int> = withContext(Dispatchers.IO) {
        var valid = 0
        var missing = 0
        downloads.forEach { entry ->
            if (checkBackingFileExists(entry.fileUri)) valid++ else missing++
        }
        valid to missing
    }

    suspend fun executePlan(
        report: OrganizerDryRunReport,
        removeBrokenEntries: Boolean,
        shouldCancel: () -> Boolean,
        onProgress: (OrganizerProgress) -> Unit,
    ): OrganizerSummary = withContext(Dispatchers.IO) {
        val prefs = preferencesManager.preferences.first()
        val configuredTreeUri = prefs.downloadFolderUri

        val workItems = report.actions.filter {
            (it.needsMove || it.needsRename) && !it.isMissingOnDisk && !it.isCurrentlyPlaying
        }
        val totalWork = workItems.size

        var movedCount = 0
        var renamedCount = 0
        var removedBrokenCount = 0
        var skippedCount = 0
        var errorCount = 0
        val skippedPlayingTitles = mutableListOf<String>()
        val errorMessages = mutableListOf<String>()
        val leftoverSubfolders = mutableSetOf<String>()
        val touchedOldTreeUris = mutableSetOf<String>()

        report.actions.filter { it.isCurrentlyPlaying }.forEach {
            skippedPlayingTitles.add(it.entity.title)
            skippedCount++
        }

        for ((index, action) in workItems.withIndex()) {
            if (shouldCancel()) {
                skippedCount += (totalWork - index)
                break
            }
            val entity = action.entity
            onProgress(OrganizerProgress(current = index + 1, total = totalWork, currentTitle = entity.title))

            val result = relocateSingleDownload(
                entity = entity,
                targetSubfolder = action.targetSubfolder,
                desiredFileName = action.targetFileName,
                targetPlaylistId = entity.playlistId,
                targetPlaylistName = entity.playlistName,
                fallbackTreeUri = entity.treeUri ?: configuredTreeUri,
            )

            if (result.isSuccess) {
                val (newUri, newTreeUri, finalName) = result.getOrThrow()
                if (action.needsMove) {
                    movedCount++
                    entity.subfolderName?.takeIf { isSafeChildSubfolderName(it) }?.let { leftoverSubfolders.add(it) }
                    if (!entity.treeUri.isNullOrBlank() && entity.treeUri != newTreeUri) {
                        touchedOldTreeUris.add(entity.treeUri)
                    }
                }
                if (action.needsRename || finalName != entity.fileName) {
                    renamedCount++
                }
                // Commit Room atomically ONLY after target verified on disk
                repository.commitDownloadLocationUpdate(
                    videoId = entity.videoId,
                    fileUri = newUri,
                    treeUri = newTreeUri,
                    subfolderName = action.targetSubfolder,
                    playlistId = entity.playlistId,
                    playlistName = entity.playlistName,
                    fileName = finalName,
                )
            } else {
                errorCount++
                val err = result.exceptionOrNull()
                errorMessages.add("${entity.title}: ${err?.localizedMessage ?: "Move failed"}")
                DiagnosticsLogger.recordNonFatal(
                    tag = "DownloadsOrganizer",
                    message = "Failed organizing ${entity.videoId} (${entity.fileName})",
                    throwable = err,
                )
            }
        }

        // Optional cleanup of broken DB-only entries whose backing file was deleted externally
        // NEVER deletes any actual media files
        if (removeBrokenEntries && !shouldCancel()) {
            val brokenIds = report.actions.filter { it.isMissingOnDisk }.map { it.entity.videoId }
            if (brokenIds.isNotEmpty()) {
                repository.deleteDownloadsByIds(brokenIds)
                removedBrokenCount = brokenIds.size
                report.actions.filter { it.isMissingOnDisk }.forEach { act ->
                    act.entity.treeUri?.let { touchedOldTreeUris.add(it) }
                    act.entity.subfolderName?.takeIf { isSafeChildSubfolderName(it) }?.let { leftoverSubfolders.add(it) }
                }
            }
        }

        // Clean up empty leftover child playlist subfolders (STRICTLY never deletes root folder)
        cleanupEmptyChildSubfolders(leftoverSubfolders, configuredTreeUri)
        touchedOldTreeUris.forEach { maybeReleaseOldTreePermission(it, configuredTreeUri) }

        OrganizerSummary(
            movedCount = movedCount,
            renamedCount = renamedCount,
            removedBrokenCount = removedBrokenCount,
            skippedCount = skippedCount,
            errorCount = errorCount,
            skippedPlayingTitles = skippedPlayingTitles,
            errorMessages = errorMessages,
            completedAtFormatted = formatNowTimestamp(),
        )
    }

    /**
     * Moves selected completed downloads into a playlist subfolder (or back to root when targetPlaylistId is null).
     * Skips any item currently playing.
     */
    suspend fun moveDownloadsToPlaylist(
        entities: List<DownloadEntity>,
        targetPlaylistId: String?,
        targetPlaylistName: String?,
        activePlayingUri: String?,
    ): MoveBatchResult = withContext(Dispatchers.IO) {
        val prefs = preferencesManager.preferences.first()
        val configuredTreeUri = prefs.downloadFolderUri
        val targetSubfolder = if (!targetPlaylistId.isNullOrBlank() && !targetPlaylistName.isNullOrBlank()) {
            FormatUtils.sanitizeFileName(targetPlaylistName, 60)
        } else {
            null
        }

        var moved = 0
        var failed = 0
        val skippedPlaying = mutableListOf<String>()
        val leftoverSubs = mutableSetOf<String>()

        for (entity in entities) {
            if (!activePlayingUri.isNullOrBlank() && entity.fileUri == activePlayingUri) {
                skippedPlaying.add(entity.title)
                continue
            }
            val cleanName = normalizeMediaFileName(
                currentFileName = entity.fileName,
                title = entity.title,
                channelName = entity.channelName,
                isAudioOnly = entity.isAudioOnly,
            )
            val res = relocateSingleDownload(
                entity = entity,
                targetSubfolder = targetSubfolder,
                desiredFileName = cleanName,
                targetPlaylistId = targetPlaylistId,
                targetPlaylistName = targetPlaylistName,
                fallbackTreeUri = entity.treeUri ?: configuredTreeUri,
            )
            if (res.isSuccess) {
                val (newUri, newTreeUri, finalName) = res.getOrThrow()
                entity.subfolderName?.takeIf { isSafeChildSubfolderName(it) && it != targetSubfolder }?.let {
                    leftoverSubs.add(it)
                }
                repository.commitDownloadLocationUpdate(
                    videoId = entity.videoId,
                    fileUri = newUri,
                    treeUri = newTreeUri,
                    subfolderName = targetSubfolder,
                    playlistId = targetPlaylistId,
                    playlistName = targetPlaylistName,
                    fileName = finalName,
                )
                moved++
            } else {
                failed++
                DiagnosticsLogger.recordNonFatal(
                    tag = "DownloadsOrganizer",
                    message = "Batch move failed for ${entity.videoId}",
                    throwable = res.exceptionOrNull(),
                )
            }
        }

        cleanupEmptyChildSubfolders(leftoverSubs, configuredTreeUri)
        MoveBatchResult(movedCount = moved, failedCount = failed, skippedPlayingTitles = skippedPlaying)
    }

    private fun checkBackingFileExists(fileUriStr: String?): Boolean {
        if (fileUriStr.isNullOrBlank()) return false
        return runCatching {
            if (fileUriStr.startsWith("content://")) {
                val uri = Uri.parse(fileUriStr)
                val doc = DocumentFile.fromSingleUri(context, uri)
                doc != null && doc.exists() && doc.length() > 0L
            } else {
                val file = File(fileUriStr.removePrefix("file://"))
                file.exists() && file.length() > 0L
            }
        }.getOrDefault(false)
    }

    private fun relocateSingleDownload(
        entity: DownloadEntity,
        targetSubfolder: String?,
        desiredFileName: String,
        targetPlaylistId: String?,
        targetPlaylistName: String?,
        fallbackTreeUri: String?,
    ): Result<Triple<String, String?, String>> = runCatching {
        val srcUriStr = entity.fileUri ?: error("Missing file URI")

        // Case A: SAF content:// URI
        if (srcUriStr.startsWith("content://")) {
            val srcUri = Uri.parse(srcUriStr)
            val treeStr = entity.treeUri ?: fallbackTreeUri
                ?: error("Missing SAF tree URI for document move")
            val treeUri = Uri.parse(treeStr)
            val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                ?: error("SAF root folder unavailable")
            val dstDir = if (!targetSubfolder.isNullOrBlank()) {
                rootDoc.findFile(targetSubfolder)?.takeIf { it.isDirectory }
                    ?: rootDoc.createDirectory(targetSubfolder)
                    ?: error("Could not create SAF subfolder \"$targetSubfolder\"")
            } else {
                rootDoc
            }

            val existingNamesLower = dstDir.listFiles()
                .filter { it.uri != srcUri }
                .mapNotNull { it.name?.lowercase(Locale.US) }
                .toSet()
            val finalFileName = deduplicateFileName(desiredFileName, existingNamesLower)

            val srcParentUri = resolveImmediateParentUri(srcUri, rootDoc, entity.subfolderName)
            val sameDir = srcParentUri == dstDir.uri

            // In-place rename only
            if (sameDir) {
                val renamedUri = runCatching {
                    DocumentsContract.renameDocument(context.contentResolver, srcUri, finalFileName)
                }.getOrNull() ?: error("SAF rename failed for ${entity.fileName}")
                return@runCatching Triple(renamedUri.toString(), treeStr, finalFileName)
            }

            // Try native DocumentsContract.moveDocument strictly when same authority AND FLAG_SUPPORTS_MOVE
            val canNativeMove = srcParentUri != null &&
                srcUri.authority == dstDir.uri.authority &&
                supportsDocumentFlag(srcUri, DocumentsContract.Document.FLAG_SUPPORTS_MOVE)

            if (canNativeMove && srcParentUri != null) {
                val movedUri = runCatching {
                    DocumentsContract.moveDocument(context.contentResolver, srcUri, srcParentUri, dstDir.uri)
                }.getOrNull()
                if (movedUri != null) {
                    var capturedUri = movedUri
                    val currentName = DocumentFile.fromSingleUri(context, capturedUri)?.name
                    if (currentName != null && currentName != finalFileName) {
                        runCatching {
                            DocumentsContract.renameDocument(context.contentResolver, capturedUri, finalFileName)
                        }.getOrNull()?.let { capturedUri = it }
                    }
                    return@runCatching Triple(capturedUri.toString(), treeStr, finalFileName)
                }
            }

            // Fallback: 64 KB buffered stream copy -> flush/close -> verify exact non-zero size -> delete original
            val srcSize = DocumentFile.fromSingleUri(context, srcUri)?.length() ?: -1L
            val created = dstDir.createFile("application/octet-stream", finalFileName)
                ?: error("Could not create target SAF file")
            var targetUri = created.uri
            if (created.name != finalFileName) {
                runCatching {
                    DocumentsContract.renameDocument(context.contentResolver, targetUri, finalFileName)
                }.getOrNull()?.let { targetUri = it }
            }

            var bytesCopied = 0L
            context.contentResolver.openInputStream(srcUri)?.use { input ->
                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    val buf = ByteArray(AppConfig.ORGANIZER_COPY_BUFFER_BYTES)
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        out.write(buf, 0, read)
                        bytesCopied += read
                    }
                    out.flush()
                } ?: error("Cannot open destination SAF output stream")
            } ?: error("Cannot open source SAF input stream")

            val verifiedSize = DocumentFile.fromSingleUri(context, targetUri)?.length() ?: bytesCopied
            val sizeMatches = bytesCopied > 0L && (srcSize <= 0L || (verifiedSize == srcSize && bytesCopied == srcSize))
            if (!sizeMatches) {
                runCatching { DocumentFile.fromSingleUri(context, targetUri)?.delete() }
                error("Copy verification failed (src=$srcSize, copied=$bytesCopied, dst=$verifiedSize)")
            }

            // Only delete original AFTER verified copy
            runCatching { DocumentFile.fromSingleUri(context, srcUri)?.delete() }
            Triple(targetUri.toString(), treeStr, finalFileName)
        } else {
            // Case B: Local filesystem path
            val srcFile = File(srcUriStr.removePrefix("file://"))
            if (!srcFile.exists() || srcFile.length() <= 0L) {
                error("Source file missing or empty")
            }
            val dstDir = if (!targetSubfolder.isNullOrBlank()) {
                File(defaultDownloadDir, targetSubfolder).apply { mkdirs() }
            } else {
                defaultDownloadDir.apply { mkdirs() }
            }
            val existingNamesLower = dstDir.listFiles()
                ?.filter { it.absolutePath != srcFile.absolutePath }
                ?.map { it.name.lowercase(Locale.US) }
                ?.toSet()
                .orEmpty()
            val finalFileName = deduplicateFileName(desiredFileName, existingNamesLower)
            val dstFile = File(dstDir, finalFileName)

            if (srcFile.absolutePath == dstFile.absolutePath) {
                return@runCatching Triple(dstFile.absolutePath, null, finalFileName)
            }

            // Fast rename on same volume; else 64 KB copy + flush + byte verify + delete
            val renamed = runCatching { srcFile.renameTo(dstFile) }.getOrDefault(false)
            if (renamed && dstFile.exists() && dstFile.length() > 0L) {
                return@runCatching Triple(dstFile.absolutePath, null, finalFileName)
            }

            val expectedSize = srcFile.length()
            FileInputStream(srcFile).use { input ->
                FileOutputStream(dstFile).use { out ->
                    input.copyTo(out, AppConfig.ORGANIZER_COPY_BUFFER_BYTES)
                    out.flush()
                }
            }
            if (!dstFile.exists() || dstFile.length() != expectedSize || dstFile.length() <= 0L) {
                runCatching { dstFile.delete() }
                error("Local copy verification failed (expected=$expectedSize, actual=${dstFile.length()})")
            }
            runCatching { srcFile.delete() }
            Triple(dstFile.absolutePath, null, finalFileName)
        }
    }

    /**
     * Resolves the file's actual immediate parent document URI so DocumentsContract.moveDocument
     * never blindly passes the tree root when a file lives inside a child subfolder.
     */
    private fun resolveImmediateParentUri(
        srcUri: Uri,
        rootDoc: DocumentFile,
        recordedSubfolderName: String?,
    ): Uri? {
        if (!recordedSubfolderName.isNullOrBlank() && isSafeChildSubfolderName(recordedSubfolderName)) {
            val childDir = rootDoc.findFile(recordedSubfolderName)?.takeIf { it.isDirectory }
            if (childDir != null) {
                val found = childDir.listFiles().any { it.uri == srcUri }
                if (found) return childDir.uri
            }
        }
        // Check direct children of root
        val inRoot = rootDoc.listFiles().any { it.uri == srcUri }
        if (inRoot) return rootDoc.uri

        // Scan immediate child directories if subfolder metadata was missing/stale
        rootDoc.listFiles().filter { it.isDirectory }.forEach { dir ->
            val inside = runCatching { dir.listFiles().any { it.uri == srcUri } }.getOrDefault(false)
            if (inside) return dir.uri
        }
        return null
    }

    private fun supportsDocumentFlag(uri: Uri, flag: Int): Boolean {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(DocumentsContract.Document.COLUMN_FLAGS),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val colIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)
                    if (colIdx >= 0) {
                        val flags = cursor.getInt(colIdx)
                        return@runCatching (flags and flag) != 0
                    }
                }
                false
            } ?: false
        }.getOrDefault(false)
    }

    /**
     * Deletes empty leftover playlist subfolders ONLY — strictly guards against ever deleting
     * the user's configured root download folder itself.
     */
    private fun cleanupEmptyChildSubfolders(
        subfolderNames: Set<String>,
        configuredTreeUri: String?,
    ) {
        subfolderNames.forEach { name ->
            if (!isSafeChildSubfolderName(name)) return@forEach
            runCatching {
                val localChild = File(defaultDownloadDir, name)
                if (localChild.exists() &&
                    localChild.isDirectory &&
                    localChild.parentFile?.canonicalPath == defaultDownloadDir.canonicalPath &&
                    localChild.canonicalPath != defaultDownloadDir.canonicalPath &&
                    localChild.listFiles().isNullOrEmpty()
                ) {
                    localChild.delete()
                }
            }
            if (!configuredTreeUri.isNullOrBlank()) {
                runCatching {
                    val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(configuredTreeUri)) ?: return@runCatching
                    val rootDocId = runCatching { DocumentsContract.getDocumentId(rootDoc.uri) }.getOrNull()
                    val subDoc = rootDoc.findFile(name)?.takeIf { it.isDirectory } ?: return@runCatching
                    val subDocId = runCatching { DocumentsContract.getDocumentId(subDoc.uri) }.getOrNull()
                    if (subDoc.uri != rootDoc.uri && subDocId != rootDocId && subDoc.listFiles().isEmpty()) {
                        subDoc.delete()
                    }
                }
            }
        }
    }

    private suspend fun maybeReleaseOldTreePermission(oldTreeUri: String, currentTreeUri: String?) {
        if (oldTreeUri.isBlank() || oldTreeUri == currentTreeUri) return
        val remaining = repository.countDownloadsUsingTreeUri(oldTreeUri)
        if (remaining == 0) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.releasePersistableUriPermission(Uri.parse(oldTreeUri), flags)
            }
        }
    }
}
