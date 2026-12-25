package com.obstudio.app

import com.obstudio.app.media.AudioMode
import com.obstudio.app.media.AutoSplitMode
import com.obstudio.app.media.CustomVideoConfig
import com.obstudio.app.media.CustomVideoResolution
import com.obstudio.app.media.FormatUtils
import com.obstudio.app.media.ImagePreset
import com.obstudio.app.media.MediaGeometry
import com.obstudio.app.media.VideoPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaCalculationTest {

    @Test
    fun `4K vertical video scales cleanly to 1080x1920 without distortion`() {
        val (w, h) = MediaGeometry.computeTargetVideoDimensions(
            srcWidth = 2160,
            srcHeight = 3840,
            maxShortSide = 1080,
            maxLongSide = 1920,
            cropTo9By16 = false
        )
        assertEquals(1080, w)
        assertEquals(1920, h)
    }

    @Test
    fun `4K landscape video scales cleanly to 1920x1080 preserving ratio`() {
        val (w, h) = MediaGeometry.computeTargetVideoDimensions(
            srcWidth = 3840,
            srcHeight = 2160,
            maxShortSide = 1080,
            maxLongSide = 1920,
            cropTo9By16 = false
        )
        assertEquals(1920, w)
        assertEquals(1080, h)
    }

    @Test
    fun `square video fits inside 1080x1080 without distortion`() {
        val (w, h) = MediaGeometry.computeTargetVideoDimensions(
            srcWidth = 2000,
            srcHeight = 2000,
            maxShortSide = 1080,
            maxLongSide = 1920,
            cropTo9By16 = false
        )
        assertEquals(1080, w)
        assertEquals(1080, h)
    }

    @Test
    fun `crop 9 by 16 always produces exact vertical status dimensions`() {
        val (w1080, h1080) = MediaGeometry.computeTargetVideoDimensions(
            srcWidth = 1920,
            srcHeight = 1080,
            maxShortSide = 1080,
            maxLongSide = 1920,
            cropTo9By16 = true
        )
        assertEquals(1080, w1080)
        assertEquals(1920, h1080)

        val (w720, h720) = MediaGeometry.computeTargetVideoDimensions(
            srcWidth = 1080,
            srcHeight = 1080,
            maxShortSide = 720,
            maxLongSide = 1280,
            cropTo9By16 = true
        )
        assertEquals(720, w720)
        assertEquals(1280, h720)
    }

    @Test
    fun `adaptive bitrate stays within 4 to 8 Mbps for Full HD Pro`() {
        val standard1080 = MediaGeometry.computeAdaptiveVideoBitrateBps(
            preset = VideoPreset.FULL_HD_PRO,
            targetWidth = 1080,
            targetHeight = 1920,
            sourceFps = 30f,
            customConfig = CustomVideoConfig()
        )
        assertEquals(6_000_000, standard1080)

        val fastMotion60Fps = MediaGeometry.computeAdaptiveVideoBitrateBps(
            preset = VideoPreset.FULL_HD_PRO,
            targetWidth = 1080,
            targetHeight = 1920,
            sourceFps = 60f,
            customConfig = CustomVideoConfig()
        )
        assertTrue(fastMotion60Fps in 4_000_000..8_000_000)
        assertTrue(fastMotion60Fps > standard1080)

        val hdBalanced = MediaGeometry.computeAdaptiveVideoBitrateBps(
            preset = VideoPreset.HD_BALANCED,
            targetWidth = 720,
            targetHeight = 1280,
            sourceFps = 30f,
            customConfig = CustomVideoConfig()
        )
        assertEquals(3_500_000, hdBalanced)

        val custom = MediaGeometry.computeAdaptiveVideoBitrateBps(
            preset = VideoPreset.CUSTOM,
            targetWidth = 720,
            targetHeight = 1280,
            sourceFps = 30f,
            customConfig = CustomVideoConfig(
                resolution = CustomVideoResolution.P720,
                bitrateMbps = 5.5f,
                fps = 30,
                audioMode = AudioMode.MUTE
            )
        )
        assertEquals(5_500_000, custom)

        // Permet de descendre à 1,0 Mbps pour tester un éventuel passthrough WhatsApp (< 3 Mo)
        val passthroughTest = MediaGeometry.computeAdaptiveVideoBitrateBps(
            preset = VideoPreset.CUSTOM,
            targetWidth = 720,
            targetHeight = 1280,
            sourceFps = 30f,
            customConfig = CustomVideoConfig(
                resolution = CustomVideoResolution.P720,
                bitrateMbps = 1.0f,
                fps = 30,
                audioMode = AudioMode.KEEP
            )
        )
        assertEquals(1_000_000, passthroughTest)
    }

    @Test
    fun `master status HD keeps clean VBR bitrate and migrates legacy key`() {
        val vertical1080 = MediaGeometry.computeAdaptiveVideoBitrateBps(
            preset = VideoPreset.STATUS_MASTER_HD,
            targetWidth = 1080,
            targetHeight = 1920,
            sourceFps = 30f,
            customConfig = CustomVideoConfig()
        )
        assertEquals(6_000_000, vertical1080)

        val highFps1080 = MediaGeometry.computeAdaptiveVideoBitrateBps(
            preset = VideoPreset.STATUS_MASTER_HD,
            targetWidth = 1080,
            targetHeight = 1920,
            sourceFps = 60f,
            customConfig = CustomVideoConfig()
        )
        assertTrue(highFps1080 in 6_000_000..7_000_000)

        val croppedScene = MediaGeometry.computeAdaptiveVideoBitrateBps(
            preset = VideoPreset.STATUS_MASTER_HD,
            targetWidth = 1080,
            targetHeight = 720,
            sourceFps = 30f,
            customConfig = CustomVideoConfig()
        )
        assertTrue(croppedScene in 4_500_000..5_500_000)

        // Rétrocompatibilité avec la clé v1.0.2
        assertEquals(VideoPreset.STATUS_MASTER_HD, VideoPreset.fromKey("status_anti_throttle"))
        assertEquals(VideoPreset.STATUS_MASTER_HD, VideoPreset.fromKey("status_master_hd"))
        assertEquals(VideoPreset.STATUS_MASTER_HD, VideoPreset.fromKey(null))
        assertEquals(VideoPreset.FULL_HD_PRO, VideoPreset.fromKey("full_hd_pro"))
    }

    @Test
    fun `letterbox detector crops symmetric black bars without touching dark full scenes`() {
        val width = 108
        val height = 144

        // Scène type conférence : 25 % de bandes noires en haut et 25 % en bas
        val rowMeanBars = DoubleArray(height) { y -> if (y in 36..107) 95.0 else 4.0 }
        val rowHighBars = IntArray(height) { y -> if (y in 36..107) 180 else 10 }
        val colMeanFull = DoubleArray(width) { 80.0 }
        val colHighFull = IntArray(width) { 170 }

        val cropped = com.obstudio.app.media.LetterboxDetector.detectContentBounds(
            rowMean = rowMeanBars,
            rowHighPercentile = rowHighBars,
            colMean = colMeanFull,
            colHighPercentile = colHighFull
        )
        assertTrue(cropped.hasMeaningfulCrop)
        assertTrue(cropped.heightFraction in 0.45f..0.55f)
        assertEquals(1.0f, cropped.widthFraction, 0.001f)

        // Scène de nuit très sombre : ne doit PAS être recadrée abusivement
        val darkRowMean = DoubleArray(height) { 6.0 }
        val darkRowHigh = IntArray(height) { 12 }
        val darkColMean = DoubleArray(width) { 6.0 }
        val darkColHigh = IntArray(width) { 12 }

        val uncropped = com.obstudio.app.media.LetterboxDetector.detectContentBounds(
            rowMean = darkRowMean,
            rowHighPercentile = darkRowHigh,
            colMean = darkColMean,
            colHighPercentile = darkColHigh
        )
        assertTrue(!uncropped.hasMeaningfulCrop)
    }

    @Test
    fun `auto split generates clean sequential segments without tiny orphan tails`() {
        val segments95s = MediaGeometry.computeVideoSegments(95_000L, AutoSplitMode.SECONDS_30)
        assertEquals(4, segments95s.size)
        assertEquals(0L..30_000L, segments95s[0])
        assertEquals(30_000L..60_000L, segments95s[1])
        assertEquals(60_000L..90_000L, segments95s[2])
        assertEquals(90_000L..95_000L, segments95s[3])

        // 31 s avec découpe 30 s : absorbe le résidu de 1 s (< 1,5 s) en 1 seul segment
        val segments31s = MediaGeometry.computeVideoSegments(31_000L, AutoSplitMode.SECONDS_30)
        assertEquals(1, segments31s.size)
        assertEquals(0L..31_000L, segments31s[0])

        val segments125s = MediaGeometry.computeVideoSegments(125_000L, AutoSplitMode.SECONDS_60)
        assertEquals(3, segments125s.size)
        assertEquals(0L..60_000L, segments125s[0])
        assertEquals(60_000L..120_000L, segments125s[1])
        assertEquals(120_000L..125_000L, segments125s[2])
    }

    @Test
    fun `50MP and 108MP photo subsampling avoids OOM while preserving sharpness`() {
        // 108 MP (12000 x 9000) vers 2560 x 1920 -> inSampleSize = 4 (3000 x 2250 en RAM)
        val sample108Mp = MediaGeometry.computeInSampleSize(
            rawWidth = 12000,
            rawHeight = 9000,
            targetWidth = 2560,
            targetHeight = 1920
        )
        assertEquals(4, sample108Mp)

        // 50 MP (8160 x 6120) vers 1600 x 1200 -> inSampleSize = 4 (2040 x 1530 en RAM)
        val sample50Mp = MediaGeometry.computeInSampleSize(
            rawWidth = 8160,
            rawHeight = 6120,
            targetWidth = 1600,
            targetHeight = 1200
        )
        assertEquals(4, sample50Mp)
    }

    @Test
    fun `image target dimensions obey Standard and HD presets`() {
        val (stdW, stdH) = MediaGeometry.computeTargetImageDimensions(
            srcWidth = 8160,
            srcHeight = 6120,
            preset = ImagePreset.STANDARD_STATUS,
            cropTo9By16 = false
        )
        assertEquals(1600, stdW)
        assertEquals(1200, stdH)

        val (hdW, hdH) = MediaGeometry.computeTargetImageDimensions(
            srcWidth = 8160,
            srcHeight = 6120,
            preset = ImagePreset.HD_WHATSAPP,
            cropTo9By16 = false
        )
        assertEquals(2560, hdW)
        assertEquals(1920, hdH)

        val (cropW, cropH) = MediaGeometry.computeTargetImageDimensions(
            srcWidth = 4000,
            srcHeight = 3000,
            preset = ImagePreset.STANDARD_STATUS,
            cropTo9By16 = true
        )
        assertEquals(1080, cropW)
        assertEquals(1920, cropH)
    }

    @Test
    fun `formatters produce French units and percentages`() {
        assertEquals("01:35", FormatUtils.formatDuration(95_000L))
        assertEquals(75, FormatUtils.computeSavedPercent(100_000_000L, 25_000_000L))
        assertEquals(25, FormatUtils.computeKeptPercent(100_000_000L, 25_000_000L))
        assertTrue(FormatUtils.formatFileSize(12_582_912L).contains("Mo"))
    }
}
