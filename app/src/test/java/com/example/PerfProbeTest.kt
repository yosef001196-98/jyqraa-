package com.example

import com.example.domain.SentenceParser
import java.io.File
import org.junit.Test

/**
 * Times the work the reader does when it opens a chapter, on a text the size of a real one.
 * The numbers land in app/build/perf.txt so a change can be compared against the last run.
 */
class PerfProbeTest {

    private fun longText(chars: Int): String {
        val sentence = "It was not that he felt any emotion akin to love for Irene Adler, " +
            "and all emotions were abhorrent to his cold, precise but admirably balanced mind. "
        val paragraph = sentence.repeat(4) + "\n\n"
        val sb = StringBuilder(chars + 200)
        while (sb.length < chars) sb.append(paragraph)
        return sb.toString()
    }

    private fun timeMs(times: Int, block: () -> Unit): Pair<Double, Double> {
        // warm up
        repeat(2) { block() }
        val runs = (1..times).map {
            val t0 = System.nanoTime()
            block()
            (System.nanoTime() - t0) / 1_000_000.0
        }
        return runs.min() to runs.average()
    }

    @Test
    fun measureChapterOpen() {
        val out = StringBuilder()
        listOf(20_000, 120_000, 400_000).forEach { size ->
            val text = longText(size)
            var count = 0
            val (minSplit, avgSplit) = timeMs(5) {
                count = SentenceParser.splitSentences(text, lineMode = false).size
            }
            val sentences = SentenceParser.splitSentences(text, lineMode = false)
            val timings = SentenceParser.computeSentenceTimingsMs(sentences, 720_000L, emptyMap())
            val (minTimings, avgTimings) = timeMs(5) {
                SentenceParser.computeSentenceTimingsMs(sentences, 720_000L, emptyMap())
            }
            val line = "chars=${text.length} sentences=$count timings=${timings.size} " +
                "split_min=%.1fms split_avg=%.1fms timings_min=%.1fms timings_avg=%.1fms".format(
                    minSplit, avgSplit, minTimings, avgTimings,
                )
            println("PERF $line")
            out.appendLine(line)
        }
        File(System.getProperty("user.dir"), "build/perf.txt").apply { parentFile?.mkdirs() }.writeText(out.toString())
    }
}
