package com.example.domain

/**
 * Which sentences to ask for next while he reads. Plain Kotlin so the rule is readable and
 * testable: the sentence he is on, plus a couple ahead so the Arabic is there before he gets
 * there, and never the chapter in one go.
 */
object SentenceTranslationPlan {

    /** Two sentences of head start is about a minute of reading. */
    const val LOOK_AHEAD = 2

    /**
     * The sentence texts worth asking for now, in reading order.
     *
     * [known] holds texts already translated (memory or cache) and [givenUp] the ones that failed
     * often enough to leave alone, so neither is ever requested twice.
     */
    fun pending(
        currentIndex: Int,
        sentences: List<String>,
        known: Set<String>,
        givenUp: Set<String> = emptySet(),
        lookAhead: Int = LOOK_AHEAD,
    ): List<String> {
        if (currentIndex !in sentences.indices) return emptyList()
        val from = currentIndex.coerceAtLeast(0)
        val until = (from + lookAhead).coerceAtMost(sentences.lastIndex)

        val out = LinkedHashSet<String>()
        for (i in from..until) {
            val text = sentences[i].trim()
            if (text.isEmpty()) continue
            if (text in known || text in givenUp) continue
            out += text
        }
        return out.toList()
    }
}
