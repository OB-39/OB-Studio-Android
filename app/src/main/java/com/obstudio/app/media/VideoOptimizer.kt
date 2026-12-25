package com.obstudio.app.media

import android.content.Context
import android.media.MediaCodecInfo
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Crop
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Codec
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.obstudio.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

class MediaOptimizationException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

/**
 * Moteur d'optimisation vidéo basé sur AndroidX Media3 Transformer (accélération matérielle).
 *
 * Fonctionnalités :
 * - 4 presets (Master Statut HD, Full HD Pro, HD Équilibré, Personnalisé 1–8 Mbps)
 * - Normalisation 4K / 60 fps / HDR vers 1080p max / 30 fps constant / SDR
 * - Suppression automatique des bandes noires (letterbox / pillarbox)
 * - Pré-filtre GPU léger (débruitage + micro-netteté) calibré pour Statuts WhatsApp (~3,1 Mo)
 * - Préservation du ratio (vertical, horizontal, carré) ou recadrage centré 9:16
 * - Découpage automatique séquentiel en segments de 30 s ou 60 s
 * - Suivi de progression réel via Transformer.ProgressHolder + annulation propre
 * - Repli matériel automatique si l'encodeur rejette le profil initial
 */
@OptIn(UnstableApi::class)
class VideoOptimizer(
    private val context: Context,
    private val cacheManager: CacheManager,
    private val mediaInfoReader: MediaInfoReader
) {

    private data class ResolvedVideoProfile(
        val targetWidth: Int,
        val targetHeight: Int,
        val videoBitrateBps: Int,
        val audioBitrateBps: Int,
        val bitrateMode: Int,
        val iFrameIntervalSeconds: Float,
        val removeAudio: Boolean,
        val hdrMode: Int,
        val isFallback: Boolean
    )

    suspend fun optimize(
        request: VideoOptimizationRequest,
        onProgress: (OptimizationProgress) -> Unit
    ): OptimizationResult {
        val source = request.source
        val durationMs = (source.durationMs ?: 0L).coerceAtLeast(1_000L)

        // Nettoyage préventif des exports précédents dans cacheDir
        withContext(Dispatchers.IO) {
            cacheManager.cleanupExcept()
        }

        val segments = MediaGeometry.computeVideoSegments(durationMs, request.splitMode)
        val totalSegments = segments.size

        // Détection optionnelle des bandes noires avant de calculer les dimensions de sortie
        val detectedCrop = if (request.autoCropBlackBars) {
            onProgress(
                OptimizationProgress(
                    fraction = 0.01f,
                    stageMessage = context.getString(R.string.processing_step_detecting_bars),
                    currentSegment = 1,
                    totalSegments = totalSegments,
                    usedFallback = false
                )
            )
            LetterboxDetector.detect(context, source.uri, durationMs)
        } else {
            DetectedContentCrop()
        }

        val primaryProfile = buildPrimaryProfile(request, detectedCrop)

        // Vérification de l'espace disque disponible avant encodage
        when (val storage = cacheManager.checkStorageForVideo(
            durationMs = durationMs,
            targetBitrateBps = primaryProfile.videoBitrateBps,
            inputSizeBytes = source.sizeBytes
        )) {
            is StorageCheckResult.Insufficient -> {
                throw MediaOptimizationException(
                    context.getString(
                        R.string.error_insufficient_storage,
                        FormatUtils.formatFileSize(storage.availableBytes),
                        FormatUtils.formatFileSize(storage.requiredBytes)
                    )
                )
            }
            is StorageCheckResult.Ok -> Unit
        }

        val generatedFiles = mutableListOf<File>()
        val outputs = mutableListOf<OptimizedOutputFile>()
        var anyFallbackUsed = false
        val startedAtMs = SystemClock.elapsedRealtime()

        onProgress(
            OptimizationProgress(
                fraction = 0.04f,
                stageMessage = context.getString(R.string.processing_step_preparing),
                currentSegment = 1,
                totalSegments = totalSegments,
                usedFallback = false
            )
        )

        try {
            segments.forEachIndexed { index, range ->
                currentCoroutineContext().ensureActive()
                val segNumber = index + 1
                val prefix = if (totalSegments > 1) {
                    "OBStudio_VID_part${segNumber}"
                } else {
                    "OBStudio_VID"
                }
                val outputFile = cacheManager.createOutputFile(prefix, "mp4")
                generatedFiles += outputFile

                val stageLabel = if (totalSegments > 1) {
                    context.getString(R.string.processing_step_encoding_segment, segNumber, totalSegments)
                } else {
                    context.getString(R.string.processing_step_encoding_video)
                }

                val usedFallbackForSegment = exportSegmentWithFallback(
                    request = request,
                    segmentRange = range,
                    hasClipping = totalSegments > 1,
                    outputFile = outputFile,
                    primaryProfile = primaryProfile,
                    detectedCrop = detectedCrop
                ) { segFraction, isFallback ->
                    val globalFraction = ((index + segFraction) / totalSegments.toFloat())
                        .coerceIn(0.04f, 0.96f)
                    val elapsed = SystemClock.elapsedRealtime() - startedAtMs
                    val etaMs = if (globalFraction > 0.08f && elapsed > 1_200L) {
                        ((elapsed / globalFraction) * (1f - globalFraction)).toLong()
                    } else {
                        null
                    }
                    onProgress(
                        OptimizationProgress(
                            fraction = globalFraction,
                            stageMessage = if (isFallback) {
                                context.getString(R.string.processing_step_fallback)
                            } else {
                                stageLabel
                            },
                            currentSegment = segNumber,
                            totalSegments = totalSegments,
                            usedFallback = anyFallbackUsed || isFallback,
                            estimatedRemainingMs = etaMs
                        )
                    )
                }

                if (usedFallbackForSegment) {
                    anyFallbackUsed = true
                }

                val effectiveProfile = if (usedFallbackForSegment) {
                    buildFallbackProfile(request, detectedCrop)
                } else {
                    primaryProfile
                }

                val preliminaryMeta = mediaInfoReader.readOutputVideoMetadata(
                    file = outputFile,
                    segmentIndex = segNumber,
                    totalSegments = totalSegments,
                    formatSummary = buildFormatSummary(effectiveProfile, outputFile.length(), durationMs)
                )
                val actualSummary = buildFormatSummary(
                    profile = effectiveProfile,
                    outputBytes = outputFile.length(),
                    outputDurationMs = preliminaryMeta.durationMs ?: durationMs
                )
                outputs += preliminaryMeta.copy(formatSummary = actualSummary)
            }

            onProgress(
                OptimizationProgress(
                    fraction = 1f,
                    stageMessage = context.getString(R.string.processing_step_finalizing),
                    currentSegment = totalSegments,
                    totalSegments = totalSegments,
                    usedFallback = anyFallbackUsed,
                    estimatedRemainingMs = 0L
                )
            )

            return OptimizationResult(
                source = source,
                outputs = outputs,
                usedFallback = anyFallbackUsed,
                presetLabel = presetLabel(request),
                removedBlackBars = detectedCrop.hasMeaningfulCrop,
                appliedClarityFilter = request.enableClarityFilter && !anyFallbackUsed
            )
        } catch (ce: CancellationException) {
            generatedFiles.forEach { runCatching { it.delete() } }
            throw ce
        } catch (t: Throwable) {
            generatedFiles.forEach { runCatching { it.delete() } }
            if (t is MediaOptimizationException) throw t
            throw MediaOptimizationException(mapErrorToFrench(t), t)
        }
    }

    private suspend fun exportSegmentWithFallback(
        request: VideoOptimizationRequest,
        segmentRange: LongRange,
        hasClipping: Boolean,
        outputFile: File,
        primaryProfile: ResolvedVideoProfile,
        detectedCrop: DetectedContentCrop,
        onSegmentProgress: (Float, Boolean) -> Unit
    ): Boolean {
        return try {
            runSingleTransform(
                request = request,
                segmentRange = segmentRange,
                hasClipping = hasClipping,
                outputFile = outputFile,
                profile = primaryProfile,
                detectedCrop = detectedCrop,
                onSegmentProgress = { p -> onSegmentProgress(p, false) }
            )
            false
        } catch (ce: CancellationException) {
            throw ce
        } catch (exportException: ExportException) {
            if (!isRecoverableHardwareError(exportException)) {
                throw MediaOptimizationException(mapErrorToFrench(exportException), exportException)
            }
            // Suppression du fichier partiel puis nouvelle tentative avec le profil compatible
            runCatching { outputFile.delete() }
            onSegmentProgress(0.05f, true)

            val fallbackProfile = buildFallbackProfile(request, detectedCrop)
            try {
                runSingleTransform(
                    request = request,
                    segmentRange = segmentRange,
                    hasClipping = hasClipping,
                    outputFile = outputFile,
                    profile = fallbackProfile,
                    detectedCrop = detectedCrop,
                    onSegmentProgress = { p -> onSegmentProgress(p, true) }
                )
                true
            } catch (ce: CancellationException) {
                throw ce
            } catch (fallbackError: Throwable) {
                throw MediaOptimizationException(
                    context.getString(R.string.error_video_encoder_failed),
                    fallbackError
                )
            }
        }
    }

    private suspend fun runSingleTransform(
        request: VideoOptimizationRequest,
        segmentRange: LongRange,
        hasClipping: Boolean,
        outputFile: File,
        profile: ResolvedVideoProfile,
        detectedCrop: DetectedContentCrop,
        onSegmentProgress: (Float) -> Unit
    ) {
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { continuation ->
                val mainHandler = Handler(Looper.getMainLooper())
                val progressHolder = ProgressHolder()
                var finished = false
                var transformerRef: Transformer? = null

                val pollRunnable = object : Runnable {
                    override fun run() {
                        if (finished) return
                        val t = transformerRef ?: return
                        val state = t.getProgress(progressHolder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onSegmentProgress((progressHolder.progress / 100f).coerceIn(0f, 0.99f))
                        }
                        mainHandler.postDelayed(this, 120L)
                    }
                }

                val listener = object : Transformer.Listener {
                    override fun onCompleted(
                        composition: Composition,
                        exportResult: ExportResult
                    ) {
                        if (finished) return
                        finished = true
                        mainHandler.removeCallbacks(pollRunnable)
                        onSegmentProgress(1f)
                        if (continuation.isActive) {
                            continuation.resume(Unit)
                        }
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        if (finished) return
                        finished = true
                        mainHandler.removeCallbacks(pollRunnable)
                        if (continuation.isActive) {
                            continuation.resumeWithException(exportException)
                        }
                    }
                }

                val encoderFactory = buildEncoderFactory(profile)

                val transformerBuilder = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setEncoderFactory(encoderFactory)
                    .setLooper(Looper.getMainLooper())
                    .addListener(listener)

                if (!profile.removeAudio) {
                    transformerBuilder.setAudioMimeType(MimeTypes.AUDIO_AAC)
                }

                val transformer = transformerBuilder.build()
                transformerRef = transformer

                val mediaItemBuilder = MediaItem.Builder().setUri(request.source.uri)
                if (hasClipping) {
                    mediaItemBuilder.setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(segmentRange.first)
                            .setEndPositionMs(segmentRange.last)
                            .build()
                    )
                }

                val layoutMode = if (request.cropTo9By16) {
                    Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                } else {
                    Presentation.LAYOUT_SCALE_TO_FIT
                }

                // Ordre optimal : 30 fps -> suppression bandes noires -> redimensionnement -> netteté GPU
                val videoEffects = mutableListOf<Effect>(
                    FrameDropEffect.createDefaultFrameDropEffect(
                        MediaGeometry.TARGET_VIDEO_FPS.toFloat()
                    )
                )
                if (detectedCrop.hasMeaningfulCrop) {
                    videoEffects += Crop(
                        detectedCrop.leftNdc,
                        detectedCrop.rightNdc,
                        detectedCrop.bottomNdc,
                        detectedCrop.topNdc
                    )
                }
                videoEffects += Presentation.createForWidthAndHeight(
                    profile.targetWidth,
                    profile.targetHeight,
                    layoutMode
                )
                if (request.enableClarityFilter && !profile.isFallback) {
                    videoEffects += StatusClarityEffect()
                }

                val audioProcessors = mutableListOf<AudioProcessor>()
                if (!profile.removeAudio && !profile.isFallback) {
                    val resampler = SonicAudioProcessor().apply {
                        setOutputSampleRateHz(MediaGeometry.AUDIO_SAMPLE_RATE_HZ)
                    }
                    audioProcessors += resampler
                }

                val editedMediaItem = EditedMediaItem.Builder(mediaItemBuilder.build())
                    .setRemoveAudio(profile.removeAudio)
                    .setEffects(Effects(audioProcessors, videoEffects))
                    .build()

                val sequence = EditedMediaItemSequence.Builder(editedMediaItem).build()
                val composition = Composition.Builder(sequence)
                    .setHdrMode(profile.hdrMode)
                    .build()

                continuation.invokeOnCancellation {
                    finished = true
                    mainHandler.removeCallbacks(pollRunnable)
                    mainHandler.post {
                        runCatching { transformer.cancel() }
                        runCatching { outputFile.delete() }
                    }
                }

                try {
                    transformer.start(composition, outputFile.absolutePath)
                    mainHandler.postDelayed(pollRunnable, 120L)
                } catch (e: Throwable) {
                    finished = true
                    mainHandler.removeCallbacks(pollRunnable)
                    if (continuation.isActive) {
                        continuation.resumeWithException(e)
                    }
                }
            }
        }
    }

    private fun buildEncoderFactory(profile: ResolvedVideoProfile): Codec.EncoderFactory {
        val videoSettingsBuilder = VideoEncoderSettings.Builder()
            .setBitrate(profile.videoBitrateBps)
            .setiFrameIntervalSeconds(profile.iFrameIntervalSeconds)

        if (!profile.isFallback) {
            // H.264 High Profile (CABAC + 8x8) + VBR : master propre sans sur-compression
            videoSettingsBuilder
                .setBitrateMode(profile.bitrateMode)
                .setEncodingProfileLevel(
                    MediaCodecInfo.CodecProfileLevel.AVCProfileHigh,
                    MediaCodecInfo.CodecProfileLevel.AVCLevel41
                )
        }

        val delegate = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(videoSettingsBuilder.build())
            .setEnableFallback(true)
            .build()

        if (profile.removeAudio || profile.isFallback) {
            return delegate
        }

        // Enveloppe légère garantissant AAC 48 kHz au débit cible (160 kbps ou 128 kbps)
        return AudioBitrateEncoderFactory(
            delegate = delegate,
            targetAudioBitrateBps = profile.audioBitrateBps,
            targetSampleRateHz = MediaGeometry.AUDIO_SAMPLE_RATE_HZ
        )
    }

    private fun buildPrimaryProfile(
        request: VideoOptimizationRequest,
        detectedCrop: DetectedContentCrop
    ): ResolvedVideoProfile {
        val (maxShort, maxLong) = when (request.preset) {
            VideoPreset.STATUS_MASTER_HD -> 1080 to 1920
            VideoPreset.FULL_HD_PRO -> 1080 to 1920
            VideoPreset.HD_BALANCED -> 720 to 1280
            VideoPreset.CUSTOM -> request.customConfig.resolution.shortSide to
                request.customConfig.resolution.longSide
        }

        val effectiveSrcW = (request.source.width * detectedCrop.widthFraction).roundToInt().coerceAtLeast(2)
        val effectiveSrcH = (request.source.height * detectedCrop.heightFraction).roundToInt().coerceAtLeast(2)

        val (targetW, targetH) = MediaGeometry.computeTargetVideoDimensions(
            srcWidth = effectiveSrcW,
            srcHeight = effectiveSrcH,
            maxShortSide = maxShort,
            maxLongSide = maxLong,
            cropTo9By16 = request.cropTo9By16
        )

        val videoBitrate = MediaGeometry.computeAdaptiveVideoBitrateBps(
            preset = request.preset,
            targetWidth = targetW,
            targetHeight = targetH,
            sourceFps = request.source.fps,
            customConfig = request.customConfig
        )

        val audioBitrate = when (request.preset) {
            VideoPreset.STATUS_MASTER_HD -> 160_000
            VideoPreset.FULL_HD_PRO -> 160_000
            VideoPreset.HD_BALANCED -> 128_000
            VideoPreset.CUSTOM -> 160_000
        }

        val removeAudio = request.preset == VideoPreset.CUSTOM &&
            request.customConfig.audioMode == AudioMode.MUTE

        return ResolvedVideoProfile(
            targetWidth = targetW,
            targetHeight = targetH,
            videoBitrateBps = videoBitrate,
            audioBitrateBps = audioBitrate,
            bitrateMode = MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR,
            iFrameIntervalSeconds = 1.0f,
            removeAudio = removeAudio,
            hdrMode = Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL,
            isFallback = false
        )
    }

    private fun buildFallbackProfile(
        request: VideoOptimizationRequest,
        detectedCrop: DetectedContentCrop
    ): ResolvedVideoProfile {
        val effectiveSrcW = (request.source.width * detectedCrop.widthFraction).roundToInt().coerceAtLeast(2)
        val effectiveSrcH = (request.source.height * detectedCrop.heightFraction).roundToInt().coerceAtLeast(2)

        val (targetW, targetH) = MediaGeometry.computeTargetVideoDimensions(
            srcWidth = effectiveSrcW,
            srcHeight = effectiveSrcH,
            maxShortSide = 720,
            maxLongSide = 1280,
            cropTo9By16 = request.cropTo9By16
        )
        val removeAudio = request.preset == VideoPreset.CUSTOM &&
            request.customConfig.audioMode == AudioMode.MUTE

        return ResolvedVideoProfile(
            targetWidth = targetW,
            targetHeight = targetH,
            videoBitrateBps = 3_500_000,
            audioBitrateBps = 128_000,
            bitrateMode = MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR,
            iFrameIntervalSeconds = 1.0f,
            removeAudio = removeAudio,
            hdrMode = Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_MEDIACODEC,
            isFallback = true
        )
    }

    private fun isRecoverableHardwareError(e: ExportException): Boolean {
        return when (e.errorCode) {
            ExportException.ERROR_CODE_ENCODER_INIT_FAILED,
            ExportException.ERROR_CODE_ENCODING_FAILED,
            ExportException.ERROR_CODE_ENCODING_FORMAT_UNSUPPORTED,
            ExportException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED,
            ExportException.ERROR_CODE_AUDIO_PROCESSING_FAILED,
            ExportException.ERROR_CODE_DECODER_INIT_FAILED,
            ExportException.ERROR_CODE_DECODING_FAILED -> true
            else -> false
        }
    }

    private fun mapErrorToFrench(t: Throwable): String {
        if (t is ExportException) {
            return when (t.errorCode) {
                ExportException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                ExportException.ERROR_CODE_ENCODING_FORMAT_UNSUPPORTED ->
                    context.getString(R.string.error_video_unsupported)
                ExportException.ERROR_CODE_ENCODER_INIT_FAILED,
                ExportException.ERROR_CODE_ENCODING_FAILED ->
                    context.getString(R.string.error_video_encoder_failed)
                ExportException.ERROR_CODE_IO_FILE_NOT_FOUND,
                ExportException.ERROR_CODE_IO_UNSPECIFIED,
                ExportException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                ExportException.ERROR_CODE_MUXING_FAILED ->
                    context.getString(R.string.error_video_io)
                else -> context.getString(
                    R.string.error_video_generic,
                    t.localizedMessage ?: t.errorCodeName
                )
            }
        }
        return context.getString(
            R.string.error_video_generic,
            t.localizedMessage ?: t.javaClass.simpleName
        )
    }

    private fun buildFormatSummary(
        profile: ResolvedVideoProfile,
        outputBytes: Long,
        outputDurationMs: Long
    ): String {
        val measuredMbps = if (outputBytes > 0L && outputDurationMs >= 1_000L) {
            val totalBps = (outputBytes.toDouble() * 8.0) / (outputDurationMs.toDouble() / 1_000.0)
            val audioBps = if (profile.removeAudio) 0.0 else profile.audioBitrateBps.toDouble()
            ((totalBps - audioBps).coerceAtLeast(100_000.0) / 1_000_000.0).toFloat()
        } else {
            profile.videoBitrateBps / 1_000_000f
        }
        val codecLabel = when {
            profile.isFallback -> "H.264"
            profile.bitrateMode == MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR -> "H.264 High · CBR"
            else -> "H.264 High · VBR"
        }
        val audioPart = if (profile.removeAudio) {
            "Muet"
        } else {
            "AAC 48 kHz · ${profile.audioBitrateBps / 1_000} kbps"
        }
        return String.format(
            java.util.Locale.FRANCE,
            "%s · 30 fps · SDR · %.1f Mbps · %s",
            codecLabel,
            measuredMbps,
            audioPart
        )
    }

    private fun presetLabel(request: VideoOptimizationRequest): String = when (request.preset) {
        VideoPreset.STATUS_MASTER_HD -> context.getString(R.string.preset_video_master_status_title)
        VideoPreset.FULL_HD_PRO -> context.getString(R.string.preset_video_fhd_title)
        VideoPreset.HD_BALANCED -> context.getString(R.string.preset_video_hd_title)
        VideoPreset.CUSTOM -> context.getString(R.string.preset_video_custom_title)
    }

    /**
     * Délègue à DefaultEncoderFactory tout en injectant le débit audio AAC cible et 48 kHz.
     */
    private class AudioBitrateEncoderFactory(
        private val delegate: DefaultEncoderFactory,
        private val targetAudioBitrateBps: Int,
        private val targetSampleRateHz: Int
    ) : Codec.EncoderFactory {

        override fun createForAudioEncoding(format: Format): Codec {
            val tuned = format.buildUpon()
                .setAverageBitrate(targetAudioBitrateBps)
                .setSampleRate(targetSampleRateHz)
                .build()
            return delegate.createForAudioEncoding(tuned)
        }

        override fun createForVideoEncoding(format: Format): Codec {
            return delegate.createForVideoEncoding(format)
        }

        override fun audioNeedsEncoding(): Boolean = true

        override fun videoNeedsEncoding(): Boolean = true
    }
}
