package com.colourstore.retouch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenter
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenterResult
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Independent classical retoucher.
 * MediaPipe multiclass (Apache-2.0): class 2 = body skin, class 3 = face skin.
 * Frequency separation + local luminance + edge-aware mask blending from first principles.
 */
class ClassicalRetoucher(private val context: Context) {

    private var segmenter: ImageSegmenter? = null

    companion object {
        private const val CLASS_BODY_SKIN = 2
        private const val CLASS_FACE_SKIN = 3
        private const val MAX_PROCESS_LONG_SIDE = 3000 // safety for high-res memory
    }

    init {
        try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath("selfie_multiclass_256x256.tflite")
                .build()
            val options = ImageSegmenter.ImageSegmenterOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.IMAGE)
                .setOutputCategoryMask(true)
                .setOutputConfidenceMasks(false)
                .build()
            segmenter = ImageSegmenter.createFromOptions(context, options)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun process(src: Bitmap, intensity: Float): Bitmap {
        if (intensity <= 0.01f) return src.copy(src.config, true)

        // Memory-safe: work on a downsized copy if enormous, then we still return full-size by applying effect carefully.
        // For simplicity and reliability on S23 Ultra we process at most MAX_PROCESS_LONG_SIDE and scale the result back if needed.
        val longSide = max(src.width, src.height)
        val scale = if (longSide > MAX_PROCESS_LONG_SIDE) MAX_PROCESS_LONG_SIDE.toFloat() / longSide else 1f
        val workSrc = if (scale < 1f) {
            Bitmap.createScaledBitmap(src, (src.width * scale).roundToInt(), (src.height * scale).roundToInt(), true)
        } else src

        val skinMask = getSkinMask(workSrc) ?: run {
            if (workSrc !== src) workSrc.recycle()
            return src.copy(src.config, true)
        }

        val processed = applyFrequencySeparation(workSrc, skinMask, intensity)
        skinMask.recycle()
        if (workSrc !== src) workSrc.recycle()

        // Scale result back to original dimensions if we downsampled
        return if (scale < 1f) {
            val full = Bitmap.createScaledBitmap(processed, src.width, src.height, true)
            processed.recycle()
            full
        } else processed
    }

    private fun getSkinMask(bitmap: Bitmap): Bitmap? {
        val seg = segmenter ?: return null
        val mpImage: MPImage = BitmapImageBuilder(bitmap).build()
        val result: ImageSegmenterResult = try {
            seg.segment(mpImage)
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }

        val categoryMp = result.categoryMask().orElse(null) ?: return null
        val byteBuffer: ByteBuffer = try {
            ByteBufferExtractor.extract(categoryMp)
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }

        val catW = categoryMp.width
        val catH = categoryMp.height
        val skinSmall = Bitmap.createBitmap(catW, catH, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(catW * catH)

        byteBuffer.rewind()
        for (i in 0 until catW * catH) {
            val cls = byteBuffer.get().toInt() and 0xFF
            // Face skin (3) and body skin (2)
            pixels[i] = if (cls == CLASS_FACE_SKIN || cls == CLASS_BODY_SKIN) {
                Color.argb(255, 255, 255, 255)
            } else {
                Color.argb(0, 0, 0, 0)
            }
        }
        skinSmall.setPixels(pixels, 0, catW, 0, 0, catW, catH)

        // Bilinear upsample to working size + simple edge feather (box blur approx)
        val upsampled = Bitmap.createScaledBitmap(skinSmall, bitmap.width, bitmap.height, true)
        skinSmall.recycle()

        // Light edge-aware feather: blur the alpha a little so transitions are soft
        return featherMask(upsampled)
    }

    private fun featherMask(mask: Bitmap): Bitmap {
        val w = mask.width
        val h = mask.height
        val src = IntArray(w * h)
        mask.getPixels(src, 0, w, 0, 0, w, h)
        val dst = IntArray(w * h)
        val radius = 2
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sum = 0
                var cnt = 0
                for (dy in -radius..radius) {
                    val yy = y + dy
                    if (yy < 0 || yy >= h) continue
                    for (dx in -radius..radius) {
                        val xx = x + dx
                        if (xx < 0 || xx >= w) continue
                        val a = (src[yy * w + xx] shr 24) and 0xFF
                        sum += a
                        cnt++
                    }
                }
                val a = if (cnt > 0) sum / cnt else 0
                dst[y * w + x] = Color.argb(a, 255, 255, 255)
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(dst, 0, w, 0, 0, w, h)
        mask.recycle()
        return out
    }

    private fun applyFrequencySeparation(src: Bitmap, mask: Bitmap, intensity: Float): Bitmap {
        val w = src.width
        val h = src.height
        val result = src.copy(Bitmap.Config.ARGB_8888, true)
        val srcPixels = IntArray(w * h)
        val maskPixels = IntArray(w * h)
        src.getPixels(srcPixels, 0, w, 0, 0, w, h)
        mask.getPixels(maskPixels, 0, w, 0, 0, w, h)

        // Low-frequency via simple box blur (3x3). High-freq = residual.
        val low = IntArray(w * h)
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                var r = 0; var g = 0; var b = 0; var c = 0
                for (dy in -1..1) for (dx in -1..1) {
                    val p = srcPixels[(y + dy) * w + (x + dx)]
                    r += (p shr 16) and 0xFF
                    g += (p shr 8) and 0xFF
                    b += p and 0xFF
                    c++
                }
                low[y * w + x] = Color.rgb(r / c, g / c, b / c)
            }
        }

        val strength = (intensity * 0.35f).coerceIn(0f, 0.6f) // conservative, texture-preserving
        val resPixels = IntArray(w * h)

        for (i in srcPixels.indices) {
            val orig = srcPixels[i]
            val lowC = if (i < low.size && low[i] != 0) low[i] else orig
            val maskA = (maskPixels[i] shr 24) and 0xFF
            val blend = (maskA / 255f) * strength

            if (blend < 0.01f) {
                resPixels[i] = orig
                continue
            }

            val or = (orig shr 16) and 0xFF
            val og = (orig shr 8) and 0xFF
            val ob = orig and 0xFF
            val lr = (lowC shr 16) and 0xFF
            val lg = (lowC shr 8) and 0xFF
            val lb = lowC and 0xFF

            // High-frequency residual (preserves pores/texture)
            val hr = or - lr
            val hg = og - lg
            val hb = ob - lb

            // Mild luminance evening on low frequency only
            val target = 128
            val corrR = (lr * (1 - blend) + target * blend).roundToInt().coerceIn(0, 255)
            val corrG = (lg * (1 - blend) + target * blend).roundToInt().coerceIn(0, 255)
            val corrB = (lb * (1 - blend) + target * blend).roundToInt().coerceIn(0, 255)

            val nr = (corrR + hr).coerceIn(0, 255)
            val ng = (corrG + hg).coerceIn(0, 255)
            val nb = (corrB + hb).coerceIn(0, 255)

            resPixels[i] = Color.rgb(nr, ng, nb)
        }

        result.setPixels(resPixels, 0, w, 0, 0, w, h)
        return result
    }
}
