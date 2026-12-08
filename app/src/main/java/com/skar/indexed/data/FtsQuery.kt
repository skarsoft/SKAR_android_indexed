package com.skar.indexed.data

/** Turns free text typed by the user into a safe FTS4 MATCH expression. */
object FtsQuery {
    private val separators = Regex("[^\\p{L}\\p{N}]+")

    /** Words of [raw] as the filter sees them: lower-cased letters/digits only. */
    fun tokens(raw: String): List<String> =
        raw.lowercase().split(separators).filter { it.isNotEmpty() }

    /**
     * Every word must match the start of some word in the note ("meet" finds "meeting").
     * Operators and quotes are stripped, so any input is safe. Returns null for no words.
     */
    fun build(raw: String): String? =
        tokens(raw).takeIf { it.isNotEmpty() }?.joinToString(" ") { "$it*" }
}
