package com.obstudio.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.obstudio.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * Moteur d'optimisation photo 100 % local, conçu pour éviter tout OutOfMemoryError même sur
 * les capteurs 50 MP / 108 MP et les téléphones de 4 Go de RAM.
 *
 * Garanties :
 * - Sous-échantillonnage matériel (inSampleSize) avant décodage
 * - Application physique de l'orientation EXIF aux pixels
 * - Conversion colorimétrique forcée vers ColorSpace.Named.SRGB
 * - Suppression totale des métadonnées sensibles (GPS, boîtier, miniature EXIF)
 * - Réduction progressive de qualité JPEG uniquement si le poids dépasse la cible (< 5 Mo)
 */
class ImageOptimizer(
    private val context: Context,
    private val cacheManager: CacheManager,
    private val mediaInfoReader: MediaInfoReader
) {

    companion object {
        private const val MIN_JPEG_QUALITY = 72
        private const val QUALITY_STEP = 4
    }

    suspend fun optimize(
        request: ImageOptimizationRequest,
        onProgress: (OptimizationProgress) -> Unit
    ): OptimizationResult = withContext(Dispatchers.Default) {
        val source = request.source
        val preset = request.preset

        cacheManager.cleanupExcept()

        when (val storage = cacheManager.checkStorageForImage(preset.maxTargetBytes)) {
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

        val outputFile = cacheManager.createOutputFile("OBStudio_IMG", "jpg")
        var decodedBitmap: Bitmap? = null
        var orientedBitmap: Bitmap? = null
        var finalSrgbBitmap: Bitmap? = null

        try {
            ensureActive()
            onProgress(
                OptimizationProgress(
                    fraction = 0.12f,
                    stageMessage = context.getString(R.string.processing_step_decoding_image)
                )
            )

            // 1. Lire l'orientation EXIF et les bornes brutes sans charger les pixels en RAM
            val orientation = readExifOrientation(source.uri)
            val (rawWidth, rawHeight) = readRawBounds(source.uri)
            val swapped = isSwappedOrientation(orientation)
            val effectiveSrcW = if (swapped) rawHeight else rawWidth
            val effectiveSrcH = if (swapped) rawWidth else rawHeight

            val (targetW, targetH) = MediaGeometry.computeTargetImageDimensions(
                srcWidth = effectiveSrcW.coerceAtLeast(source.width),
                srcHeight = effectiveSrcH.coerceAtLeast(source.height),
                preset = preset,
                cropTo9By16 = request.cropTo9By16
            )

            val sampleSize = MediaGeometry.computeInSampleSize(
                rawWidth = rawWidth,
                rawHeight = rawHeight,
                targetWidth = if (swapped) targetH else targetW,
                targetHeight = if (swapped) targetW else targetH
            )

            ensureActive()

            // 2. Décodage anti-OOM (BitmapFactory par défaut, ImageDecoder en repli HEIF/AVIF API 28+)
            val (decoded, exifAppliedByDecoder) = decodeSampledBitmap(
                uri = source.uri,
                mimeType = source.mimeType,
                sampleSize = sampleSize
            )
            decodedBitmap = decoded

            ensureActive()
            onProgress(
                OptimizationProgress(
                    fraction = 0.45f,
                    stageMessage = context.getString(R.string.processing_step_color_image)
                )
            )

            // 3. Application physique de l'orientation EXIF aux pixels si non gérée par ImageDecoder
            orientedBitmap = if (!exifAppliedByDecoder) {
                applyExifOrientation(decoded, orientation)
            } else {
                decoded
            }
            if (orientedBitmap !== decoded) {
                decoded.recycle()
                decodedBitmap = null
            }

            // Recalcul exact des cibles sur le bitmap orienté réel
            val (finalW, finalH) = MediaGeometry.computeTargetImageDimensions(
                srcWidth = orientedBitmap.width,
                srcHeight = orientedBitmap.height,
                preset = preset,
                cropTo9By16 = request.cropTo9By16
            )

            // 4. Conversion forcée vers sRGB + redimensionnement haute qualité / recadrage centré 9:16
            finalSrgbBitmap = renderToSrgbCanvas(
                src = orientedBitmap,
                targetWidth = finalW,
                targetHeight = finalH,
                cropTo9By16 = request.cropTo9By16
            )
            orientedBitmap.recycle()
            orientedBitmap = null

            ensureActive()
            onProgress(
                OptimizationProgress(
                    fraction = 0.75f,
                    stageMessage = context.getString(R.string.processing_step_compressing_image)
                )
            )

            // 5. Encodage JPEG (sans aucune métadonnée EXIF/GPS) + ajustement progressif uniquement si > 5 Mo
            var quality = preset.initialQuality
            val jpegBytes = ByteArrayOutputStream(512 * 1024)

            while (true) {
                ensureActive()
                jpegBytes.reset()
                finalSrgbBitmap.compress(Bitmap.CompressFormat.JPEG, quality, jpegBytes)
                if (jpegBytes.size().toLong() <= preset.maxTargetBytes || quality <= MIN_JPEG_QUALITY) {
                    break
                }
                quality = (quality - QUALITY_STEP).coerceAtLeast(MIN_JPEG_QUALITY)
            }

            withContext(Dispatchers.IO) {
                FileOutputStream(outputFile).use { fos ->
                    jpegBytes.writeTo(fos)
                    fos.flush()
                }
            }

            finalSrgbBitmap.recycle()
            finalSrgbBitmap = null

            onProgress(
                OptimizationProgress(
                    fraction = 0.95f,
                    stageMessage = context.getString(R.string.processing_step_finalizing)
                )
            )

            val previewThumb = mediaInfoReader.decodeFileThumbnail(outputFile)
            val formatSummary = "JPEG $quality % · sRGB · EXIF/GPS nettoyé"

            val outputMeta = OptimizedOutputFile(
                file = outputFile,
                mimeType = "image/jpeg",
                width = finalW,
                height = finalH,
                sizeBytes = outputFile.length(),
                durationMs = null,
                segmentIndex = 1,
                totalSegments = 1,
                formatSummary = formatSummary,
                thumbnail = previewThumb
            )

            onProgress(
                OptimizationProgress(
                    fraction = 1f,
                    stageMessage = context.getString(R.string.processing_step_finalizing)
                )
            )

            OptimizationResult(
                source = source,
                outputs = listOf(outputMeta),
                usedFallback = false,
                presetLabel = when (preset) {
                    ImagePreset.STANDARD_STATUS -> context.getString(R.string.preset_image_standard_title)
                    ImagePreset.HD_WHATSAPP -> context.getString(R.string.preset_image_hd_title)
                }
            )
        } catch (ce: CancellationException) {
            runCatching { outputFile.delete() }
            throw ce
        } catch (oom: OutOfMemoryError) {
            runCatching { outputFile.delete() }
            throw MediaOptimizationException(context.getString(R.string.error_image_oom), oom)
        } catch (t: Throwable) {
            runCatching { outputFile.delete() }
            if (t is MediaOptimizationException) throw t
            throw MediaOptimizationException(
                context.getString(
                    R.string.error_image_generic,
                    t.localizedMessage ?: t.javaClass.simpleName
                ),
                t
            )
        } finally {
            decodedBitmap?.takeIf { !it.isRecycled }?.recycle()
            orientedBitmap?.takeIf { !it.isRecycled }?.recycle()
            finalSrgbBitmap?.takeIf { !it.isRecycled }?.recycle()
        }
    }

    private fun readExifOrientation(uri: Uri): Int {
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            runCatching {
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
    }

    private fun readRawBounds(uri: Uri): Pair<Int, Int> {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        }
        return opts.outWidth.coerceAtLeast(0) to opts.outHeight.coerceAtLeast(0)
    }

    private fun decodeSampledBitmap(
        uri: Uri,
        mimeType: String,
        sampleSize: Int
    ): Pair<Bitmap, Boolean> {
        val preferImageDecoder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            (mimeType.contains("heic", ignoreCase = true) ||
                mimeType.contains("heif", ignoreCase = true) ||
                mimeType.contains("avif", ignoreCase = true))

        if (preferImageDecoder && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = decodeWithImageDecoder(uri, sampleSize)
            if (decoded != null) {
                return decoded to true
            }
        }

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
            inMutable = false
        }

        val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }

        if (bitmap != null) {
            return bitmap to false
        }

        // Repli ImageDecoder sur API 28+ si BitmapFactory n'a pas reconnu le conteneur
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val fallback = decodeWithImageDecoder(uri, sampleSize)
            if (fallback != null) {
                return fallback to true
            }
        }

        throw MediaOptimizationException(context.getString(R.string.error_image_decode))
    }

    private fun decodeWithImageDecoder(uri: Uri, sampleSize: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSampleSize(sampleSize.coerceAtLeast(1))
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            }
        }.getOrNull()
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                    setRotate(180f)
                    postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    setRotate(90f)
                    postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    setRotate(-90f)
                    postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-90f)
                else -> return bitmap
            }
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun renderToSrgbCanvas(
        src: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        cropTo9By16: Boolean
    ): Bitmap {
        val srgb = ColorSpace.get(ColorSpace.Named.SRGB)
        val output = Bitmap.createBitmap(
            targetWidth,
            targetHeight,
            Bitmap.Config.ARGB_8888,
            false,
            srgb
        )
        val canvas = Canvas(output)
        // Fond noir neutre pour les éventuels PNG avec transparence avant export JPEG
        canvas.drawColor(Color.BLACK)

        val srcRect = if (cropTo9By16) {
            computeCenterCropRect(src.width, src.height, targetWidth, targetHeight)
        } else {
            Rect(0, 0, src.width, src.height)
        }
        val dstRect = Rect(0, 0, targetWidth, targetHeight)
        val paint = Paint(
            Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG
        )
        canvas.drawBitmap(src, srcRect, dstRect, paint)
        return output
    }

    private fun computeCenterCropRect(
        srcW: Int,
        srcH: Int,
        dstW: Int,
        dstH: Int
    ): Rect {
        val srcRatio = srcW.toFloat() / srcH.toFloat()
        val dstRatio = dstW.toFloat() / dstH.toFloat()
        return if (srcRatio > dstRatio) {
            // Source plus large -> rogner à gauche et à droite
            val cropW = (srcH * dstRatio).roundToInt().coerceIn(1, srcW)
            val left = (srcW - cropW) / 2
            Rect(left, 0, left + cropW, srcH)
        } else {
            // Source plus haute -> rogner en haut et en bas
            val cropH = (srcW / dstRatio).roundToInt().coerceIn(1, srcH)
            val top = (srcH - cropH) / 2
            Rect(0, top, srcW, top + cropH)
        }
    }

    private fun isSwappedOrientation(orientation: Int): Boolean =
        orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE
}
