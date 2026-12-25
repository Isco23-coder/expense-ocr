package app.expensetracker.statement

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.OutputStreamWriter
import java.io.ByteArrayOutputStream

/** One word printed in a PDF and where it stands on its page (points, y grows downwards). */
data class PdfWord(val text: String, val left: Float, val right: Float, val y: Float, val height: Float)

/**
 * Reads the words that are stored in a PDF. Nothing is recognised from a picture: a digit comes out
 * exactly as the bank wrote it. The file and its password stay on the phone and are not kept.
 */
object PdfText {
    class PasswordNeeded : Exception()

    /** The words of every page. Throws [PasswordNeeded] when [password] does not open the file. */
    fun read(context: Context, bytes: ByteArray, password: String): List<List<PdfWord>> {
        PDFBoxResourceLoader.init(context)
        val doc = try {
            PDDocument.load(bytes, password)
        } catch (e: InvalidPasswordException) {
            throw PasswordNeeded()
        }
        return doc.use { d ->
            (1..d.numberOfPages).map { page ->
                Collector().apply {
                    startPage = page
                    endPage = page
                    writeText(d, OutputStreamWriter(ByteArrayOutputStream()))
                }.words()
            }
        }
    }

    private class Collector : PDFTextStripper() {
        private val glyphs = mutableListOf<TextPosition>()

        override fun processTextPosition(text: TextPosition) {
            glyphs += text
        }

        /** Glyphs on one baseline, cut into words at spaces and at gaps wider than a letter gap. */
        fun words(): List<PdfWord> {
            val lines = mutableListOf<MutableList<TextPosition>>()
            glyphs.sortedBy { it.yDirAdj }.forEach { g ->
                val line = lines.lastOrNull()
                if (line != null && g.yDirAdj - line.first().yDirAdj <= 1.5f) line += g else lines += mutableListOf(g)
            }
            return lines.flatMap { line ->
                val out = mutableListOf<PdfWord>()
                var word = mutableListOf<TextPosition>()
                fun flush() {
                    if (word.isNotEmpty()) {
                        val last = word.maxOf { it.xDirAdj + it.widthDirAdj }
                        out += PdfWord(word.joinToString("") { it.unicode }, word.first().xDirAdj, last, word.first().yDirAdj, word.maxOf { it.fontSizeInPt })
                    }
                    word = mutableListOf()
                }
                line.sortedBy { it.xDirAdj }.forEach { g ->
                    if (g.unicode.isNullOrBlank()) { flush(); return@forEach }
                    val prev = word.lastOrNull()
                    if (prev != null && g.xDirAdj - (prev.xDirAdj + prev.widthDirAdj) > prev.fontSizeInPt * 0.25f) flush()
                    word += g
                }
                flush()
                out
            }
        }
    }
}
