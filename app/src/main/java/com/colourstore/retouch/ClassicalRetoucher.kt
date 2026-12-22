package com.colourstore.retouch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenter
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenterResult
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Independent classical retoucher (Mode A).
 * MediaPipe is initialised only on first process() call, never on app launch.
 * Skin mask: class 2 = body skin, class 3 = face skin.
 * Frequency separation + local luminance correction constrained to the mask.
 */
class ClassicalRetoucher(private val context: Context) {

    private var segmenter: ImageSegmenter? = null
    private var initAttempted = false

    companion object {
        private const val TAG = "ClassicalRetoucher"
        private const val CLASS_BODY_SKIN = 2
        private const val CLASS_FACE_SKIN = 3
        private const val MAX_PROCESS_LONG_SIDE = 2500
        private const val MODEL_NAME = "selfie_multiclass_256x256.tflite"
    }

    private fun ensureSegmenter(): ImageSegmenter? {
        if (initAttempted) return segmenter
        initAttempted = true
        return try {
            context.assets.open(MODEL_NAME).use { /* exists */ }
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(MODEL_NAME)
                .build()
            val options = ImageSegmenter.ImageSegmenterOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.IMAGE)
                .setOutputCategoryMask(true)
                .setOutputConfidenceMasks(false)
                .build()
            segmenter = ImageSegmenter.createFromOptions(context, options)
            Log.i(TAG, "MediaPipe segmenter ready")
            segmenter
        } catch (t: Throwable) {
            Log.e(TAG, "MediaPipe init failed — continuing without mask", t)
            null
        }
    }

    fun process(src: Bitmap, intensity: Float): Bitmap {
        if (intensity <= 0.01f) return src.copy(src.config ?: Bitmap.Config.ARGB_8888, true)

        val longSide = max(src.width, src.height)
        val scale = if (longSide > MAX_PROCESS_LONG_SIDE) MAX_PROCESS_LONG_SIDE.toFloat() / longSide else 1f
        val workSrc = if (scale < 1f) {
            Bitmap.createScaledBitmap(src, (src.width * scale).roundToInt(), (src.height * scale).roundToInt(), true)
        } else src

        val skinMask = getSkinMask(workSrc) ?: createFallbackMask(workSrc)
        val processed = applyFrequencySeparation(workSrc, skinMask, intensity)
        skinMask.recycle()
        if (workSrc !== src) workSrc.recycle()

        return if (scale < 1f) {
            val full = Bitmap.createScaledBitmap(processed, src.width, src.height, true)
            processed.recycle()
            full
        } else processed
    }

    private fun createFallbackMask(bitmap: Bitmap): Bitmap {
        val bmp = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.argb(160, 255, 255, 255))
        return bmp
    }

    private fun getSkinMask(bitmap: Bitmap): Bitmap? {
        val seg = ensureSegmenter() ?: return null
        return try {
            val mpImage: MPImage = BitmapImageBuilder(bitmap).build()
            val result: ImageSegmenterResult = seg.segment(mpImage)
            val categoryMp = result.categoryMask().orElse(null) ?: return null
            val byteBuffer: ByteBuffer = ByteBufferExtractor.extract(categoryMp)

            val catW = categoryMp.width
            val catH = categoryMp.height
            val skinSmall = Bitmap.createBitmap(catW, catH, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(catW * catH)

            byteBuffer.rewind()
            for (i in 0 until catW * catH) {
                val cls = byteBuffer.get().toInt() and 0xFF
                pixels[i] = if (cls == CLASS_FACE_SKIN || cls == CLASS_BODY_SKIN) {
                    Color.argb(255, 255, 255, 255)
                } else {
                    Color.argb(0, 0, 0, 0)
                }
            }
            skinSmall.setPixels(pixels, 0, catW, 0, 0, catW, catH)

            val upsampled = Bitmap.createScaledBitmap(skinSmall, bitmap.width, bitmap.height, true)
            skinSmall.recycle()
            featherMask(upsampled)
        } catch (t: Throwable) {
            Log.e(TAG, "Skin mask failed", t)
            null
        }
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

        val strength = (intensity * 0.4f).coerceIn(0f, 0.7f)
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

            val hr = or - lr
            val hg = og - lg
            val hb = ob - lb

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
