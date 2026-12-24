package com.example.downloads

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.example.config.AppConfig
import com.example.diagnostics.DiagnosticsLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.resume

data class MuxVerificationStats(
    val trackCount: Int,
    val videoMime: String,
    val width: Int,
    val height: Int,
    val frameRate: Float,
    val durationUs: Long,
    val videoSampleCount: Int,
    val minDeltaUs: Long,
    val maxDeltaUs: Long,
    val hasBunchedPts: Boolean,
) {
    fun toLogSummary(): String {
        val durSec = durationUs / 1_000_000.0
        return "tracks=$trackCount mime=$videoMime ${width}x${height} fps=$frameRate " +
            "dur=${"%.2f".format(durSec)}s vSamples=$videoSampleCount " +
            "deltaUs=[$minDeltaUs..$maxDeltaUs] bunched=$hasBunchedPts"
    }
}

data class MuxOutcome(
    val outputFile: File,
    val engine: String,
    val stats: MuxVerificationStats?,
)

object Mp4MuxerHelper {

    private const val NEAR_ZERO_THRESHOLD_US = 250_000L // 0.25 s
    private const val BUNCHED_DELTA_THRESHOLD_US = 500L // <0.5 ms between sorted video frames indicates collapsed PTS

    /**
     * Pure helper: computes a safe shared starting offset across initial sample timestamps
     * so out-of-order H.264 B-frames right after an I-frame never shift below 0 µs.
     * If all scanned samples already start near 0 µs, returns 0L unchanged.
     */
    fun computeSafeStartOffsetUs(initialVideoPtsUs: List<Long>, initialAudioPtsUs: List<Long>): Long {
        val validSamples = (initialVideoPtsUs + initialAudioPtsUs).filter { it >= 0L }
        val minPts = validSamples.minOrNull() ?: return 0L
        return if (minPts <= NEAR_ZERO_THRESHOLD_US) 0L else minPts
    }

    /**
     * Pure helper: computes min/max inter-frame deltas across the sorted presentation timestamps
     * of the initial video frames (up to 30 frames) to detect collapsed/bunched timestamps
     * without misflagging valid out-of-order B-frame decode ordering.
     */
    fun analyzePtsDeltasUs(firstFramePtsUs: List<Long>): Triple<Long, Long, Boolean> {
        val validSorted = firstFramePtsUs.filter { it >= 0L }.sorted()
        if (validSorted.size < 2) return Triple(0L, 0L, false)
        var minDelta = Long.MAX_VALUE
        var maxDelta = 0L
        var bunchedCount = 0
        for (i in 1 until validSorted.size) {
            val delta = validSorted[i] - validSorted[i - 1]
            if (delta < minDelta) minDelta = delta
            if (delta > maxDelta) maxDelta = delta
            if (delta < BUNCHED_DELTA_THRESHOLD_US) bunchedCount++
        }
        if (minDelta == Long.MAX_VALUE) minDelta = 0L
        val bunched = bunchedCount >= 2 || (validSorted.size >= 5 && maxDelta < BUNCHED_DELTA_THRESHOLD_US)
        return Triple(minDelta, maxDelta, bunched)
    }

    /**
     * Losslessly muxes H.264/AVC video + AAC/mp4a audio temp files into a local seekable cacheDir MP4.
     *
     * Safeguards:
     * - ZERO destructive +1 µs video PTS clamping (preserves true out-of-order B-frame PTS).
     * - Scans initial ~30 samples per track for safe shared minStartUs offset so B-frames stay >= 0 µs.
     * - Chronologically interleaves video & audio samples (videoPts <= audioPts).
     * - Allocates >= 2 MB ByteBuffer and grows dynamically on IllegalArgumentException without truncating.
     * - Safely calls muxer.stop() and muxer.release() inside finally.
     * - Verifies output track timing and detects bunched PTS deltas.
     */
    fun muxAvcAndAac(
        videoFile: File,
        audioFile: File,
        outputFile: File,
    ): Result<MuxOutcome> = runCatching {
        if (outputFile.exists()) outputFile.delete()

        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var totalSamplesWritten = 0

        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            val videoTrackIdx = findTrackIndex(videoExtractor, "video/")
                ?: error("No video track found in temporary stream")
            val audioTrackIdx = findTrackIndex(audioExtractor, "audio/")
                ?: error("No audio track found in temporary stream")

            videoExtractor.selectTrack(videoTrackIdx)
            audioExtractor.selectTrack(audioTrackIdx)

            val videoFormat = videoExtractor.getTrackFormat(videoTrackIdx)
            val audioFormat = audioExtractor.getTrackFormat(audioTrackIdx)

            val startOffsetUs = computeSafeStartOffsetUs(
                scanInitialPts(videoFile, videoTrackIdx, AppConfig.MUXER_OFFSET_SCAN_FRAMES),
                scanInitialPts(audioFile, audioTrackIdx, AppConfig.MUXER_OFFSET_SCAN_FRAMES),
            )

            val maxVideoBuf = readMaxInputSize(videoFormat)
            val maxAudioBuf = readMaxInputSize(audioFormat)
            var currentBufferSize = maxOf(maxVideoBuf, maxAudioBuf, AppConfig.DEFAULT_MUXER_BUFFER_BYTES)

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            applyRotationIfPresent(muxer, videoFormat)

            val outVideoTrack = muxer.addTrack(videoFormat)
            val outAudioTrack = muxer.addTrack(audioFormat)
            muxer.start()
            muxerStarted = true

            var videoBuf = ByteBuffer.allocateDirect(currentBufferSize)
            var audioBuf = ByteBuffer.allocateDirect(currentBufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            var videoHasSample = advanceToValidSample(videoExtractor)
            var audioHasSample = advanceToValidSample(audioExtractor)

            while (videoHasSample || audioHasSample) {
                val videoPts = if (videoHasSample) (videoExtractor.sampleTime - startOffsetUs).coerceAtLeast(0L) else Long.MAX_VALUE
                val audioPts = if (audioHasSample) (audioExtractor.sampleTime - startOffsetUs).coerceAtLeast(0L) else Long.MAX_VALUE

                val writeVideo = videoHasSample && (!audioHasSample || videoPts <= audioPts)
                if (writeVideo) {
                    val (nextBuf, written) = readAndWriteSample(
                        extractor = videoExtractor,
                        muxer = muxer,
                        outputTrackIndex = outVideoTrack,
                        buffer = videoBuf,
                        bufferInfo = bufferInfo,
                        presentationTimeUs = videoPts,
                    )
                    videoBuf = nextBuf
                    if (videoBuf.capacity() > currentBufferSize) currentBufferSize = videoBuf.capacity()
                    if (written) totalSamplesWritten++
                    videoExtractor.advance()
                    videoHasSample = advanceToValidSample(videoExtractor)
                } else if (audioHasSample) {
                    val (nextBuf, written) = readAndWriteSample(
                        extractor = audioExtractor,
                        muxer = muxer,
                        outputTrackIndex = outAudioTrack,
                        buffer = audioBuf,
                        bufferInfo = bufferInfo,
                        presentationTimeUs = audioPts,
                    )
                    audioBuf = nextBuf
                    if (audioBuf.capacity() > currentBufferSize) currentBufferSize = audioBuf.capacity()
                    if (written) totalSamplesWritten++
                    audioExtractor.advance()
                    audioHasSample = advanceToValidSample(audioExtractor)
                }
            }

            if (totalSamplesWritten == 0) {
                error("No media samples were written to MP4 output")
            }
        } finally {
            if (muxerStarted && totalSamplesWritten > 0) {
                runCatching { muxer?.stop() }.onFailure {
                    DiagnosticsLogger.recordNonFatal("Mp4Muxer", "muxer.stop() threw", it)
                }
            }
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }

        val stats = verifyOutput(outputFile)
        if (stats != null) {
            DiagnosticsLogger.recordNonFatal(
                tag = "Mp4MuxerVerify",
                message = "engine=MediaMuxer ${stats.toLogSummary()}",
            )
            if (stats.hasBunchedPts) {
                error("Detected abnormally bunched video PTS deltas: ${stats.toLogSummary()}")
            }
        }
        if (!outputFile.exists() || outputFile.length() <= 0L) {
            error("Muxed MP4 output is missing or empty")
        }
        MuxOutcome(outputFile = outputFile, engine = "MediaMuxer", stats = stats)
    }

    /**
     * Lossless Media3 Transformer remux fallback using a parallel Composition of
     * two EditedMediaItemSequence tracks (video-only + audio-only temp files).
     *
     * Runs Transformer.start(...) strictly on Dispatchers.Main via suspendCancellableCoroutine
     * with cancellation cleanup. If ExportResult reports re-encoding (non-null encoder names),
     * deletes the output and returns failure so the caller falls back to progressive MP4.
     */
    @OptIn(UnstableApi::class)
    suspend fun remuxWithTransformer(
        context: Context,
        videoFile: File,
        audioFile: File,
        outputFile: File,
    ): Result<MuxOutcome> = withContext(Dispatchers.Main.immediate) {
        runCatching {
            if (outputFile.exists()) outputFile.delete()

            val videoEdited = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(videoFile)))
                .setRemoveAudio(true)
                .build()
            val audioEdited = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(audioFile)))
                .setRemoveVideo(true)
                .build()

            val videoSequence = EditedMediaItemSequence.Builder(listOf(videoEdited)).build()
            val audioSequence = EditedMediaItemSequence.Builder(listOf(audioEdited)).build()
            val composition = Composition.Builder(listOf(videoSequence, audioSequence)).build()

            val exportResult = suspendCancellableCoroutine<ExportResult> { cont ->
                val transformer = Transformer.Builder(context.applicationContext)
                    .addListener(
                        object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                if (cont.isActive) cont.resume(exportResult)
                            }

                            override fun onError(
                                composition: Composition,
                                exportResult: ExportResult,
                                exportException: ExportException,
                            ) {
                                if (cont.isActive) cont.resumeWith(Result.failure(exportException))
                            }
                        },
                    )
                    .build()

                cont.invokeOnCancellation {
                    runCatching { transformer.cancel() }
                    runCatching { if (outputFile.exists()) outputFile.delete() }
                }

                transformer.start(composition, outputFile.absolutePath)
            }

            // Strictly disallow silent re-encoding so long downloads never transcode on CPU/battery
            val wasReencoded = exportResult.videoEncoderName != null || exportResult.audioEncoderName != null
            if (wasReencoded) {
                runCatching { outputFile.delete() }
                error(
                    "Transformer attempted re-encoding (vEnc=${exportResult.videoEncoderName}, aEnc=${exportResult.audioEncoderName}); falling back to progressive MP4",
                )
            }

            val stats = withContext(Dispatchers.IO) { verifyOutput(outputFile) }
            if (stats != null) {
                DiagnosticsLogger.recordNonFatal(
                    tag = "Mp4MuxerVerify",
                    message = "engine=Media3Transformer ${stats.toLogSummary()}",
                )
                if (stats.hasBunchedPts) {
                    runCatching { outputFile.delete() }
                    error("Transformer output reported bunched video PTS: ${stats.toLogSummary()}")
                }
            }
            if (!outputFile.exists() || outputFile.length() <= 0L) {
                error("Transformer output is missing or empty")
            }
            MuxOutcome(outputFile = outputFile, engine = "Media3Transformer", stats = stats)
        }
    }

    /**
     * Post-mux inspection using MediaExtractor: logs track count, video MIME, resolution,
     * frame rate, duration, total video sample count, and min/max PTS deltas across first 30 frames.
     */
    fun verifyOutput(outputFile: File): MuxVerificationStats? {
        if (!outputFile.exists() || outputFile.length() <= 0L) return null
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(outputFile.absolutePath)
            val trackCount = extractor.trackCount
            val videoTrackIdx = findTrackIndex(extractor, "video/") ?: return null
            val vFormat = extractor.getTrackFormat(videoTrackIdx)
            val mime = vFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            val width = if (vFormat.containsKey(MediaFormat.KEY_WIDTH)) vFormat.getInteger(MediaFormat.KEY_WIDTH) else 0
            val height = if (vFormat.containsKey(MediaFormat.KEY_HEIGHT)) vFormat.getInteger(MediaFormat.KEY_HEIGHT) else 0
            val fps = readFrameRate(vFormat)
            val durationUs = if (vFormat.containsKey(MediaFormat.KEY_DURATION)) vFormat.getLong(MediaFormat.KEY_DURATION) else 0L

            extractor.selectTrack(videoTrackIdx)
            var sampleCount = 0
            val first30Pts = ArrayList<Long>(30)
            while (true) {
                val samplePts = extractor.sampleTime
                if (samplePts < 0L) break
                if (first30Pts.size < 30) first30Pts.add(samplePts)
                sampleCount++
                if (!extractor.advance()) break
            }
            val (minDelta, maxDelta, bunched) = analyzePtsDeltasUs(first30Pts)
            MuxVerificationStats(
                trackCount = trackCount,
                videoMime = mime,
                width = width,
                height = height,
                frameRate = fps,
                durationUs = durationUs,
                videoSampleCount = sampleCount,
                minDeltaUs = minDelta,
                maxDeltaUs = maxDelta,
                hasBunchedPts = bunched,
            )
        } catch (t: Throwable) {
            DiagnosticsLogger.recordNonFatal("Mp4MuxerVerify", "Verification failed for ${outputFile.name}", t)
            null
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun scanInitialPts(file: File, trackIdx: Int, maxFrames: Int): List<Long> {
        val scanner = MediaExtractor()
        val ptsList = ArrayList<Long>(maxFrames)
        return try {
            scanner.setDataSource(file.absolutePath)
            scanner.selectTrack(trackIdx)
            while (ptsList.size < maxFrames) {
                val pts = scanner.sampleTime
                if (pts >= 0L) {
                    ptsList.add(pts)
                }
                if (!scanner.advance()) break
            }
            ptsList
        } catch (_: Throwable) {
            ptsList
        } finally {
            runCatching { scanner.release() }
        }
    }

    private fun advanceToValidSample(extractor: MediaExtractor): Boolean {
        while (extractor.sampleTrackIndex >= 0) {
            val pts = extractor.sampleTime
            if (pts >= 0L) return true
            if (!extractor.advance()) return false
        }
        return false
    }

    private fun readAndWriteSample(
        extractor: MediaExtractor,
        muxer: MediaMuxer,
        outputTrackIndex: Int,
        buffer: ByteBuffer,
        bufferInfo: MediaCodec.BufferInfo,
        presentationTimeUs: Long,
    ): Pair<ByteBuffer, Boolean> {
        var activeBuffer = buffer
        var sampleSize: Int
        var attempts = 0

        while (true) {
            activeBuffer.clear()
            sampleSize = try {
                extractor.readSampleData(activeBuffer, 0)
            } catch (iae: IllegalArgumentException) {
                attempts++
                if (attempts > 4) throw iae
                val grownSize = (activeBuffer.capacity() * 2).coerceAtMost(16 * 1024 * 1024)
                activeBuffer = ByteBuffer.allocateDirect(grownSize)
                continue
            }
            break
        }

        if (sampleSize <= 0) return activeBuffer to false

        val extractorFlags = extractor.sampleFlags
        var codecFlags = 0
        if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
            codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
            codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        }

        bufferInfo.offset = 0
        bufferInfo.size = sampleSize
        bufferInfo.presentationTimeUs = presentationTimeUs
        bufferInfo.flags = codecFlags

        muxer.writeSampleData(outputTrackIndex, activeBuffer, bufferInfo)
        return activeBuffer to true
    }

    private fun applyRotationIfPresent(muxer: MediaMuxer, videoFormat: MediaFormat) {
        if (videoFormat.containsKey(MediaFormat.KEY_ROTATION)) {
            runCatching {
                val rotation = videoFormat.getInteger(MediaFormat.KEY_ROTATION)
                if (rotation in setOf(0, 90, 180, 270)) {
                    muxer.setOrientationHint(rotation)
                }
            }
        }
    }

    private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(mimePrefix)) return i
        }
        return null
    }

    private fun readMaxInputSize(format: MediaFormat): Int {
        return runCatching {
            if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(128 * 1024)
            } else {
                AppConfig.DEFAULT_MUXER_BUFFER_BYTES
            }
        }.getOrDefault(AppConfig.DEFAULT_MUXER_BUFFER_BYTES)
    }

    private fun readFrameRate(format: MediaFormat): Float {
        return runCatching {
            if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat()
            } else {
                0f
            }
        }.getOrDefault(0f)
    }
}
