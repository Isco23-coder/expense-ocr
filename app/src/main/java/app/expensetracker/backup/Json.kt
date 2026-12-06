package app.expensetracker.backup

/** Just enough JSON for the backup file: objects, lists, text, whole numbers, true/false and null. */
internal object Json {
    class ParseError(message: String) : Exception(message)

    fun write(v: Any?): String = StringBuilder().also { write(v, it) }.toString()

    private fun write(v: Any?, sb: StringBuilder) {
        when (v) {
            null -> sb.append("null")
            is String -> quote(v, sb)
            is Boolean, is Long, is Int -> sb.append(v.toString())
            is Map<*, *> -> {
                sb.append('{')
                var first = true
                for ((k, value) in v) {
                    if (!first) sb.append(',')
                    first = false
                    quote(k as String, sb)
                    sb.append(':')
                    write(value, sb)
                }
                sb.append('}')
            }
            is List<*> -> {
                sb.append('[')
                v.forEachIndexed { i, item -> if (i > 0) sb.append(','); write(item, sb) }
                sb.append(']')
            }
            else -> throw IllegalArgumentException("Can't write ${v::class}")
        }
    }

    private fun quote(s: String, sb: StringBuilder) {
        sb.append('"')
        for (c in s) when {
            c == '"' -> sb.append("\\\"")
            c == '\\' -> sb.append("\\\\")
            c == '\n' -> sb.append("\\n")
            c == '\r' -> sb.append("\\r")
            c == '\t' -> sb.append("\\t")
            c < ' ' -> sb.append("\\u%04x".format(c.code))
            else -> sb.append(c)
        }
        sb.append('"')
    }

    /** Maps become Map<String, Any?>, lists List<Any?>, numbers Long. */
    fun parse(text: String): Any? {
        val p = Parser(text)
        val v = p.value()
        p.skip()
        if (!p.done()) throw ParseError("Extra text after the end")
        return v
    }

    private class Parser(val s: String) {
        var i = 0
        fun done() = i >= s.length
        fun skip() { while (i < s.length && s[i].isWhitespace()) i++ }
        private fun fail(what: String): Nothing = throw ParseError("$what at $i")

        fun value(): Any? {
            skip()
            if (done()) fail("Unexpected end")
            return when (val c = s[i]) {
                '{' -> obj()
                '[' -> list()
                '"' -> str()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> if (c == '-' || c.isDigit()) num() else fail("Unexpected '$c'")
            }
        }

        private fun lit(word: String, v: Any?): Any? {
            if (!s.startsWith(word, i)) fail("Bad word")
            i += word.length
            return v
        }

        private fun num(): Long {
            val start = i
            if (s[i] == '-') i++
            while (i < s.length && s[i].isDigit()) i++
            if (i < s.length && (s[i] == '.' || s[i] == 'e' || s[i] == 'E')) fail("Fractions are not used")
            return s.substring(start, i).toLongOrNull() ?: fail("Bad number")
        }

        private fun str(): String {
            i++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (done()) fail("Unterminated text")
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (done()) fail("Unterminated text")
                        when (val e = s[i++]) {
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000c')
                            '/', '\\', '"' -> sb.append(e)
                            'u' -> {
                                val hex = s.substring(i, (i + 4).coerceAtMost(s.length))
                                if (hex.length < 4) fail("Bad escape")
                                sb.append((hex.toIntOrNull(16) ?: fail("Bad escape")).toChar())
                                i += 4
                            }
                            else -> fail("Bad escape")
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }

        private fun list(): List<Any?> {
            i++
            val out = ArrayList<Any?>()
            skip()
            if (i < s.length && s[i] == ']') { i++; return out }
            while (true) {
                out += value()
                skip()
                if (done()) fail("Unterminated list")
                when (s[i++]) { ',' -> continue; ']' -> return out; else -> fail("Expected , or ]") }
            }
        }

        private fun obj(): Map<String, Any?> {
            i++
            val out = LinkedHashMap<String, Any?>()
            skip()
            if (i < s.length && s[i] == '}') { i++; return out }
            while (true) {
                skip()
                if (done() || s[i] != '"') fail("Expected a name")
                val k = str()
                skip()
                if (done() || s[i++] != ':') fail("Expected :")
                out[k] = value()
                skip()
                if (done()) fail("Unterminated object")
                when (s[i++]) { ',' -> continue; '}' -> return out; else -> fail("Expected , or }") }
            }
        }
    }
}
