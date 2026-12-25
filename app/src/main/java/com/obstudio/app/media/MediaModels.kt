package com.obstudio.app.media

import android.graphics.Bitmap
import android.net.Uri
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class MediaType {
    VIDEO,
    PHOTO
}

enum class VideoPreset(val storageKey: String) {
    STATUS_MASTER_HD("status_master_hd"),
    FULL_HD_PRO("full_hd_pro"),
    HD_BALANCED("hd_balanced"),
    CUSTOM("custom");

    companion object {
        fun fromKey(key: String?): VideoPreset = when (key) {
            "status_anti_throttle" -> STATUS_MASTER_HD
            else -> entries.firstOrNull { it.storageKey == key } ?: STATUS_MASTER_HD
        }
    }
}

enum class CustomVideoResolution(
    val shortSide: Int,
    val longSide: Int,
    val storageKey: String
) {
    P720(shortSide = 720, longSide = 1280, storageKey = "720p"),
    P1080(shortSide = 1080, longSide = 1920, storageKey = "1080p");

    companion object {
        fun fromKey(key: String?): CustomVideoResolution =
            entries.firstOrNull { it.storageKey == key } ?: P1080
    }
}

enum class AudioMode(val storageKey: String) {
    KEEP("keep"),
    MUTE("mute");

    companion object {
        fun fromKey(key: String?): AudioMode =
            entries.firstOrNull { it.storageKey == key } ?: KEEP
    }
}

enum class AutoSplitMode(val segmentDurationMs: Long?) {
    OFF(null),
    SECONDS_30(30_000L),
    SECONDS_60(60_000L)
}

data class CustomVideoConfig(
    val resolution: CustomVideoResolution = CustomVideoResolution.P1080,
    val bitrateMbps: Float = 6.0f,
    val fps: Int = 30,
    val audioMode: AudioMode = AudioMode.KEEP
)

enum class ImagePreset(
    val storageKey: String,
    val maxLongSidePx: Int,
    val verticalWidthPx: Int,
    val verticalHeightPx: Int,
    val initialQuality: Int,
    val maxTargetBytes: Long
) {
    STANDARD_STATUS(
        storageKey = "standard_status",
        maxLongSidePx = 1600,
        verticalWidthPx = 1080,
        verticalHeightPx = 1920,
        initialQuality = 92,
        maxTargetBytes = 5L * 1024L * 1024L
    ),
    HD_WHATSAPP(
        storageKey = "hd_whatsapp",
        maxLongSidePx = 2560,
        verticalWidthPx = 1440,
        verticalHeightPx = 2560,
        initialQuality = 94,
        maxTargetBytes = 5L * 1024L * 1024L
    );

    companion object {
        fun fromKey(key: String?): ImagePreset =
            entries.firstOrNull { it.storageKey == key } ?: STANDARD_STATUS
    }
}

enum class WhatsAppTarget(val storageKey: String) {
    AUTO("auto"),
    WHATSAPP("whatsapp"),
    WHATSAPP_BUSINESS("whatsapp_business");

    companion object {
        fun fromKey(key: String?): WhatsAppTarget =
            entries.firstOrNull { it.storageKey == key } ?: AUTO
    }
}

data class MediaSourceInfo(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val mediaType: MediaType,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val durationMs: Long? = null,
    val fps: Float? = null,
    val isHdr: Boolean = false,
    val rotationDegrees: Int = 0,
    val thumbnail: Bitmap? = null
) {
    val is4KOrAbove: Boolean
        get() = max(width, height) >= 2160 || min(width, height) >= 2160

    val isHighFps: Boolean
        get() = (fps ?: 0f) >= 45f

    val megapixels: Float
        get() = (width.toLong() * height.toLong()) / 1_000_000f

    val resolutionText: String
        get() = if (width > 0 && height > 0) "${width}×${height}" else "—"

    val aspectLabel: String
        get() {
            if (width <= 0 || height <= 0) return "—"
            val ratio = width.toFloat() / height.toFloat()
            return when {
                ratio in 0.52f..0.60f -> "9:16"
                ratio in 0.72f..0.80f -> "3:4"
                ratio in 0.95f..1.05f -> "1:1"
                ratio in 1.28f..1.38f -> "4:3"
                ratio in 1.70f..1.85f -> "16:9"
                width > height -> "Paysage"
                else -> "Portrait"
            }
        }
}

data class VideoOptimizationRequest(
    val source: MediaSourceInfo,
    val preset: VideoPreset,
    val customConfig: CustomVideoConfig,
    val cropTo9By16: Boolean,
    val splitMode: AutoSplitMode,
    val autoCropBlackBars: Boolean = true,
    val enableClarityFilter: Boolean = true
)

data class ImageOptimizationRequest(
    val source: MediaSourceInfo,
    val preset: ImagePreset,
    val cropTo9By16: Boolean
)

data class OptimizationProgress(
    val fraction: Float,
    val stageMessage: String,
    val currentSegment: Int = 1,
    val totalSegments: Int = 1,
    val usedFallback: Boolean = false,
    val estimatedRemainingMs: Long? = null
) {
    val percent: Int
        get() = (fraction.coerceIn(0f, 1f) * 100f).roundToInt()
}

data class OptimizedOutputFile(
    val file: File,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val durationMs: Long? = null,
    val segmentIndex: Int = 1,
    val totalSegments: Int = 1,
    val formatSummary: String,
    val thumbnail: Bitmap? = null
) {
    val resolutionText: String
        get() = if (width > 0 && height > 0) "${width}×${height}" else "—"
}

data class OptimizationResult(
    val source: MediaSourceInfo,
    val outputs: List<OptimizedOutputFile>,
    val usedFallback: Boolean,
    val presetLabel: String,
    val removedBlackBars: Boolean = false,
    val appliedClarityFilter: Boolean = false
) {
    val totalOutputSizeBytes: Long
        get() = outputs.sumOf { it.sizeBytes }

    val primaryOutput: OptimizedOutputFile
        get() = outputs.first()
}

/**
 * Fonctions de calcul pur pour dimensions, débits adaptatifs, découpe temporelle et sous-échantillonnage.
 */
object MediaGeometry {

    const val TARGET_VIDEO_FPS = 30
    const val AUDIO_SAMPLE_RATE_HZ = 48_000
    const val MIN_SEGMENT_TAIL_MS = 1_500L

    /**
     * Calcule la résolution vidéo de sortie paire (multiple de 2 requis par H.264)
     * sans jamais déformer l'image d'origine.
     */
    fun computeTargetVideoDimensions(
        srcWidth: Int,
        srcHeight: Int,
        maxShortSide: Int,
        maxLongSide: Int,
        cropTo9By16: Boolean
    ): Pair<Int, Int> {
        val safeW = if (srcWidth > 0) srcWidth else maxShortSide
        val safeH = if (srcHeight > 0) srcHeight else maxLongSide

        if (cropTo9By16) {
            return makeEven(maxShortSide) to makeEven(maxLongSide)
        }

        val (boundW, boundH) = when {
            safeW > safeH -> maxLongSide to maxShortSide // Paysage
            safeH > safeW -> maxShortSide to maxLongSide // Portrait
            else -> maxShortSide to maxShortSide          // Carré
        }

        val scale = min(
            1.0,
            min(boundW.toDouble() / safeW.toDouble(), boundH.toDouble() / safeH.toDouble())
        )
        val outW = max(2, makeEven((safeW * scale).roundToInt()))
        val outH = max(2, makeEven((safeH * scale).roundToInt()))
        return outW to outH
    }

    /**
     * Calcule un débit vidéo cible en bits/s adapté au preset et à la surface en pixels.
     * - Master Statut HD : master VBR propre (4,5 à 7,0 Mbps, 6,0 Mbps cible sur 1080×1920)
     *   afin d'éviter la double compression avant l'encodage final des Statuts WhatsApp (~3,1 Mo).
     * - Full HD Pro : 4 à 8 Mbps adaptés au contenu (6 Mbps cible sur 1080×1920).
     * - HD Équilibré : 3,5 Mbps.
     * - Personnalisé : 1 à 8 Mbps choisis par l'utilisateur (permet de tester < 3 Mo).
     */
    fun computeAdaptiveVideoBitrateBps(
        preset: VideoPreset,
        targetWidth: Int,
        targetHeight: Int,
        sourceFps: Float?,
        customConfig: CustomVideoConfig
    ): Int {
        return when (preset) {
            VideoPreset.STATUS_MASTER_HD -> {
                val referencePixels = 1080.0 * 1920.0
                val actualPixels = (targetWidth.toLong() * targetHeight.toLong()).toDouble()
                val areaRatio = (actualPixels / referencePixels).coerceIn(0.40, 1.0)
                val motionFactor = if ((sourceFps ?: 30f) >= 50f) 1.1 else 1.0
                val rawBps = (6_000_000.0 * (0.65 + 0.35 * areaRatio) * motionFactor).roundToInt()
                rawBps.coerceIn(4_500_000, 7_000_000)
            }
            VideoPreset.FULL_HD_PRO -> {
                val referencePixels = 1080.0 * 1920.0
                val actualPixels = (targetWidth.toLong() * targetHeight.toLong()).toDouble()
                val areaRatio = (actualPixels / referencePixels).coerceIn(0.45, 1.0)
                // Si la source était >= 50fps (mouvement rapide), léger boost dans la plage 4–8 Mbps
                val motionFactor = if ((sourceFps ?: 30f) >= 50f) 1.12 else 1.0
                val rawBps = (6_000_000.0 * (0.65 + 0.35 * areaRatio) * motionFactor).roundToInt()
                rawBps.coerceIn(4_000_000, 8_000_000)
            }
            VideoPreset.HD_BALANCED -> 3_500_000
            VideoPreset.CUSTOM -> {
                val clampedMbps = customConfig.bitrateMbps.coerceIn(1.0f, 8.0f)
                (clampedMbps * 1_000_000f).roundToInt()
            }
        }
    }

    /**
     * Calcule la liste des segments temporels [startMs, endMs] pour la découpe automatique.
     * Évite de créer un dernier segment minuscule (< 1,5 s) en l'absorbant dans le précédent.
     */
    fun computeVideoSegments(
        durationMs: Long,
        splitMode: AutoSplitMode
    ): List<LongRange> {
        val segmentLength = splitMode.segmentDurationMs ?: return listOf(0L..max(0L, durationMs))
        if (durationMs <= segmentLength + MIN_SEGMENT_TAIL_MS) {
            return listOf(0L..max(0L, durationMs))
        }

        val segments = mutableListOf<LongRange>()
        var start = 0L
        while (start < durationMs) {
            val remaining = durationMs - start
            val end = if (remaining <= segmentLength + MIN_SEGMENT_TAIL_MS) {
                durationMs
            } else {
                start + segmentLength
            }
            segments += start..end
            start = end
        }
        return segments
    }

    /**
     * Calcule les dimensions finales d'une photo sans jamais agrandir une petite image
     * (sauf en mode recadrage 9:16 qui cible une frame standard statut).
     */
    fun computeTargetImageDimensions(
        srcWidth: Int,
        srcHeight: Int,
        preset: ImagePreset,
        cropTo9By16: Boolean
    ): Pair<Int, Int> {
        val safeW = max(1, srcWidth)
        val safeH = max(1, srcHeight)

        if (cropTo9By16) {
            return preset.verticalWidthPx to preset.verticalHeightPx
        }

        val maxSide = max(safeW, safeH)
        if (maxSide <= preset.maxLongSidePx) {
            return safeW to safeH
        }
        val scale = preset.maxLongSidePx.toDouble() / maxSide.toDouble()
        val outW = max(1, (safeW * scale).roundToInt())
        val outH = max(1, (safeH * scale).roundToInt())
        return outW to outH
    }

    /**
     * Calcule une puissance de 2 sûre pour BitmapFactory.Options.inSampleSize afin d'éviter
     * les OutOfMemoryError sur les photos 50 MP / 108 MP tout en gardant un sur-échantillonnage
     * suffisant pour un redimensionnement net.
     */
    fun computeInSampleSize(
        rawWidth: Int,
        rawHeight: Int,
        targetWidth: Int,
        targetHeight: Int
    ): Int {
        if (rawWidth <= 0 || rawHeight <= 0 || targetWidth <= 0 || targetHeight <= 0) return 1
        var inSampleSize = 1
        val reqW = max(targetWidth, 1)
        val reqH = max(targetHeight, 1)
        while ((rawWidth / (inSampleSize * 2)) >= reqW && (rawHeight / (inSampleSize * 2)) >= reqH) {
            inSampleSize *= 2
        }
        return max(1, inSampleSize)
    }

    fun makeEven(value: Int): Int {
        val v = max(2, value)
        return if (v % 2 == 0) v else v - 1
    }
}

object FormatUtils {

    private val frLocale: Locale = Locale.FRANCE

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 Ko"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(frLocale, "%.2f Go", gb)
            mb >= 1.0 -> String.format(frLocale, "%.1f Mo", mb)
            else -> String.format(frLocale, "%.0f Ko", kb)
        }
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = max(0L, durationMs / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(frLocale, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(frLocale, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatEta(remainingMs: Long): String {
        val sec = max(1L, remainingMs / 1000L)
        return if (sec < 60L) {
            "~$sec s"
        } else {
            val min = sec / 60L
            val remSec = sec % 60L
            "~$min min ${remSec} s"
        }
    }

    /**
     * Retourne le pourcentage économisé (positif si le fichier a rétréci, <= 0 sinon).
     */
    fun computeSavedPercent(beforeBytes: Long, afterBytes: Long): Int {
        if (beforeBytes <= 0L) return 0
        val ratio = ((beforeBytes - afterBytes).toDouble() / beforeBytes.toDouble()) * 100.0
        return ratio.roundToInt()
    }

    fun computeKeptPercent(beforeBytes: Long, afterBytes: Long): Int {
        if (beforeBytes <= 0L) return 100
        return ((afterBytes.toDouble() / beforeBytes.toDouble()) * 100.0).roundToInt().coerceAtLeast(1)
    }
}
