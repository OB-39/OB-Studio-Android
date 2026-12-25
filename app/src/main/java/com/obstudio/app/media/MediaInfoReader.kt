package com.obstudio.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Lit les métadonnées (résolution réelle après rotation/EXIF, FPS, HDR, durée, poids)
 * et génère une miniature légère sans consommer excessivement de RAM.
 */
class MediaInfoReader(private val context: Context) {

    companion object {
        private const val MAX_PREVIEW_THUMB_PX = 540
    }

    suspend fun readSourceInfo(uri: Uri, expectedType: MediaType): MediaSourceInfo =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri)
                ?: if (expectedType == MediaType.VIDEO) "video/mp4" else "image/jpeg"

            var displayName = if (expectedType == MediaType.VIDEO) "video.mp4" else "photo.jpg"
            var sizeBytes = 0L

            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let {
                            displayName = it
                        }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }

            if (sizeBytes <= 0L) {
                resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0L) sizeBytes = afd.length
                }
            }

            when (expectedType) {
                MediaType.VIDEO -> readVideoInfo(uri, displayName, mimeType, sizeBytes)
                MediaType.PHOTO -> readPhotoInfo(uri, displayName, mimeType, sizeBytes)
            }
        }

    private fun readVideoInfo(
        uri: Uri,
        displayName: String,
        mimeType: String,
        sizeBytes: Long
    ): MediaSourceInfo {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L

            val (displayW, displayH) = if (rotation == 90 || rotation == 270) {
                rawH to rawW
            } else {
                rawW to rawH
            }

            val fps = extractVideoFps(retriever, durationMs)
            val isHdr = detectVideoHdr(retriever)
            val thumb = extractVideoThumbnail(retriever, durationMs)

            return MediaSourceInfo(
                uri = uri,
                displayName = displayName,
                mimeType = mimeType,
                mediaType = MediaType.VIDEO,
                width = displayW,
                height = displayH,
                sizeBytes = sizeBytes,
                durationMs = durationMs,
                fps = fps,
                isHdr = isHdr,
                rotationDegrees = rotation,
                thumbnail = thumb
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun readPhotoInfo(
        uri: Uri,
        displayName: String,
        mimeType: String,
        sizeBytes: Long
    ): MediaSourceInfo {
        val resolver = context.contentResolver

        val orientation = resolver.openInputStream(uri)?.use { stream ->
            runCatching {
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }

        val rawW = bounds.outWidth.coerceAtLeast(0)
        val rawH = bounds.outHeight.coerceAtLeast(0)
        val swapped = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE

        val displayW = if (swapped) rawH else rawW
        val displayH = if (swapped) rawW else rawH

        val thumb = decodePhotoThumbnail(uri, rawW, rawH, orientation)

        return MediaSourceInfo(
            uri = uri,
            displayName = displayName,
            mimeType = mimeType,
            mediaType = MediaType.PHOTO,
            width = displayW,
            height = displayH,
            sizeBytes = sizeBytes,
            durationMs = null,
            fps = null,
            isHdr = false,
            rotationDegrees = exifOrientationToDegrees(orientation),
            thumbnail = thumb
        )
    }

    suspend fun readOutputVideoMetadata(
        file: File,
        segmentIndex: Int,
        totalSegments: Int,
        formatSummary: String
    ): OptimizedOutputFile = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val (displayW, displayH) = if (rotation == 90 || rotation == 270) {
                rawH to rawW
            } else {
                rawW to rawH
            }
            val thumb = extractVideoThumbnail(retriever, durationMs)
            OptimizedOutputFile(
                file = file,
                mimeType = "video/mp4",
                width = displayW,
                height = displayH,
                sizeBytes = file.length(),
                durationMs = durationMs,
                segmentIndex = segmentIndex,
                totalSegments = totalSegments,
                formatSummary = formatSummary,
                thumbnail = thumb
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun decodeFileThumbnail(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val sampleSize = MediaGeometry.computeInSampleSize(
            rawWidth = bounds.outWidth,
            rawHeight = bounds.outHeight,
            targetWidth = MAX_PREVIEW_THUMB_PX,
            targetHeight = MAX_PREVIEW_THUMB_PX
        )
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
    }

    private fun extractVideoFps(retriever: MediaMetadataRetriever, durationMs: Long): Float? {
        val captureRate = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
            ?.toFloatOrNull()
        if (captureRate != null && captureRate > 1f) return captureRate

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && durationMs > 0L) {
            val frameCount = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)
                ?.toLongOrNull()
            if (frameCount != null && frameCount > 0L) {
                return (frameCount.toFloat() / (durationMs.toFloat() / 1000f))
            }
        }
        return null
    }

    private fun detectVideoHdr(retriever: MediaMetadataRetriever): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val transfer = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER)
            ?.toIntOrNull() ?: return false
        return transfer == MediaFormat.COLOR_TRANSFER_ST2084 ||
            transfer == MediaFormat.COLOR_TRANSFER_HLG
    }

    private fun extractVideoThumbnail(
        retriever: MediaMetadataRetriever,
        durationMs: Long
    ): Bitmap? {
        val frameTimeUs = if (durationMs > 1_000L) 500_000L else 0L
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    frameTimeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    MAX_PREVIEW_THUMB_PX,
                    MAX_PREVIEW_THUMB_PX
                )
            } else {
                retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        }.getOrNull()
    }

    private fun decodePhotoThumbnail(
        uri: Uri,
        rawW: Int,
        rawH: Int,
        orientation: Int
    ): Bitmap? {
        val sampleSize = MediaGeometry.computeInSampleSize(
            rawWidth = rawW,
            rawHeight = rawH,
            targetWidth = MAX_PREVIEW_THUMB_PX,
            targetHeight = MAX_PREVIEW_THUMB_PX
        )
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }.getOrNull() ?: return null

        val matrix = buildExifMatrix(orientation)
        if (matrix.isIdentity) return decoded

        val rotated = runCatching {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        }.getOrNull()
        if (rotated != null && rotated !== decoded) {
            decoded.recycle()
            return rotated
        }
        return decoded
    }

    private fun exifOrientationToDegrees(orientation: Int): Int = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_TRANSPOSE -> 90
        ExifInterface.ORIENTATION_ROTATE_180 -> 180
        ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSVERSE -> 270
        else -> 0
    }

    private fun buildExifMatrix(orientation: Int): Matrix = Matrix().apply {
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
        }
    }
}
