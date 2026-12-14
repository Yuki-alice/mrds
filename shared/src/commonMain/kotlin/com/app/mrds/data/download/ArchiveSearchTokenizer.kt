package com.app.mrds.data.download

internal object ArchiveRelativePaths {
    private val SEGMENT_REGEX = Regex("""[A-Za-z0-9._-]+""")

    fun validate(path: String): String {
        val trimmed = path.trim()
        require(trimmed.isNotEmpty()) { "Archive relative path must not be blank" }
        require(!trimmed.startsWith("/") && !trimmed.startsWith("\\")) { "Absolute archive path rejected: $path" }
        require('\\' !in trimmed && ':' !in trimmed && '?' !in trimmed && '#' !in trimmed && '\u0000' !in trimmed) {
            "Unsafe characters in archive path: $path"
        }
        require("://" !in trimmed) { "URI rejected in archive path: $path" }
        val segments = trimmed.split('/')
        require(segments.all { it.isNotEmpty() && it != "." && it != ".." && SEGMENT_REGEX.matches(it) }) {
            "Invalid archive path segment in $path"
        }
        return segments.joinToString("/")
    }

    fun validateSingleSegment(segment: String): String {
        val validated = validate(segment)
        require('/' !in validated) { "Expected single path segment, got $segment" }
        return validated
    }

    fun parentOf(relativePath: String): String {
        val validated = validate(relativePath)
        val idx = validated.lastIndexOf('/')
        return if (idx <= 0) "" else validated.substring(0, idx)
    }

    fun resolveSibling(baseRelativePath: String, fileName: String): String {
        val cleanName = validateSingleSegment(fileName)
        val parent = parentOf(baseRelativePath)
        return if (parent.isEmpty()) cleanName else validate("$parent/$cleanName")
    }
}

internal object ArchiveSearchTokenizer {
    private const val MAX_INDEX_TOKENS = 2_000

    fun buildSearchTokens(
        postId: String,
        title: String,
        tags: List<String>,
        bodyText: String,
    ): String {
        val tokens = LinkedHashSet<String>()
        fun addToken(token: String) {
            if (tokens.size < MAX_INDEX_TOKENS && token.isNotEmpty()) {
                tokens.add(token)
            }
        }
        val fields = buildList {
            add(postId)
            add(title)
            addAll(tags)
            add(bodyText)
        }
        for (text in fields) {
            extractTokensForIndex(text, ::addToken)
            if (tokens.size >= MAX_INDEX_TOKENS) break
        }
        return tokens.joinToString(" ")
    }

    fun toFtsQuery(rawQuery: String): String? {
        val terms = LinkedHashSet<String>()
        var i = 0
        val text = rawQuery.trim()
        while (i < text.length) {
            val ch = text[i]
            when {
                isAsciiWord(ch) -> {
                    val start = i
                    while (i < text.length && isAsciiWord(text[i])) i++
                    val word = text.substring(start, i).lowercase()
                    if (word.isNotEmpty()) terms.add("\"$word\"")
                }
                isCjk(ch) -> {
                    val start = i
                    while (i < text.length && isCjk(text[i])) i++
                    val run = text.substring(start, i)
                    if (run.length == 1) {
                        terms.add("\"$run\"")
                    } else {
                        for (j in 0 until run.length - 1) {
                            terms.add("\"${run.substring(j, j + 2)}\"")
                        }
                    }
                }
                else -> i++
            }
        }
        if (terms.isEmpty()) return null
        return terms.joinToString(" ")
    }

    private fun extractTokensForIndex(text: String, emit: (String) -> Unit) {
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                isAsciiWord(ch) -> {
                    val start = i
                    while (i < text.length && isAsciiWord(text[i])) i++
                    emit(text.substring(start, i).lowercase())
                }
                isCjk(ch) -> {
                    val start = i
                    while (i < text.length && isCjk(text[i])) i++
                    val run = text.substring(start, i)
                    for (j in run.indices) {
                        emit(run[j].toString())
                        if (j + 1 < run.length) {
                            emit(run.substring(j, j + 2))
                        }
                    }
                    if (run.length in 3..16) {
                        emit(run)
                    }
                }
                else -> i++
            }
        }
    }

    private fun isAsciiWord(ch: Char): Boolean =
        ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '_'

    private fun isCjk(ch: Char): Boolean =
        ch in '\u4E00'..'\u9FFF' || ch in '\u3400'..'\u4DBF' || ch in '\uF900'..'\uFAFF'
}
