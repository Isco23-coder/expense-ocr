package app.expensetracker.update

import java.io.File
import java.io.InputStream
import java.net.SocketTimeoutException
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumingDownloadTest {
    private val data = Random(1).nextBytes(1_000_000)
    private val part = File.createTempFile("apk", ".part")
    private val asked = mutableListOf<Long>()

    @After fun clean() { part.delete() }

    /** Gives [limit] bytes from [from], then stalls like a dead connection. */
    private fun stalling(from: Int, limit: Int) = object : InputStream() {
        var at = from
        override fun read() = throw UnsupportedOperationException()
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (at >= data.size) return -1
            if (at >= from + limit) throw SocketTimeoutException("timeout")
            val n = minOf(len, from + limit - at, data.size - at)
            data.copyInto(b, off, at, at + n)
            at += n
            return n
        }
    }

    private fun run(resumes: Boolean = true, limit: Int) = runBlocking {
        ResumingDownload.run(part, data.size.toLong(), { from ->
            asked += from
            val start = if (resumes) from else 0L
            ResumingDownload.Answer(start, stalling(start.toInt(), limit))
        }, {}, pauseMs = 0)
    }

    @Test fun aConnectionThatKeepsStallingStillFinishes() {
        run(limit = 150_000)
        assertArrayEquals(data, part.readBytes())
        assertEquals(listOf(0L, 150_000L, 300_000L, 450_000L, 600_000L, 750_000L, 900_000L), asked)
    }

    @Test fun aDeadConnectionGivesUpButKeepsWhatItHas() {
        part.writeBytes(data.copyOf(400_000))
        val e = assertThrows(java.io.IOException::class.java) { run(limit = 0) }
        assertTrue(e.message!!.contains("40%"))
        assertEquals(400_000L, part.length())
        // The next tap goes on from there.
        asked.clear()
        run(limit = data.size)
        assertEquals(listOf(400_000L), asked)
        assertArrayEquals(data, part.readBytes())
    }

    @Test fun aMissingNetworkIsExplainedInPlainWords() {
        val t = Updater.explain(java.net.UnknownHostException("Unable to resolve host \"raw.githubusercontent.com\""))
        assertTrue("internet" in t && "raw." !in t)
    }

    @Test fun aServerThatCannotResumeStartsOverCleanly() {
        part.writeBytes(data.copyOf(400_000))
        run(resumes = false, limit = data.size)
        assertArrayEquals(data, part.readBytes())
    }
}
