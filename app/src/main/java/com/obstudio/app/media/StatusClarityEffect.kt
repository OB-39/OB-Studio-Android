package com.obstudio.app.media

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * Effet GPU léger (OpenGL ES 2.0) calibré pour aider la vidéo à survivre au transcodeur final
 * des Statuts WhatsApp (~1,5 Mbps / ~3,1 Mo pour 16 s) :
 * 1. Débruitage doux préservant les contours (supprime le grain basse lumière qui dévore le débit)
 * 2. Micro-accentuation (unsharp mask subtil) sur le signal débruité (compense le flou de WhatsApp)
 * 3. Micro-contraste léger pour préserver la lisibilité des scènes sombres / écrans LED
 *
 * 100 % hors ligne, zéro dépendance native lourde, compatible avec les téléphones de 4 Go de RAM.
 */
@OptIn(UnstableApi::class)
class StatusClarityEffect(
    private val denoiseStrength: Float = 0.28f,
    private val sharpenStrength: Float = 0.36f,
    private val microContrast: Float = 1.05f
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return StatusClarityShaderProgram(
            useHdr = useHdr,
            denoiseStrength = denoiseStrength,
            sharpenStrength = sharpenStrength,
            microContrast = microContrast
        )
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return denoiseStrength <= 0f && sharpenStrength <= 0f && microContrast == 1f
    }
}

@OptIn(UnstableApi::class)
private class StatusClarityShaderProgram(
    private val useHdr: Boolean,
    private val denoiseStrength: Float,
    private val sharpenStrength: Float,
    private val microContrast: Float
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity= */ 1) {

    private val glProgram: GlProgram = try {
        GlProgram(VERTEX_SHADER, FRAGMENT_SHADER).apply {
            setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                /* size= */ 4
            )
            setFloatUniform("uDenoise", denoiseStrength)
            setFloatUniform("uSharpen", sharpenStrength)
            setFloatUniform("uContrast", if (useHdr) 1.0f else microContrast)
            setIntUniform("uIsHdr", if (useHdr) 1 else 0)
        }
    } catch (e: GlUtil.GlException) {
        throw VideoFrameProcessingException(e)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        val safeW = inputWidth.coerceAtLeast(1)
        val safeH = inputHeight.coerceAtLeast(1)
        try {
            glProgram.use()
            glProgram.setFloatsUniform("uTexelSize", floatArrayOf(1f / safeW, 1f / safeH))
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
        return Size(safeW, safeH)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, /* texUnitIndex= */ 0)
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun release() {
        super.release()
        try {
            glProgram.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = (aFramePosition.xy + 1.0) * 0.5;
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexelSize;
            uniform float uDenoise;
            uniform float uSharpen;
            uniform float uContrast;
            uniform int uIsHdr;
            varying vec2 vTexSamplingCoord;

            float luma(vec3 c) {
                return dot(c, vec3(0.299, 0.587, 0.114));
            }

            void main() {
                vec4 baseSample = texture2D(uTexSampler, vTexSamplingCoord);
                vec3 c0 = baseSample.rgb;
                vec3 cN = texture2D(uTexSampler, vTexSamplingCoord + vec2(0.0, uTexelSize.y)).rgb;
                vec3 cS = texture2D(uTexSampler, vTexSamplingCoord - vec2(0.0, uTexelSize.y)).rgb;
                vec3 cE = texture2D(uTexSampler, vTexSamplingCoord + vec2(uTexelSize.x, 0.0)).rgb;
                vec3 cW = texture2D(uTexSampler, vTexSamplingCoord - vec2(uTexelSize.x, 0.0)).rgb;

                // Débruitage bilateral rapide en croix (préserve les contours nets)
                float l0 = luma(c0);
                float sigmaInv = 22.0;
                float wN = exp(-abs(luma(cN) - l0) * sigmaInv);
                float wS = exp(-abs(luma(cS) - l0) * sigmaInv);
                float wE = exp(-abs(luma(cE) - l0) * sigmaInv);
                float wW = exp(-abs(luma(cW) - l0) * sigmaInv);
                float wSum = 1.0 + wN + wS + wE + wW;
                vec3 denoised = (c0 + cN * wN + cS * wS + cE * wE + cW * wW) / wSum;
                vec3 smoothBase = mix(c0, denoised, uDenoise);

                // Micro-accentuation (unsharp mask sur la base lissée pour ne pas amplifier le grain)
                vec3 blur = (cN + cS + cE + cW) * 0.25;
                vec3 detail = smoothBase - blur;
                // Limite douce du halo sur les contrastes extrêmes (écrans LED / sous-titres)
                detail = clamp(detail, vec3(-0.08), vec3(0.08));
                vec3 sharpened = smoothBase + detail * uSharpen;

                vec3 result;
                if (uIsHdr == 1) {
                    result = max(sharpened, vec3(0.0));
                } else {
                    result = clamp((sharpened - 0.5) * uContrast + 0.5, vec3(0.0), vec3(1.0));
                }

                gl_FragColor = vec4(result, baseSample.a);
            }
        """
    }
}
