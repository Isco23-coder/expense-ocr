package app.expensetracker.update

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

/**
 * Downloads into [part], going on from the bytes it already holds. A dropped or stalled connection is
 * tried again by itself; it only gives up after [MAX_STALLS] tries in a row that brought nothing new.
 * The bytes stay in [part] then, so the next attempt continues too.
 */
internal object ResumingDownload {
    /** What the server sent: [from] is where the bytes start (0 when it ignored the request to resume). */
    class Answer(val from: Long, val body: InputStream)

    const val MAX_STALLS = 5

    suspend fun run(part: File, size: Long, connect: (from: Long) -> Answer, onProgress: (Float) -> Unit, pauseMs: Long = 2_000) {
        if (part.length() > size) part.delete()
        var stalls = 0
        while (part.length() < size) {
            val before = part.length()
            var failure: IOException? = null
            try {
                val answer = connect(before)
                answer.body.use { input ->
                    FileOutputStream(part, answer.from == before && before > 0).use { output ->
                        var done = if (answer.from == before) before else 0L
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            done += n
                            onProgress((done.toFloat() / size).coerceIn(0f, 1f))
                        }
                    }
                }
            } catch (e: IOException) {
                failure = e
            }
            if (part.length() >= size) break
            if (part.length() > before) stalls = 0 else stalls++
            if (stalls >= MAX_STALLS) throw IOException("The connection is too slow or was lost. Update again to continue from ${part.length() * 100 / size}%.", failure)
            delay(pauseMs * (stalls + 1))
        }
    }
}
