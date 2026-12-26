package com.mangustpro.subcraft.stt

import com.mangustpro.subcraft.model.SubtitleCue
import com.mangustpro.subcraft.model.TimedWord
import java.util.Locale
import kotlin.math.max

data class StyledWordToken(
    val text: String,
    val isKeyword: Boolean
)

object TextUtils {

    private val TRAILING_PUNCT_REGEX = Regex("^[,.;:!?%\\)\\]»\"'…]+$")
    private val NUMBER_OR_MONEY_REGEX = Regex(".*\\d.*")

    // High-impact Ukrainian & Shorts domain keywords
    private val HIGH_PRIORITY_KEYWORDS = setOf(
        // Money / taxi / business / Shorts hooks
        "грн", "гривень", "гривні", "долар", "доларів", "долари", "євро",
        "гроші", "грошей", "дохід", "заробіток", "заробив", "заробляти", "прибуток",
        "комісія", "комісії", "комісію", "нуль", "безкоштовно", "безплатно", "знижка",
        "акція", "бонус", "бонуси", "бонусів", "виплата", "виплати", "штраф", "штрафи",
        "борг", "борги", "боргів", "кредит", "кредити", "податок", "податки", "фоп",
        "баланс", "карта", "картку", "рахунок", "переказ", "готівка", "термінал",
        "таксі", "замовлення", "замовлень", "замовленнях", "поїздка", "поїздок",
        "водій", "водіїв", "пасажир", "розіграш", "приз", "призи", "виграти",
        "увага", "важливо", "секрет", "помилка", "помилку", "обережно", "головне",
        "проблема", "рішення", "результат", "правда", "реально", "терміново",
        "завтра", "сьогодні", "щодня", "мільйон", "тисяч", "тисячі", "сотні",
        "уклон", "uklon", "bolt", "болт", "uber", "убер", "iban", "tiktok",
        "тікток", "youtube", "ютуб", "shorts", "шортс", "reels", "рілс",
        "instagram", "інстаграм", "telegram", "телеграм", "monobank", "монобанк",
        "приват", "приватбанк", "дію", "дія", "ai", "ші", "чат", "бот"
    )

    private val STOP_WORDS = setOf(
        "і", "й", "та", "або", "чи", "але", "проте", "зате", "бо", "що", "щоб", "як",
        "якщо", "коли", "поки", "де", "куди", "звідки", "чому", "хто", "який", "яка",
        "яке", "які", "цей", "ця", "це", "ці", "той", "та", "те", "ті", "він", "вона",
        "воно", "вони", "ми", "ви", "ти", "я", "мене", "мені", "мною", "тебе", "тобі",
        "його", "її", "їх", "нас", "нам", "вас", "вам", "свій", "своя", "своє", "свої",
        "мій", "моя", "моє", "мої", "наш", "наша", "наше", "наші", "ваш", "ваша",
        "в", "у", "на", "до", "від", "з", "із", "зі", "за", "над", "під", "перед",
        "після", "при", "про", "для", "без", "через", "біля", "коло", "між", "по",
        "не", "ні", "би", "б", "же", "ж", "от", "ось", "ну", "так", "там", "тут",
        "вже", "ще", "дуже", "просто", "саме", "тільки", "лише", "навіть", "також",
        "теж", "ніби", "наче", "можна", "треба", "потрібно", "буде", "був", "була",
        "було", "були", "бути", "є", "має", "маю", "може", "можу", "зараз", "потім",
        "цього", "цьому", "тому", "один", "одна", "одне", "два", "дві", "три",
        "the", "and", "for", "that", "this", "with", "you", "are", "was", "have", "from"
    )

    /**
     * Merges Parakeet / SentencePiece BPE tokens into proper words with exact timestamps.
     * Correctly handles standalone "▁" / " " tokens emitted before digits (e.g. "під" + "▁" + "1" + "0" + "%").
     */
    fun mergeParakeetTokensToWords(
        tokens: Array<String>,
        timestamps: FloatArray,
        durations: FloatArray = FloatArray(0),
        timeOffsetSec: Float = 0f
    ): List<TimedWord> {
        if (tokens.isEmpty()) return emptyList()

        data class MutableWord(
            var text: String,
            var startSec: Float,
            var endSec: Float
        )

        val words = mutableListOf<MutableWord>()
        var pendingSpace = false

        for (i in tokens.indices) {
            val raw = tokens[i]
            if (raw.isEmpty()) continue

            val tStart = (timestamps.getOrNull(i) ?: 0f) + timeOffsetSec
            val dur = durations.getOrNull(i) ?: 0f
            val nextStart = timestamps.getOrNull(i + 1)?.let { it + timeOffsetSec }
            val tEnd = when {
                dur > 0.005f -> tStart + dur
                nextStart != null && nextStart > tStart -> nextStart
                else -> tStart + 0.16f
            }

            // Standalone SentencePiece word-boundary marker or space
            if (raw == "▁" || raw.isBlank()) {
                pendingSpace = true
                continue
            }

            val startsWithBoundary = raw.startsWith("▁") || raw.startsWith(" ")
            val clean = raw.replace("▁", "").trim()
            if (clean.isEmpty()) {
                if (startsWithBoundary) pendingSpace = true
                continue
            }

            // Attach standalone trailing punctuation to previous word
            if (TRAILING_PUNCT_REGEX.matches(clean) && words.isNotEmpty()) {
                val prev = words.last()
                prev.text += clean
                prev.endSec = max(prev.endSec, tEnd)
                pendingSpace = false
                continue
            }

            val startNewWord = words.isEmpty() || startsWithBoundary || pendingSpace
            pendingSpace = false

            if (startNewWord) {
                words.add(MutableWord(clean, tStart, max(tEnd, tStart + 0.06f)))
            } else {
                val prev = words.last()
                prev.text += clean
                prev.endSec = max(prev.endSec, tEnd)
            }
        }

        // Normalize timestamps so they never overlap or collapse to zero duration
        for (i in words.indices) {
            val cur = words[i]
            val next = words.getOrNull(i + 1)
            if (next != null && cur.endSec > next.startSec) {
                cur.endSec = max(cur.startSec + 0.04f, next.startSec)
            }
            if (cur.endSec <= cur.startSec) {
                cur.endSec = cur.startSec + 0.12f
            }
        }

        return words.map { TimedWord(it.text, it.startSec, it.endSec) }
    }

    /**
     * Chunks word-level timestamps into fast Shorts-paced subtitle cues (default 3 words).
     */
    fun chunkWordsIntoCues(
        words: List<TimedWord>,
        maxWords: Int = 3,
        maxChars: Int = 24,
        pauseBreakSec: Float = 0.45f,
        applyAutoKeywords: Boolean = true
    ): List<SubtitleCue> {
        if (words.isEmpty()) return emptyList()
        val safeMaxWords = maxWords.coerceIn(1, 8)
        val cues = mutableListOf<SubtitleCue>()
        val bucket = mutableListOf<TimedWord>()

        fun flush() {
            if (bucket.isEmpty()) return
            val rawText = bucket.joinToString(" ") { it.word }
            val finalText = if (applyAutoKeywords) autoMarkKeywords(rawText) else rawText
            val start = bucket.first().startSec
            val end = max(bucket.last().endSec, start + 0.25f)
            cues.add(
                SubtitleCue(
                    startSec = start,
                    endSec = end,
                    text = finalText,
                    words = bucket.toList()
                )
            )
            bucket.clear()
        }

        for (w in words) {
            if (bucket.isNotEmpty()) {
                val prev = bucket.last()
                val gap = w.startSec - prev.endSec
                val projectedLen = bucket.sumOf { it.word.length + 1 } + w.word.length
                val prevEndsSentence = prev.word.endsWith(".") ||
                    prev.word.endsWith("!") ||
                    prev.word.endsWith("?")

                if (prevEndsSentence ||
                    gap >= pauseBreakSec ||
                    bucket.size >= safeMaxWords ||
                    (bucket.size >= 2 && projectedLen > maxChars)
                ) {
                    flush()
                }
            }
            bucket.add(w)
        }
        flush()

        // Ensure monotonic non-overlapping cues
        for (i in 0 until cues.size - 1) {
            val cur = cues[i]
            val next = cues[i + 1]
            if (cur.endSec > next.startSec) {
                cues[i] = cur.copy(endSec = max(cur.startSec + 0.1f, next.startSec))
            }
        }

        return cues
    }

    /**
     * Re-chunks existing cues when the user changes maxWordsPerCue (e.g. 2, 3, or 4 words).
     */
    fun rechunkCues(
        cues: List<SubtitleCue>,
        maxWords: Int,
        applyAutoKeywords: Boolean
    ): List<SubtitleCue> {
        val allWords = mutableListOf<TimedWord>()
        for (cue in cues) {
            if (cue.words.isNotEmpty()) {
                allWords.addAll(cue.words)
            } else {
                val plain = stripKeywordStars(cue.text).trim()
                if (plain.isEmpty()) continue
                val parts = plain.split(Regex("\\s+")).filter { it.isNotBlank() }
                if (parts.isEmpty()) continue
                val step = ((cue.endSec - cue.startSec).coerceAtLeast(0.2f)) / parts.size
                parts.forEachIndexed { idx, w ->
                    val s = cue.startSec + idx * step
                    allWords.add(TimedWord(w, s, s + step))
                }
            }
        }
        return chunkWordsIntoCues(
            words = allWords,
            maxWords = maxWords,
            applyAutoKeywords = applyAutoKeywords
        )
    }

    /**
     * Automatically wraps key Ukrainian/English/numeric words in *stars* for Shorts emphasis.
     */
    fun autoMarkKeywords(rawText: String): String {
        val clean = stripKeywordStars(rawText).trim()
        if (clean.isEmpty()) return ""
        val tokens = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return ""

        val markedIndices = mutableSetOf<Int>()
        val maxMarks = if (tokens.size >= 4) 2 else 1

        // Pass 1: numbers, percentages, currency, and high-impact keywords
        for (i in tokens.indices) {
            if (markedIndices.size >= maxMarks) break
            val token = tokens[i]
            val normalized = normalizeWord(token)
            if (NUMBER_OR_MONEY_REGEX.matches(token) || normalized in HIGH_PRIORITY_KEYWORDS) {
                markedIndices.add(i)
            }
        }

        // Pass 2: if nothing matched yet and cue has >= 2 words, highlight strongest content word
        if (markedIndices.isEmpty() && tokens.size >= 2) {
            var bestIdx = -1
            var bestLen = 0
            for (i in tokens.indices) {
                val normalized = normalizeWord(tokens[i])
                if (normalized.length >= 6 && normalized !in STOP_WORDS && normalized.length > bestLen) {
                    bestLen = normalized.length
                    bestIdx = i
                }
            }
            if (bestIdx >= 0) {
                markedIndices.add(bestIdx)
            }
        }

        return tokens.mapIndexed { idx, token ->
            if (idx in markedIndices) "*$token*" else token
        }.joinToString(" ")
    }

    fun stripKeywordStars(text: String): String = text.replace("*", "")

    fun parseWordTokens(text: String): List<StyledWordToken> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        return trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }.map { raw ->
            val isKey = raw.length >= 2 && raw.startsWith("*") && raw.endsWith("*")
            val clean = raw.replace("*", "")
            StyledWordToken(text = clean, isKeyword = isKey)
        }.filter { it.text.isNotEmpty() }
    }

    fun toggleKeywordAt(text: String, wordIndex: Int): String {
        val tokens = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.toMutableList()
        if (wordIndex !in tokens.indices) return text
        val cur = tokens[wordIndex]
        tokens[wordIndex] = if (cur.startsWith("*") && cur.endsWith("*") && cur.length >= 2) {
            cur.substring(1, cur.length - 1)
        } else {
            "*${cur.replace("*", "")}*"
        }
        return tokens.joinToString(" ")
    }

    fun formatSrt(cues: List<SubtitleCue>): String {
        val sb = StringBuilder()
        cues.forEachIndexed { idx, cue ->
            val plain = stripKeywordStars(cue.text).trim()
            if (plain.isNotEmpty()) {
                sb.append(idx + 1).append('\n')
                sb.append(formatSrtTime(cue.startSec))
                    .append(" --> ")
                    .append(formatSrtTime(cue.endSec))
                    .append('\n')
                sb.append(plain).append("\n\n")
            }
        }
        return sb.toString()
    }

    fun formatSrtTime(sec: Float): String {
        val totalMs = (sec.coerceAtLeast(0f) * 1000f).toLong()
        val h = totalMs / 3_600_000
        val m = (totalMs % 3_600_000) / 60_000
        val s = (totalMs % 60_000) / 1000
        val ms = totalMs % 1000
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, ms)
    }

    fun formatShortTime(sec: Float): String {
        val totalMs = (sec.coerceAtLeast(0f) * 1000f).toLong()
        val m = totalMs / 60_000
        val s = (totalMs % 60_000) / 1000
        val tenths = (totalMs % 1000) / 100
        return String.format(Locale.US, "%02d:%02d.%d", m, s, tenths)
    }

    private fun normalizeWord(word: String): String {
        return word
            .lowercase(Locale.forLanguageTag("uk"))
            .trim { !it.isLetterOrDigit() && it != '\'' && it != '’' }
    }
}
