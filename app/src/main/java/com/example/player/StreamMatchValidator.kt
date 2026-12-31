package com.example.player

import kotlin.math.abs

/**
 * Shared metadata normalization and strict matching rules used by both JioSaavn Native validation
 * and on-device NewPipeExtractor search scoring so international/English tracks never resolve
 * to unrelated covers, karaoke tracks, or mismatched songs.
 */
object StreamMatchValidator {

    private val parentheticalRegex = Regex("\\(.*?\\)|\\[.*?\\]")
    private val pipeBulletSuffixRegex = Regex("""\s*[|•]\s*.*$""")
    private val titleNoiseTagRegex = Regex(
        """(?i)\b(?:official\s+music\s+video|official\s+video|official\s+audio|lyrical\s+video|lyric\s+video|official\s+lyrics?|full\s+video\s+song|full\s+audio\s+song|full\s+song|video\s+song|audio\s+song|music\s+video|lyrics?|4k|hd|hq)\b"""
    )
    private val fromMovieTagRegex = Regex("""(?i)\(\s*from\s+[^)]*\)|\[\s*from\s+[^\]]*]""")
    private val nonAlphaNumRegex = Regex("[^a-z0-9\\s]")
    private val whitespaceRegex = Regex("\\s+")
    private val artistSplitRegex = Regex("(?i)\\s*(?:,|&|/|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bwith\\b|\\band\\b|\\bx\\b)\\s*")
    private val youTubeVideoIdRegex = Regex("""^[A-Za-z0-9_-]{11}$""")

    /** Generic music labels / YouTube channels that should never block artist validation or break LRCLib lookups. */
    private val genericLabelMarkers = listOf(
        "indie music label",
        "t series",
        "tseries",
        "sony music",
        "zee music",
        "saregama",
        "yrf",
        "yash raj",
        "aditya music",
        "lahari music",
        "vevo",
        "tips official",
        "tips music",
        "dharma productions",
        "eros now",
        "speed records",
        "times music",
        "junglee music",
        "shemaroo",
        "think music",
        "sun music",
        "anand audio",
        "dmx",
        "youtube"
    )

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

    /**
     * Produces a human-readable cleaned title suitable for API search queries (preserves casing):
     * removes everything after `|` / `•`, `(From "...")`, `[Lyrics]`, `(Official Video)`, and trailing noise tags.
     */
    fun stripTitleNoise(raw: String): String {
        val beforePipe = raw.replace(pipeBulletSuffixRegex, " ")
        val withoutTags = beforePipe
            .replace(fromMovieTagRegex, " ")
            .replace(parentheticalRegex, " ")
            .replace(titleNoiseTagRegex, " ")
        return withoutTags
            .replace(Regex("""\s*[-–—:]\s*$"""), " ")
            .replace(whitespaceRegex, " ")
            .trim(' ', '-', '–', '—', ':', ',', '|', '•')
    }

    /**
     * Attempts to extract the singer/artist from a YouTube-style pipe-delimited title such as
     * `"Jeeja Official Video | Darshan Raval | Chandni B. | Lijo"` -> `"Darshan Raval"`.
     */
    fun extractArtistFromTitle(rawTitle: String): String {
        val segments = rawTitle.split(Regex("""\s*[|•]\s*"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (segments.size < 2) return ""
        return segments.drop(1)
            .map { seg ->
                seg.replace(parentheticalRegex, " ")
                    .replace(titleNoiseTagRegex, " ")
                    .replace(whitespaceRegex, " ")
                    .trim(' ', '-', '–', '—', ':', ',', '.')
            }
            .firstOrNull { candidate ->
                val norm = normalize(candidate)
                norm.length >= 2 &&
                    !isGenericLabelOrChannel(candidate) &&
                    !isPlaceholderArtist(candidate) &&
                    !norm.startsWith("ft ") &&
                    !norm.startsWith("feat ") &&
                    !norm.contains("new song") &&
                    !norm.contains("latest song") &&
                    !norm.contains("out now")
            }
            .orEmpty()
    }

    fun isYouTubeVideoId(id: String): Boolean {
        val trimmed = id.trim()
        val lower = trimmed.lowercase()
        if (lower.startsWith("saavn_") ||
            lower.startsWith("local_") ||
            lower.startsWith("yt_") ||
            lower.startsWith("jio_") ||
            lower.startsWith("track_")
        ) {
            return false
        }
        return youTubeVideoIdRegex.matches(trimmed)
    }

    fun isGenericLabelOrChannel(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return false
        if (trimmed.endsWith("- Topic", ignoreCase = true)) return true
        val norm = normalize(trimmed)
        if (norm.isBlank()) return false
        if (norm.endsWith(" topic") ||
            norm.endsWith(" vevo") ||
            (norm.length > 4 && norm.endsWith("vevo")) ||
            norm == "topic" ||
            norm == "vevo"
        ) {
            return true
        }
        return genericLabelMarkers.any { marker ->
            norm == marker || containsWholePhrase(norm, marker)
        }
    }

    fun normalizeWithoutParens(raw: String): String =
        stripTitleNoise(raw)
            .lowercase()
            .replace(nonAlphaNumRegex, " ")
            .replace(whitespaceRegex, " ")
            .trim()

    fun extractPrimaryArtist(artistField: String): String {
        val cleaned = artistField.trim()
        if (cleaned.isBlank() || isPlaceholderArtist(cleaned) || isGenericLabelOrChannel(cleaned)) return ""
        return cleaned.split(artistSplitRegex)
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() && !isPlaceholderArtist(it) && !isGenericLabelOrChannel(it) }
            .orEmpty()
    }

    fun extractArtistParts(artistField: String): List<String> =
        artistField.split(artistSplitRegex)
            .map { normalize(it) }
            .filter { it.length >= 2 && !isPlaceholderArtist(it) && !isGenericLabelOrChannel(it) }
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
     * [candidateArtist]. Generic labels/channels (`Indie Music Label`, `T-Series`, `- Topic`, etc.)
     * are treated as non-blocking. Returns true when either side has no meaningful artist metadata.
     */
    fun artistMatches(requestedArtist: String, candidateArtist: String): Boolean {
        if (isGenericLabelOrChannel(requestedArtist) || isGenericLabelOrChannel(candidateArtist)) {
            return true
        }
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
