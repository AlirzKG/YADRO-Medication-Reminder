package com.yadro.app.util

/**
 * Unicode bidirectional isolation helpers for mixed Persian/English
 * notification and alarm texts (fix for v1.1.0 issue #3).
 *
 * Problem: notification TextViews pick their paragraph direction from the
 * first strong character. A medication name like «ویتامین D» or «زینک پلاس»
 * mixed with ASCII digits made the whole line render LTR and visually
 * reorder the Persian words (e.g. "D — 1 — ۱۶:۰۰ ویتامین").
 *
 * Solution: wrap every dynamic segment in a FIRST-STRONG ISOLATE (FSI…PDI)
 * so each segment keeps its own direction — Persian stays RTL, English stays
 * LTR — and wrap the whole line in a RIGHT-TO-LEFT ISOLATE (RLI…PDI) so the
 * app's Persian reading order is preserved and separators never jump.
 * The whole notification is never forced to LTR.
 */
object BidiText {

    /** U+2068 FIRST STRONG ISOLATE */
    const val FSI = '\u2068'

    /** U+2069 POP DIRECTIONAL ISOLATE */
    const val PDI = '\u2069'

    /** U+2066 LEFT-TO-RIGHT ISOLATE (also usable to force an RTL base: U+2067) */
    const val RLI = '\u2067'

    /**
     * One isolated segment: the segment's own direction is decided by its
     * first strong character, independent of the surrounding text.
     */
    fun isolate(text: String): String =
        if (text.isBlank()) text else "$FSI$text$PDI"

    /**
     * A complete reminder line with RTL base direction, e.g.
     * rtlLine("ویتامین D", "1", "۱۶:۰۰") renders as:
     *   ویتامین D — 1 — ۱۶:۰۰   (Persian base, English segment intact)
     */
    fun rtlLine(vararg segments: String): String {
        val parts = segments.filter { it.isNotBlank() }.map { isolate(it) }
        if (parts.isEmpty()) return ""
        return "$RLI${parts.joinToString(" — ")}$PDI"
    }

    /** For plain Persian/short notes that only need first-strong isolation. */
    fun note(text: String): String = isolate(text)
}
