package com.example.domain

/**
 * Splits a line of prose into pieces the translation service will accept.
 *
 * MyMemory answers a query longer than 500 characters with an error instead of a translation, so a
 * long line has to go up in pieces. Pieces are cut on a space so a word is never translated in two
 * halves, and nothing is dropped: joining the pieces back gives the original words in order.
 */
object LineChunker {

    const val DEFAULT_LIMIT = 450

    fun split(text: String, limit: Int = DEFAULT_LIMIT): List<String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (limit <= 0 || trimmed.length <= limit) return listOf(trimmed)

        val pieces = mutableListOf<String>()
        var rest = trimmed
        while (rest.length > limit) {
            val space = rest.lastIndexOf(' ', limit)
            // A single word longer than the limit: cut it rather than loop forever.
            val cut = if (space <= 0) limit else space
            pieces += rest.substring(0, cut).trim()
            rest = rest.substring(cut).trim()
        }
        if (rest.isNotEmpty()) pieces += rest
        return pieces
    }
}
