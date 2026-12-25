package com.obstudio.app.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/**
 * Coordonnées de recadrage normalisées au format OpenGL NDC de Media3 `Crop(left, right, bottom, top)` :
 * - left/right dans [-1f, 1f] (gauche = -1f, droite = +1f)
 * - bottom/top dans [-1f, 1f] (bas = -1f, haut = +1f)
 */
data class DetectedContentCrop(
    val leftNdc: Float = -1f,
    val rightNdc: Float = 1f,
    val bottomNdc: Float = -1f,
    val topNdc: Float = 1f
) {
    val widthFraction: Float
        get() = ((rightNdc - leftNdc) / 2f).coerceIn(0.1f, 1f)

    val heightFraction: Float
        get() = ((topNdc - bottomNdc) / 2f).coerceIn(0.1f, 1f)

    val hasMeaningfulCrop: Boolean
        get() = widthFraction < 0.94f || heightFraction < 0.94f
}

/**
 * Détecte les bandes noires horizontales (letterbox) ou verticales (pillarbox)
 * en échantillonnant plusieurs images de la vidéo à faible résolution (ultra rapide et léger en RAM).
 */
object LetterboxDetector {

    private const val SAMPLE_MAX_DIMENSION = 240
    private val SAMPLE_FRACTIONS = floatArrayOf(0.10f, 0.30f, 0.50f, 0.70f, 0.90f)

    // Seuils conservateurs (luminance BT.601 dans [0..255]) pour éviter de rogner des scènes sombres
    private const val MEAN_BLACK_THRESHOLD = 14.0
    private const val HIGH_PERCENTILE_BLACK_THRESHOLD = 30
    private const val MIN_REMOVED_FRACTION = 0.06f
    private const val MAX_REMOVED_FRACTION_PER_AXIS = 0.58f

    suspend fun detect(
        context: Context,
        uri: Uri,
        durationMs: Long
    ): DetectedContentCrop = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val bitmaps = mutableListOf<Bitmap>()
        try {
            retriever.setDataSource(context, uri)
            val safeDuration = max(0L, durationMs)
            val timestampsUs = if (safeDuration >= 1_000L) {
                SAMPLE_FRACTIONS.map { (safeDuration * it * 1000f).toLong() }
            } else {
                listOf(0L)
            }

            timestampsUs.forEach { timeUs ->
                val frame = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        retriever.getScaledFrameAtTime(
                            timeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            SAMPLE_MAX_DIMENSION,
                            SAMPLE_MAX_DIMENSION
                        )
                    } else {
                        retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }
                }.getOrNull()
                if (frame != null) {
                    bitmaps += frame
                }
            }

            if (bitmaps.isEmpty()) return@withContext DetectedContentCrop()

            val baseW = bitmaps.first().width
            val baseH = bitmaps.first().height
            if (baseW < 16 || baseH < 16) return@withContext DetectedContentCrop()

            // Conserve les frames de même dimension pour agréger la luminance max/moyenne par ligne et colonne
            val compatible = bitmaps.filter { it.width == baseW && it.height == baseH }
            if (compatible.isEmpty()) return@withContext DetectedContentCrop()

            val rowSums = DoubleArray(baseH)
            val rowMaxHigh = IntArray(baseH)
            val colSums = DoubleArray(baseW)
            val colMaxHigh = IntArray(baseW)
            val pixels = IntArray(baseW * baseH)

            val rowSamples = IntArray(baseW)
            val colSamples = IntArray(baseH)

            compatible.forEach { bmp ->
                bmp.getPixels(pixels, 0, baseW, 0, 0, baseW, baseH)

                for (y in 0 until baseH) {
                    val rowOffset = y * baseW
                    var sum = 0.0
                    for (x in 0 until baseW) {
                        val c = pixels[rowOffset + x]
                        val luma = rgbToLuma(c)
                        rowSamples[x] = luma
                        sum += luma
                    }
                    rowSums[y] += sum / baseW
                    val p97 = percentile97(rowSamples)
                    if (p97 > rowMaxHigh[y]) rowMaxHigh[y] = p97
                }

                for (x in 0 until baseW) {
                    var sum = 0.0
                    for (y in 0 until baseH) {
                        val c = pixels[y * baseW + x]
                        val luma = rgbToLuma(c)
                        colSamples[y] = luma
                        sum += luma
                    }
                    colSums[x] += sum / baseH
                    val p97 = percentile97(colSamples)
                    if (p97 > colMaxHigh[x]) colMaxHigh[x] = p97
                }
            }

            val frameCount = compatible.size.toDouble()
            val rowMean = DoubleArray(baseH) { rowSums[it] / frameCount }
            val colMean = DoubleArray(baseW) { colSums[it] / frameCount }

            detectContentBounds(
                rowMean = rowMean,
                rowHighPercentile = rowMaxHigh,
                colMean = colMean,
                colHighPercentile = colMaxHigh
            )
        } catch (_: Throwable) {
            DetectedContentCrop()
        } finally {
            bitmaps.forEach { runCatching { if (!it.isRecycled) it.recycle() } }
            runCatching { retriever.release() }
        }
    }

    /**
     * Algorithme pur et testable de détection des bords noirs à partir des profils de luminance
     * agrégés par ligne et colonne sur l'ensemble des frames échantillonnées.
     */
    fun detectContentBounds(
        rowMean: DoubleArray,
        rowHighPercentile: IntArray,
        colMean: DoubleArray,
        colHighPercentile: IntArray
    ): DetectedContentCrop {
        val height = rowMean.size
        val width = colMean.size
        if (height < 16 || width < 16) return DetectedContentCrop()

        fun isRowBlack(y: Int): Boolean =
            rowMean[y] < MEAN_BLACK_THRESHOLD && rowHighPercentile[y] < HIGH_PERCENTILE_BLACK_THRESHOLD

        fun isColBlack(x: Int): Boolean =
            colMean[x] < MEAN_BLACK_THRESHOLD && colHighPercentile[x] < HIGH_PERCENTILE_BLACK_THRESHOLD

        var top = 0
        while (top < height && isRowBlack(top)) top++

        var bottom = height - 1
        while (bottom > top && isRowBlack(bottom)) bottom--

        var left = 0
        while (left < width && isColBlack(left)) left++

        var right = width - 1
        while (right > left && isColBlack(right)) right--

        // Si presque toute la vidéo est noire (scène de nuit), ne jamais recadrer
        val rawRemovedH = (top + (height - 1 - bottom)).toFloat() / height.toFloat()
        val rawRemovedW = (left + (width - 1 - right)).toFloat() / width.toFloat()

        val validV = rawRemovedH in MIN_REMOVED_FRACTION..MAX_REMOVED_FRACTION_PER_AXIS &&
            (bottom - top + 1) >= (height * 0.35f)
        val validH = rawRemovedW in MIN_REMOVED_FRACTION..MAX_REMOVED_FRACTION_PER_AXIS &&
            (right - left + 1) >= (width * 0.35f)

        val topFrac = if (validV) (top.toFloat() / height.toFloat()).coerceIn(0f, 0.35f) else 0f
        val bottomFrac = if (validV) ((height - 1 - bottom).toFloat() / height.toFloat()).coerceIn(0f, 0.35f) else 0f
        val leftFrac = if (validH) (left.toFloat() / width.toFloat()).coerceIn(0f, 0.35f) else 0f
        val rightFrac = if (validH) ((width - 1 - right).toFloat() / width.toFloat()).coerceIn(0f, 0.35f) else 0f

        // Marge de sécurité de 1 % vers l'intérieur uniquement pour éliminer le liseré gris H.264
        val topFinal = if (validV && topFrac > 0.02f) min(0.35f, topFrac + 0.005f) else 0f
        val bottomFinal = if (validV && bottomFrac > 0.02f) min(0.35f, bottomFrac + 0.005f) else 0f
        val leftFinal = if (validH && leftFrac > 0.02f) min(0.35f, leftFrac + 0.005f) else 0f
        val rightFinal = if (validH && rightFrac > 0.02f) min(0.35f, rightFrac + 0.005f) else 0f

        return DetectedContentCrop(
            leftNdc = -1f + 2f * leftFinal,
            rightNdc = 1f - 2f * rightFinal,
            bottomNdc = -1f + 2f * bottomFinal,
            topNdc = 1f - 2f * topFinal
        )
    }

    private fun rgbToLuma(argb: Int): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (0.299f * r + 0.587f * g + 0.114f * b).toInt().coerceIn(0, 255)
    }

    private fun percentile97(values: IntArray): Int {
        if (values.isEmpty()) return 0
        val copy = values.copyOf()
        copy.sort()
        val idx = ((copy.size - 1) * 0.97f).toInt().coerceIn(0, copy.lastIndex)
        return copy[idx]
    }
}
