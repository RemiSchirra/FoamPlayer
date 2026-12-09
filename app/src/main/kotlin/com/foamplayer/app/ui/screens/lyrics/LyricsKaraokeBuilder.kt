package com.foamplayer.app.ui.screens.lyrics

import com.foamplayer.app.lyrics.LyricsEntry
import com.foamplayer.app.lyrics.LyricsUtils.isTtml
import com.foamplayer.app.lyrics.LyricsUtils.providedTranslationTextForEntry
import com.foamplayer.app.lyrics.WordTimestamp
import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure builders that turn the app's parsed [LyricsEntry] rows into the synced/karaoke models the
 * accompanist view renders.
 *
 * Free of Compose and of any playback state, so the timing and wrapping rules are unit-testable
 * (see `LyricsKaraokeBuilderTest`).
 */

internal fun buildSyncedLyrics(
    entries: List<LyricsEntry>,
    romanizationMap: Map<Int, List<String?>>,
): SyncedLyrics {
    if (entries.isEmpty()) return SyncedLyrics(emptyList())
    val lines = mutableListOf<ISyncedLine>()

    entries.forEachIndexed { index, entry ->
        if (entry.time < 0L) return@forEachIndexed
        if (entry.isInstrumental) return@forEachIndexed
        if (entry.text.isBlank() && entry.words.isNullOrEmpty()) return@forEachIndexed

        if (entry.words != null) {
            val translation = providedTranslationTextForEntry(entry)
            val mainWords = entry.words.filter { !it.isBackground }
            val bgWords = entry.words.filter { it.isBackground }
            val alignment = entry.agent.toKaraokeAlignment()

            val wordsForMain = mainWords.ifEmpty { entry.words }
            val wordPhonetics = romanizationMap[index] ?: emptyList()
            val mainSyllables = wordsForMain.toKaraokeSyllables(wordPhonetics)

            val lineStart = mainSyllables.first().start
            val lineEnd = mainSyllables.last().end
            if (lineEnd <= lineStart) return@forEachIndexed

            val accompanimentLines =
                if (mainWords.isNotEmpty() && bgWords.isNotEmpty()) {
                    val bgSyllables = bgWords.toKaraokeSyllables(emptyList())
                    val bgStart = bgSyllables.first().start
                    val bgEnd = bgSyllables.last().end
                    if (bgEnd > bgStart) {
                        listOf(
                            KaraokeLine.AccompanimentKaraokeLine(
                                syllables = bgSyllables,
                                translation = null,
                                alignment = alignment,
                                start = bgStart,
                                end = bgEnd,
                                phonetic = null,
                            ),
                        )
                    } else {
                        null
                    }
                } else {
                    null
                }

            lines.add(
                KaraokeLine.MainKaraokeLine(
                    syllables = mainSyllables,
                    translation = translation,
                    alignment = alignment,
                    start = lineStart,
                    end = lineEnd,
                    phonetic = null,
                    accompanimentLines = accompanimentLines,
                ),
            )
        } else {
            val nextEntry = entries.getOrNull(index + 1)
            val lineEnd =
                if (nextEntry != null && nextEntry.time > entry.time) {
                    val gap = nextEntry.time - entry.time
                    if (gap > 3000L) {
                        minOf((nextEntry.time - 1L).toInt(), (entry.time + 4000L).toInt())
                            .coerceAtLeast(entry.time.toInt() + 1)
                    } else {
                        (nextEntry.time - 1L).coerceAtLeast(entry.time + 1L).toInt()
                    }
                } else {
                    (entry.time + 4000L).toInt()
                }
            lines.add(
                buildLineSyncedLrcLine(
                    entry = entry,
                    romanizedText = romanizationMap[index]?.firstOrNull(),
                    start = entry.time.toInt(),
                    end = lineEnd,
                ),
            )
        }
    }

    return SyncedLyrics(lines = lines)
}

private fun buildLineSyncedLrcLine(
    entry: LyricsEntry,
    romanizedText: String?,
    start: Int,
    end: Int,
): ISyncedLine {
    val translation = providedTranslationTextForEntry(entry)
    val normalizedRomanizedText = romanizedText?.trim()?.takeIf { it.isNotEmpty() }
    val alignment = entry.agent.toKaraokeAlignment()

    if (normalizedRomanizedText == null) {
        // Second-singer lines stay line-synced like the rest of the file — no karaoke
        // sweep. Note: SyncedLine carries no alignment in the current lyrics-core
        // version, so plain lines cannot be right-aligned without karaoke rendering.
        return SyncedLine(
            content = entry.text,
            translation = translation,
            start = start,
            end = end,
        )
    }

    val syllables =
        buildWrappingKaraokeSyllables(
            content = entry.text,
            romanizedText = normalizedRomanizedText,
            start = start,
            end = end,
        )

    return KaraokeLine.MainKaraokeLine(
        syllables = syllables,
        translation = translation,
        alignment = alignment,
        start = start,
        end = end,
    )
}

/** `v2` marks the second singer — mirror the TTML handling and align it to the trailing edge. */
private fun String?.toKaraokeAlignment(): KaraokeAlignment =
    when (this?.lowercase()) {
        "v2" -> KaraokeAlignment.End
        else -> KaraokeAlignment.Start
    }

/**
 * LRC files often tag each singer with an inline `v1:` / `v2:` prefix in the line text
 * instead of carrying real singer metadata. Strip the prefix from the display text (and
 * from the first word-timing or provider translation when the parser left it there) and
 * record the singer on the entry's [LyricsEntry.agent], so the second singer's lines
 * right-align exactly like TTML lyrics already do. `v1` is the default (left-aligned)
 * singer, so only `v2` is recorded.
 */
internal fun normalizeLrcSingerPrefixes(entries: List<LyricsEntry>): List<LyricsEntry> {
    if (entries.none { LRC_SINGER_PREFIX_REGEX.containsMatchIn(it.text) }) return entries
    return entries.map(::normalizeLrcSingerPrefix)
}

private fun normalizeLrcSingerPrefix(entry: LyricsEntry): LyricsEntry {
    val match = LRC_SINGER_PREFIX_REGEX.find(entry.text) ?: return entry
    val isSecondSinger = match.groupValues[1].equals("2", ignoreCase = true)

    return entry.copy(
        text = LRC_SINGER_PREFIX_REGEX.replaceFirst(entry.text, "").trim(),
        agent = if (isSecondSinger) "v2" else entry.agent,
        words = stripSingerPrefixFromFirstWord(entry.words),
        providerTranslationText = stripSingerPrefix(entry.providerTranslationText),
    )
}

private fun stripSingerPrefixFromFirstWord(words: List<WordTimestamp>?): List<WordTimestamp>? {
    if (words.isNullOrEmpty()) return words
    if (!LRC_SINGER_PREFIX_REGEX.containsMatchIn(words.first().text)) return words

    val stripped =
        words.mapIndexed { index, word ->
            if (index == 0) word.copy(text = LRC_SINGER_PREFIX_REGEX.replaceFirst(word.text, "")) else word
        }.filter { it.text.isNotBlank() }

    return stripped.ifEmpty { null }
}

private fun stripSingerPrefix(text: String?): String? {
    if (text == null || !LRC_SINGER_PREFIX_REGEX.containsMatchIn(text)) return text
    return LRC_SINGER_PREFIX_REGEX.replaceFirst(text, "").trim().takeIf { it.isNotEmpty() }
}

private fun List<WordTimestamp>.toKaraokeSyllables(phonetics: List<String?>): List<KaraokeSyllable> =
    mapIndexed { index, word ->
        val start = word.startTime.toMilliseconds()
        val nextStart = getOrNull(index + 1)?.startTime?.toMilliseconds()
        val rawEnd = word.endTime.toMilliseconds()
        val end =
            nextStart
                ?.let { minOf(rawEnd, it) }
                ?: rawEnd

        KaraokeSyllable(
            content = word.text,
            start = start,
            end = end.coerceAtLeast(start + MIN_KARAOKE_SYLLABLE_DURATION_MS),
            phonetic = phonetics.getOrNull(index),
        )
    }

private fun Double.toMilliseconds(): Int = (this * 1000.0).roundToInt().coerceAtLeast(0)

/**
 * Splits [this] into wrapping units: one unit per CJK grapheme, one per run of other characters up
 * to (and including) whitespace. Used to spread romanization phonetics across a line.
 */
internal fun String.toLyricsWrappingUnits(): List<String> {
    if (isEmpty()) return emptyList()

    val units = mutableListOf<String>()
    val currentWord = StringBuilder()
    val characterIterator = BreakIterator.getCharacterInstance(Locale.ROOT)
    characterIterator.setText(this)

    fun flushCurrentWord() {
        if (currentWord.isNotEmpty()) {
            units += currentWord.toString()
            currentWord.clear()
        }
    }

    var start = characterIterator.first()
    var end = characterIterator.next()
    while (end != BreakIterator.DONE) {
        val grapheme = substring(start, end)
        val codePoint = grapheme.codePointAt(0)
        when {
            grapheme.all(Char::isWhitespace) -> {
                currentWord.append(grapheme)
                flushCurrentWord()
            }

            codePoint.isCjkCodePoint() -> {
                flushCurrentWord()
                units += grapheme
            }

            else -> {
                currentWord.append(grapheme)
            }
        }
        start = end
        end = characterIterator.next()
    }
    flushCurrentWord()

    return units
}

private fun Int.isCjkCodePoint(): Boolean =
    when (Character.UnicodeScript.of(this)) {
        Character.UnicodeScript.HAN,
        Character.UnicodeScript.HANGUL,
        Character.UnicodeScript.HIRAGANA,
        Character.UnicodeScript.KATAKANA,
            -> true

        else -> false
    }

private fun buildWrappingKaraokeSyllables(
    content: String,
    romanizedText: String,
    start: Int,
    end: Int,
): List<KaraokeSyllable> {
    val contentUnits = content.toLyricsWrappingUnits().ifEmpty { listOf(content) }
    val phoneticWords = romanizedText.split(Regex("\\s+")).filter(String::isNotEmpty)
    val phoneticAnchorIndices =
        contentUnits.indices.filter { index ->
            contentUnits[index].any(Char::isLetterOrDigit)
        }
    val phoneticsByUnit = MutableList<String?>(contentUnits.size) { null }

    if (phoneticAnchorIndices.isNotEmpty()) {
        phoneticWords.forEachIndexed { wordIndex, word ->
            val anchorIndex = wordIndex * phoneticAnchorIndices.size / phoneticWords.size
            val unitIndex = phoneticAnchorIndices[anchorIndex]
            phoneticsByUnit[unitIndex] = listOfNotNull(phoneticsByUnit[unitIndex], word).joinToString(" ")
        }
    }

    val duration = (end - start).coerceAtLeast(contentUnits.size)
    return contentUnits.mapIndexed { index, unit ->
        val unitStart = start + (duration.toLong() * index / contentUnits.size).toInt()
        val unitEnd = start + (duration.toLong() * (index + 1) / contentUnits.size).toInt()
        KaraokeSyllable(
            content = unit,
            start = unitStart,
            end = unitEnd.coerceAtLeast(unitStart + MIN_KARAOKE_SYLLABLE_DURATION_MS),
            phonetic = phoneticsByUnit[index],
        )
    }
}

/**
 * Cheap gate in front of [isTtml]: full TTML detection normalizes the whole payload
 * with regex passes before checking its markers, which is wasted work (and a
 * main-thread stall, when called during composition) for the overwhelmingly common
 * non-XML lyrics. A TTML document always carries its first '<' near the top, so
 * anything else can skip the expensive check.
 */
internal fun isPotentiallyTtml(text: String): Boolean =
    text.indexOf('<') in 0 until TTML_GATE_WINDOW && isTtml(text)

private const val TTML_GATE_WINDOW = 128
private const val MIN_KARAOKE_SYLLABLE_DURATION_MS = 1

/** Inline LRC singer tags: `v1:` / `v2:` at the start of a line's text. */
private val LRC_SINGER_PREFIX_REGEX = Regex("""^\s*v([12])\s*:\s*""", RegexOption.IGNORE_CASE)
