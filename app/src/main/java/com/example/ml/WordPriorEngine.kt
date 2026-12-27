package com.example.ml

import com.example.data.TrainingStage

object WordPriorEngine {
    // Stage 1 (a-e) specialized vocabulary for immediate word suggestions
    private val stage1Words = listOf(
        "ace", "add", "bad", "bead", "bed", "bee", "cab", "cafe",
        "dad", "dead", "deaf", "decade", "ebbed", "edge", "faced", "fade", "feed", "babe", "ceded",
    )

    // Stage 2 (a-j) + common Hinglish/English writing words
    private val generalWords = listOf(
        "acha", "age", "bag", "big", "bike", "book", "bye", "cage", "call", "code",
        "data", "day", "dear", "desk", "done", "each", "earn", "easy", "face", "fact",
        "fast", "file", "fine", "free", "game", "good", "haan", "hai", "head", "hello",
        "help", "here", "hi", "home", "idea", "india", "item", "jade", "java", "job",
        "kya", "life", "like", "likho", "line", "list", "live", "log", "love", "made",
        "main", "make", "mera", "mic", "mode", "more", "naam", "name", "near", "need",
        "new", "next", "nice", "note", "notes", "ok", "open", "page", "pair", "paper",
        "pen", "phone", "play", "read", "real", "save", "scan", "see", "send", "set",
        "show", "sign", "still", "stop", "sync", "table", "tap", "team", "test", "text",
        "time", "today", "train", "try", "type", "view", "word", "work", "write", "yes",
    )

    fun suggest(
        currentText: String,
        stage: TrainingStage,
        maxSuggestions: Int = 5,
    ): List<String> {
        val currentToken = currentText.substringAfterLast(' ').lowercase().trim()
        val pool = when (stage) {
            TrainingStage.STAGE_1 -> stage1Words
            TrainingStage.STAGE_2 -> (stage1Words + generalWords).distinct()
            TrainingStage.STAGE_3 -> (stage1Words + generalWords).distinct()
        }
        if (currentToken.isEmpty()) {
            return pool.take(maxSuggestions)
        }
        val exactPrefixes = pool.filter { it.startsWith(currentToken) && it != currentToken }
        if (exactPrefixes.size >= maxSuggestions) return exactPrefixes.take(maxSuggestions)

        val remaining = pool
            .filter { it != currentToken && it !in exactPrefixes }
            .sortedBy { levenshtein(currentToken, it.take(currentToken.length.coerceAtLeast(1))) }
        return (exactPrefixes + remaining).take(maxSuggestions)
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }
}
