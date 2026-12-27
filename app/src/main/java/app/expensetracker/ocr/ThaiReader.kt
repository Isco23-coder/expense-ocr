package app.expensetracker.ocr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** A piece of a picture: ARGB pixels, row by row. */
class Pixels(val argb: IntArray, val width: Int, val height: Int) {
    init { require(argb.size == width * height) }

    fun crop(left: Int, top: Int, right: Int, bottom: Int): Pixels {
        val l = left.coerceIn(0, width - 1)
        val t = top.coerceIn(0, height - 1)
        val w = right.coerceIn(l + 1, width) - l
        val h = bottom.coerceIn(t + 1, height) - t
        val out = IntArray(w * h)
        for (y in 0 until h) argb.copyInto(out, y * w, (t + y) * width + l, (t + y) * width + l + w)
        return Pixels(out, w, h)
    }

    /** Cuts the empty border away, and anything after a wide gap (a sign or icon beside the name). Null when empty. */
    fun trimmed(pad: Int = 4): Pixels? {
        val light = IntArray(argb.size) { i -> argb[i].let { ((it shr 16 and 255) * 299 + (it shr 8 and 255) * 587 + (it and 255) * 114) / 1000 } }
        val paper = light.copyOf().also { it.sort() }[light.size / 2]
        fun ink(x: Int, y: Int) = abs(light[y * width + x] - paper) > 60
        val columns = (0 until width).filter { x -> (0 until height).any { ink(x, it) } }
        if (columns.isEmpty()) return null
        var end = columns.first()
        for (x in columns) { if (x - end > height * 1.5) break; end = x }
        val rows = (0 until height).filter { y -> (columns.first()..end).any { ink(it, y) } }
        return crop(columns.first() - pad, rows.first() - pad, end + pad + 1, rows.last() + pad + 1)
    }
}

/** Reads one line of Thai or English text on the device. */
class ThaiReader(model: ByteArray, private val letters: List<String>) : AutoCloseable {
    data class Reading(val text: String, val confidence: Float)

    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession = OrtSession.SessionOptions().use { o ->
        o.setIntraOpNumThreads(2)
        env.createSession(model, o)
    }

    fun read(line: Pixels): Reading {
        val w = max(16, (HEIGHT * line.width / line.height.toFloat()).roundToInt()).coerceAtMost(MAX_WIDTH)
        val input = FloatBuffer.wrap(prepare(line, w))
        return OnnxTensor.createTensor(env, input, longArrayOf(1, 3, HEIGHT.toLong(), max(w, MIN_WIDTH).toLong())).use { x ->
            session.run(mapOf(session.inputNames.first() to x)).use { r ->
                @Suppress("UNCHECKED_CAST")
                decode((r.get(0).value as Array<Array<FloatArray>>)[0])
            }
        }
    }

    /** Scales to the height the model expects; blue, green and red planes from -1 to 1, padded with 0. */
    private fun prepare(p: Pixels, w: Int): FloatArray {
        val full = max(w, MIN_WIDTH)
        val out = FloatArray(3 * HEIGHT * full)
        for (y in 0 until HEIGHT) {
            val sy = ((y + 0.5f) * p.height / HEIGHT - 0.5f).coerceIn(0f, p.height - 1f)
            val y0 = sy.toInt()
            val y1 = minOf(y0 + 1, p.height - 1)
            val fy = sy - y0
            for (x in 0 until w) {
                val sx = ((x + 0.5f) * p.width / w - 0.5f).coerceIn(0f, p.width - 1f)
                val x0 = sx.toInt()
                val x1 = minOf(x0 + 1, p.width - 1)
                val fx = sx - x0
                for (c in 0..2) {
                    fun v(px: Int, py: Int) = (p.argb[py * p.width + px] shr (8 * c) and 255).toFloat()
                    val top = v(x0, y0) * (1 - fx) + v(x1, y0) * fx
                    val bottom = v(x0, y1) * (1 - fx) + v(x1, y1) * fx
                    out[(c * HEIGHT + y) * full + x] = (top * (1 - fy) + bottom * fy) / 127.5f - 1f
                }
            }
        }
        return out
    }

    /** At each step the likeliest letter; repeats and blanks (0) are dropped. The last class is a space. */
    private fun decode(steps: Array<FloatArray>): Reading {
        val text = StringBuilder()
        var last = 0
        var sum = 0f
        var n = 0
        for (s in steps) {
            var best = 0
            for (i in s.indices) if (s[i] > s[best]) best = i
            if (best != 0 && best != last) {
                text.append(letters.getOrNull(best - 1) ?: " ")
                sum += s[best]
                n++
            }
            last = best
        }
        return Reading(text.toString().trim(), if (n == 0) 0f else sum / n)
    }

    override fun close() = session.close()

    private companion object {
        const val HEIGHT = 48
        const val MIN_WIDTH = 320
        const val MAX_WIDTH = 1600
    }
}
