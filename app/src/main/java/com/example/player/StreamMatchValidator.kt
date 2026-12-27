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
        "remix",
        "mashup"
    )

    /** Unwanted terms penalized (-100 pts / rejected) during YouTube search scoring. */
    val youtubeRejectedTerms = listOf(
        "cover",
        "karaoke",
        "live",
        "reaction",
        "shorts",
        "1 hour",
        "slowed",
        "sped up",
        "remix",
        "ringtone",
        "8d"
    )

    private val stopWords = setOf("the", "a", "an", "and", "of", "in", "on", "to", "for", "with")

    const val MAX_DURATION_DIFF_MS = 8_000L
    const val MAX_DURATION_DIFF_SEC = 8L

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
     * Checks that at least one meaningful token from [requestedArtist]'s primary artist matches
     * [candidateArtist]. Rejects immediately if they do not match.
     * Returns true only when either side has no meaningful artist metadata.
     */
    fun artistMatches(requestedArtist: String, candidateArtist: String): Boolean {
        val reqPrimary = normalize(extractPrimaryArtist(requestedArtist))
        val candNorm = normalize(candidateArtist)
        if (reqPrimary.isBlank() || candNorm.isBlank() || isPlaceholderArtist(candidateArtist)) {
            return true
        }
        if (candNorm == reqPrimary || candNorm.contains(reqPrimary) || reqPrimary.contains(candNorm)) {
            return true
        }
        val primaryTokens = reqPrimary.split(' ')
            .filter { it.length >= 2 && it !in stopWords }
        if (primaryTokens.isEmpty()) return candNorm.contains(reqPrimary)
        return primaryTokens.any { token -> containsWholePhrase(candNorm, token) }
    }

    /**
     * Checks that [candidateTitle] matches or closely contains [requestedTitle] after stripping
     * parenthetical tags (e.g. `(feat. ...)`, `(Official Audio)`) and punctuation.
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
     * instrumental/remix/mashup unless the requested title itself contains that term.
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
     * Verifies duration difference is within ±8 seconds when both durations are known (> 0).
     */
    fun isDurationWithinTolerance(requestedDurationMs: Long, candidateDurationMs: Long): Boolean {
        val reqSec = requestedDurationMs / 1000L
        val candSec = candidateDurationMs / 1000L
        if (reqSec <= 0L || candSec <= 0L) return true
        return abs(reqSec - candSec) <= MAX_DURATION_DIFF_SEC
    }

    /**
     * Strict 4-check validator applied before accepting ANY `NATIVE_SAAVN` stream:
     * 1. Core title match
     * 2. Primary artist token match
     * 3. Junk/cover/remix/mashup filter
     * 4. Duration tolerance (±8 seconds)
     *
     * Returns `null` when valid, or a descriptive rejection reason string when invalid.
     */
    fun isValidTrackMatch(
        requestedTitle: String,
        requestedArtist: String,
        requestedDurationMs: Long,
        candidateTitle: String?,
        candidateArtist: String?,
        candidateDurationMs: Long?
    ): String? {
        if (!candidateTitle.isNullOrBlank()) {
            if (!titleMatches(requestedTitle, candidateTitle)) {
                return "title mismatch (req='$requestedTitle', got='$candidateTitle')"
            }
            if (!hasCleanTitle(requestedTitle, candidateTitle)) {
                return "junk/cover title (req='$requestedTitle', got='$candidateTitle')"
            }
        }
        if (!candidateArtist.isNullOrBlank() && !isPlaceholderArtist(candidateArtist)) {
            if (!artistMatches(requestedArtist, candidateArtist)) {
                return "artist mismatch (req='$requestedArtist', got='$candidateArtist')"
            }
        }
        if (candidateDurationMs != null && candidateDurationMs > 0L && requestedDurationMs > 0L) {
            val reqSec = requestedDurationMs / 1000L
            val candSec = candidateDurationMs / 1000L
            if (abs(reqSec - candSec) > MAX_DURATION_DIFF_SEC) {
                return "duration mismatch (req=${reqSec}s, got=${candSec}s, maxDiff=${MAX_DURATION_DIFF_SEC}s)"
            }
        }
        return null
    }

    /** Convenience alias for callers validating JioSaavn native candidates. */
    fun validateNativeSaavnMatch(
        requestedTitle: String,
        requestedArtist: String,
        requestedDurationMs: Long,
        matchedTitle: String?,
        matchedArtist: String?,
        matchedDurationMs: Long?
    ): String? = isValidTrackMatch(
        requestedTitle = requestedTitle,
        requestedArtist = requestedArtist,
        requestedDurationMs = requestedDurationMs,
        candidateTitle = matchedTitle,
        candidateArtist = matchedArtist,
        candidateDurationMs = matchedDurationMs
    )
}
