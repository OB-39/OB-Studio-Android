package com.obstudio.app.media

import android.content.Context
import android.os.StatFs
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

sealed interface StorageCheckResult {
    data class Ok(val availableBytes: Long) : StorageCheckResult
    data class Insufficient(val availableBytes: Long, val requiredBytes: Long) : StorageCheckResult
}

/**
 * Gère le dossier dédié dans cacheDir (ob_studio_exports), le nettoyage des fichiers temporaires
 * obsolètes et la vérification d'espace disque avant compression.
 */
class CacheManager(private val context: Context) {

    companion object {
        const val EXPORT_DIR_NAME = "ob_studio_exports"
        private const val STALE_FILE_MAX_AGE_MS = 12L * 60L * 60L * 1000L // 12 heures
        private const val MIN_VIDEO_BUFFER_BYTES = 64L * 1024L * 1024L    // 64 Mo minimum
        private const val MIN_IMAGE_BUFFER_BYTES = 16L * 1024L * 1024L    // 16 Mo minimum
    }

    fun getExportDir(): File {
        val dir = File(context.cacheDir, EXPORT_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun createOutputFile(prefix: String, extension: String): File {
        val dir = getExportDir()
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        return File(dir, "${prefix}_${timestamp}.${extension}")
    }

    /**
     * Vérifie que l'espace disque disponible dans cacheDir suffit pour le média à traiter.
     */
    fun checkStorageForVideo(
        durationMs: Long,
        targetBitrateBps: Int,
        inputSizeBytes: Long
    ): StorageCheckResult {
        val safeDurationSec = max(1L, durationMs / 1000L)
        val estimatedOutputBytes = (safeDurationSec * (targetBitrateBps.toLong() + 192_000L)) / 8L
        // Marge de sécurité 2x pour le muxing + fichiers temporaires éventuels
        val requiredBytes = max(
            MIN_VIDEO_BUFFER_BYTES,
            max((estimatedOutputBytes * 2L), (inputSizeBytes / 2L))
        )
        return checkAvailableBytes(requiredBytes)
    }

    fun checkStorageForImage(maxTargetBytes: Long): StorageCheckResult {
        val requiredBytes = max(MIN_IMAGE_BUFFER_BYTES, maxTargetBytes * 3L)
        return checkAvailableBytes(requiredBytes)
    }

    fun checkAvailableBytes(requiredBytes: Long): StorageCheckResult {
        val dir = getExportDir()
        val statFs = StatFs(dir.absolutePath)
        val availableBytes = statFs.availableBytes
        return if (availableBytes >= requiredBytes) {
            StorageCheckResult.Ok(availableBytes)
        } else {
            StorageCheckResult.Insufficient(
                availableBytes = availableBytes,
                requiredBytes = requiredBytes
            )
        }
    }

    /**
     * Supprime les anciens fichiers temporaires sans toucher aux fichiers protégés en cours d'usage.
     */
    fun cleanupStaleFiles(
        maxAgeMs: Long = STALE_FILE_MAX_AGE_MS,
        keepFiles: Set<String> = emptySet()
    ): Long {
        val dir = getExportDir()
        val now = System.currentTimeMillis()
        var freed = 0L
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.absolutePath !in keepFiles) {
                val age = now - file.lastModified()
                if (age >= maxAgeMs) {
                    val size = file.length()
                    if (file.delete()) {
                        freed += size
                    }
                }
            }
        }
        return freed
    }

    /**
     * Supprime les exports précédents avant une nouvelle optimisation afin de ne pas saturer
     * le stockage des téléphones d'entrée de gamme.
     */
    fun cleanupExcept(keepFiles: Set<String> = emptySet()): Long {
        return cleanupStaleFiles(maxAgeMs = 0L, keepFiles = keepFiles)
    }

    fun getCacheSizeBytes(): Long {
        val dir = getExportDir()
        return dir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
    }

    fun clearAllCache(): Long {
        val dir = getExportDir()
        var freed = 0L
        dir.listFiles()?.forEach { file ->
            if (file.isFile) {
                val size = file.length()
                if (file.delete()) {
                    freed += size
                }
            }
        }
        return freed
    }
}
