package com.example.player

import kotlin.math.abs

/**
 * Shared metadata normalization and strict matching rules used by both JioSaavn Native validation
 * and on-device NewPipeExtractor search scoring so international/English tracks never resolve
 * to unrelated covers, karaoke tracks, or mismatched songs.
 */
object StreamMatchValidator {

    private val parentheticalRegex = Regex("\\(.*?\\)|\\[.*?\\]")
    private val nonAlphaNumRegex = Regex("[^a-z0-9\\s]")
    private val whitespaceRegex = Regex("\\s+")
    private val artistSplitRegex = Regex("(?i)\\s*(?:,|&|/|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bwith\\b|\\band\\b|\\bx\\b)\\s*")

    /** Disqualifying terms rejected unless the requested title explicitly asks for them. */
    val saavnRejectedTerms = listOf(
        "cover",
        "karaoke",
        "tribute",
        "lofi",
        "lo fi",
        "slowed",
        "reverb",
        "8d",
        "ringtone",
        "instrumental",
        "remix"
    )

    /** Unwanted terms heavily penalized/skipped during YouTube search scoring. */
    val youtubePenalizedTerms = listOf(
        "cover",
        "karaoke",
        "live",
        "shorts",
        "reaction",
        "1 hour",
        "slowed",
        "sped up",
        "remix",
        "ringtone"
    )

    /** Hard-skipped YouTube terms (only skipped when not present in the requested title). */
    val youtubeHardSkipTerms = listOf(
        "karaoke",
        "reaction",
        "1 hour",
        "shorts",
        "ringtone"
    )

    const val MAX_DURATION_DIFF_MS = 10_000L
    const val MAX_DURATION_DIFF_SEC = 10L

    fun normalize(raw: String): String =
        raw.lowercase()
            .replace(nonAlphaNumRegex, " ")
            .replace(whitespaceRegex, " ")
            .trim()

    fun normalizeWithoutParens(raw: String): String =
        raw.lowercase()
            .replace(parentheticalRegex, " ")
            .replace(nonAlphaNumRegex, " ")
            .replace(whitespaceRegex, " ")
            .trim()

    fun extractPrimaryArtist(artistField: String): String {
        val cleaned = artistField.trim()
        if (cleaned.isBlank() || isPlaceholderArtist(cleaned)) return ""
        return cleaned.split(artistSplitRegex)
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() && !isPlaceholderArtist(it) }
            .orEmpty()
    }

    fun extractArtistParts(artistField: String): List<String> =
        artistField.split(artistSplitRegex)
            .map { normalize(it) }
            .filter { it.length >= 2 && !isPlaceholderArtist(it) }
            .distinct()

    fun isPlaceholderArtist(name: String): Boolean {
        val norm = normalize(name)
        return norm.isBlank() ||
            norm == "unknown artist" ||
            norm == "unknown" ||
            norm == "various artists" ||
            norm == "artist"
    }

    fun containsWholePhrase(normalizedHaystack: String, phrase: String): Boolean {
        if (normalizedHaystack.isBlank() || phrase.isBlank()) return false
        val paddedHaystack = " $normalizedHaystack "
        val paddedPhrase = " ${normalize(phrase)} "
        return paddedHaystack.contains(paddedPhrase)
    }

    /**
     * Checks that at least one primary artist from [requestedArtist] matches [candidateArtist].
     * Returns true if either side has no meaningful artist metadata (so callers don't reject
     * tracks missing artist tags).
     */
    fun artistMatches(requestedArtist: String, candidateArtist: String): Boolean {
        val reqParts = extractArtistParts(requestedArtist)
        val candParts = extractArtistParts(candidateArtist)
        if (reqParts.isEmpty() || candParts.isEmpty()) return true

        val candFull = normalize(candidateArtist)
        val reqFull = normalize(requestedArtist)
        return reqParts.any { req ->
            candParts.any { cand -> cand == req || cand.contains(req) || req.contains(cand) } ||
                candFull.contains(req) ||
                reqFull.contains(candParts.first())
        }
    }

    /**
     * Checks that [candidateTitle] substantially matches [requestedTitle] after stripping
     * parenthetical tags and punctuation.
     */
    fun titleMatches(requestedTitle: String, candidateTitle: String): Boolean {
        val reqCore = normalizeWithoutParens(requestedTitle)
        val candCore = normalizeWithoutParens(candidateTitle)
        if (reqCore.isBlank() || candCore.isBlank()) return false
        if (reqCore == candCore || candCore.contains(reqCore) || reqCore.contains(candCore)) {
            return true
        }
        val reqTokens = reqCore.split(' ').filter { it.length >= 2 }.toSet()
        val candTokens = candCore.split(' ').filter { it.length >= 2 }.toSet()
        if (reqTokens.isEmpty() || candTokens.isEmpty()) return false
        val overlap = reqTokens.intersect(candTokens).size
        return overlap.toFloat() / reqTokens.size.toFloat() >= 0.75f
    }

    /**
     * Rejects a candidate title containing cover/karaoke/tribute/lofi/slowed/reverb/8d/ringtone/
     * instrumental/remix unless the requested title itself contains that term.
     */
    fun hasCleanTitle(requestedTitle: String, candidateTitle: String): Boolean {
        val reqNorm = normalize(requestedTitle)
        val candNorm = normalize(candidateTitle)
        if (candNorm.isBlank()) return false
        return saavnRejectedTerms.none { term ->
            containsWholePhrase(candNorm, term) && !containsWholePhrase(reqNorm, term)
        }
    }

    /**
     * Verifies duration difference is within ±10 seconds when both durations are known (> 0).
     */
    fun isDurationWithinTolerance(requestedDurationMs: Long, candidateDurationMs: Long): Boolean {
        if (requestedDurationMs <= 0L || candidateDurationMs <= 0L) return true
        return abs(requestedDurationMs - candidateDurationMs) <= MAX_DURATION_DIFF_MS
    }

    /**
     * Validates a candidate `NATIVE_SAAVN` match against the requested track metadata.
     * Returns null when valid, or a short rejection reason string when invalid.
     */
    fun validateNativeSaavnMatch(
        requestedTitle: String,
        requestedArtist: String,
        requestedDurationMs: Long,
        matchedTitle: String?,
        matchedArtist: String?,
        matchedDurationMs: Long?
    ): String? {
        if (!matchedArtist.isNullOrBlank() && !isPlaceholderArtist(matchedArtist)) {
            if (!artistMatches(requestedArtist, matchedArtist)) {
                return "artist mismatch (req='$requestedArtist', got='$matchedArtist')"
            }
        }
        if (!matchedTitle.isNullOrBlank()) {
            if (!hasCleanTitle(requestedTitle, matchedTitle)) {
                return "unclean title (req='$requestedTitle', got='$matchedTitle')"
            }
        }
        if (matchedDurationMs != null && matchedDurationMs > 0L) {
            if (!isDurationWithinTolerance(requestedDurationMs, matchedDurationMs)) {
                return "duration mismatch (req=${requestedDurationMs / 1000}s, got=${matchedDurationMs / 1000}s)"
            }
        }
        return null
    }
}
