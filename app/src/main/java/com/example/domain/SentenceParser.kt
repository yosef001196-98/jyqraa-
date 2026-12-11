package com.example.domain

import kotlin.math.max
import kotlin.math.min

data class ParsedSentence(
    val index: Int,
    val text: String,
    val isNewParagraph: Boolean,
)

object SentenceParser {

    private val ABBREV_REGEX = Regex(
        """(?:^|[\s"“(])(?:Mr|Mrs|Ms|Dr|Prof|Sr|Jr|St|Mt|vs|etc|No|Inc|Ltd|Co|Gen|Col|Lt|Capt|Sgt|e\.g|i\.e|U\.S|U\.K)\.["”’')]*$""",
        RegexOption.IGNORE_CASE,
    )
    private val SINGLE_INITIAL_REGEX = Regex("""(?:^|\s)[A-Z]\.$""")
    private val TRAILING_DIGIT_DOT_REGEX = Regex("""\d\.$""")
    private val LEADING_DIGIT_REGEX = Regex("""^\d""")
    private val LEADING_LOWER_REGEX = Regex("""^\s*[a-z]""")
    private val RAW_SENTENCE_REGEX = Regex("""[^.!?]+[.!?]+["”’')\]]*\s*|[^.!?]+$""")
    private val WORD_REGEX = Regex("""[A-Za-z0-9\u00C0-\uFFFF'’-]+""")
    private val PUNCT_PAUSE_REGEX = Regex("""[,;:]""")
    private val NEWLINES_REGEX = Regex("""\n+""")
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val CARRIAGE_RETURN_REGEX = Regex("\r")

    fun splitSentences(text: String, lineMode: Boolean): List<ParsedSentence> {
        val out = mutableListOf<ParsedSentence>()
        // These used to be built inside the loop, which compiled a fresh pattern per paragraph.
        val paragraphs = CARRIAGE_RETURN_REGEX.replace(text, "").split(NEWLINES_REGEX)
        for (rawPar in paragraphs) {
            val par = WHITESPACE_REGEX.replace(rawPar, " ").trim()
            if (par.isEmpty()) continue
            if (lineMode) {
                out.add(ParsedSentence(index = out.size, text = par, isNewParagraph = false))
                continue
            }
            val rawChunks = RAW_SENTENCE_REGEX.findAll(par).map { it.value }.toList().ifEmpty { listOf(par) }
            val buf = StringBuilder()
            var firstInParagraph = true
            rawChunks.forEachIndexed { idx, chunk ->
                buf.append(chunk)
                val trimmed = buf.toString().trim()
                val next = rawChunks.getOrNull(idx + 1)
                val shouldJoin = ABBREV_REGEX.containsMatchIn(trimmed) ||
                    SINGLE_INITIAL_REGEX.containsMatchIn(trimmed) ||
                    (next != null && TRAILING_DIGIT_DOT_REGEX.containsMatchIn(trimmed) && LEADING_DIGIT_REGEX.containsMatchIn(next)) ||
                    (next != null && LEADING_LOWER_REGEX.containsMatchIn(next))
                if (shouldJoin && next != null) {
                    return@forEachIndexed
                }
                if (trimmed.isNotEmpty()) {
                    out.add(
                        ParsedSentence(
                            index = out.size,
                            text = trimmed,
                            isNewParagraph = firstInParagraph && out.isNotEmpty(),
                        ),
                    )
                    firstInParagraph = false
                }
                buf.clear()
            }
        }
        return out
    }

    private fun wordWeight(sentence: ParsedSentence): Double {
        val words = max(1, WORD_REGEX.findAll(sentence.text).count())
        val pauses = PUNCT_PAUSE_REGEX.findAll(sentence.text).count()
        return words + 0.3 * pauses + 1.2 + (if (sentence.isNewParagraph) 1.5 else 0.0)
    }

    /**
     * Computes start timestamps (ms) for each sentence using weighted interpolation between exact
     * user-synced or subtitle-imported anchors.
     */
    fun computeSentenceTimingsMs(
        sentences: List<ParsedSentence>,
        durationMs: Long,
        syncedTimesMs: Map<Int, Long>,
    ): List<Long> {
        val n = sentences.size
        if (n == 0 || durationMs <= 0L) return emptyList()

        val weights = sentences.map { wordWeight(it) }
        val anchors = syncedTimesMs.entries
            .filter { it.key in 0 until n && it.value >= 0L }
            .map { it.key to min(it.value, durationMs) }
            .sortedBy { it.first }
            .toMutableList()

        if (anchors.isEmpty() || anchors.first().first != 0) {
            anchors.add(0, 0 to 0L)
        }
        anchors.add(n to durationMs)

        val result = LongArray(n)
        for (s in 0 until anchors.size - 1) {
            val (startIdx, startMs) = anchors[s]
            val (endIdx, endMs) = anchors[s + 1]
            if (endIdx <= startIdx) continue
            var totalWeight = 0.0
            for (i in startIdx until endIdx) totalWeight += weights[i]
            if (totalWeight <= 0.0) totalWeight = 1.0

            var acc = 0.0
            for (i in startIdx until endIdx) {
                result[i] = startMs + ((endMs - startMs) * (acc / totalWeight)).toLong()
                acc += weights[i]
            }
        }

        for (j in 1 until n) {
            if (result[j] < result[j - 1]) {
                result[j] = result[j - 1]
            }
        }
        return result.toList()
    }

    fun findSentenceIndexAt(timingsMs: List<Long>, positionMs: Long): Int {
        if (timingsMs.isEmpty()) return -1
        val target = positionMs + 20L
        var lo = 0
        var hi = timingsMs.lastIndex
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (timingsMs[mid] <= target) {
                lo = mid
            } else {
                hi = mid - 1
            }
        }
        return lo
    }

    fun cleanTappedWord(rawToken: String): String {
        return rawToken
            .replace(Regex("""^[^A-Za-z']+|[^A-Za-z']+$"""), "")
            .trim('\'')
    }
}
