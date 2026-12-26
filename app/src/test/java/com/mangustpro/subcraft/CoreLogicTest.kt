package com.mangustpro.subcraft

import com.mangustpro.subcraft.model.SubtitleCue
import com.mangustpro.subcraft.stt.TextUtils
import com.mangustpro.subcraft.update.UpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreLogicTest {

    @Test
    fun mergeParakeetTokens_handlesStandaloneSpaceBeforeDigitsAndPunctuation() {
        val tokens = arrayOf("▁замовлень", "▁під", "▁", "1", "0", "%", ",", "▁щодня", "!")
        val times = floatArrayOf(0.10f, 0.40f, 0.65f, 0.70f, 0.78f, 0.85f, 0.90f, 1.10f, 1.45f)
        val durs = floatArrayOf(0.25f, 0.20f, 0.04f, 0.08f, 0.07f, 0.05f, 0.04f, 0.30f, 0.05f)

        val words = TextUtils.mergeParakeetTokensToWords(tokens, times, durs)
        assertEquals(listOf("замовлень", "під", "10%,", "щодня!"), words.map { it.word })
        assertTrue(words[0].startSec >= 0.10f)
        assertTrue(words[2].startSec >= 0.70f)
        for (i in 0 until words.lastIndex) {
            assertTrue("Monotonic timestamps", words[i].endSec <= words[i + 1].startSec + 0.001f)
        }
    }

    @Test
    fun chunkWordsIntoCues_respectsMaxWordsAndSentenceBreaks() {
        val tokens = arrayOf("▁Привіт", "!", "▁Це", "▁Uklon", "▁таксі", "▁під", "▁", "0", "%", "▁комісії")
        val times = floatArrayOf(0.0f, 0.3f, 0.5f, 0.8f, 1.1f, 1.4f, 1.6f, 1.7f, 1.8f, 2.0f)

        val words = TextUtils.mergeParakeetTokensToWords(tokens, times)
        val cues = TextUtils.chunkWordsIntoCues(words, maxWords = 3, applyAutoKeywords = true)

        assertTrue(cues.size >= 3)
        assertEquals("Привіт!", TextUtils.stripKeywordStars(cues[0].text))
        assertTrue(cues.any { it.text.contains("*Uklon*") || it.text.contains("*таксі*") })
        assertTrue(cues.any { it.text.contains("*0%*") })
    }

    @Test
    fun autoMarkKeywords_highlightsNumbersAndUkrainianImpactWords() {
        val marked = TextUtils.autoMarkKeywords("16 замовлень під 0% комісії")
        assertTrue(marked.contains("*16*"))
        assertTrue(marked.contains("*замовлень*") || marked.contains("*0%*"))
    }

    @Test
    fun toggleKeywordAt_flipsStarsCleanly() {
        val toggled = TextUtils.toggleKeywordAt("Привіт *світ* тут", 1)
        assertEquals("Привіт світ тут", toggled)
        val toggledOn = TextUtils.toggleKeywordAt(toggled, 2)
        assertEquals("Привіт світ *тут*", toggledOn)
    }

    @Test
    fun formatSrt_stripsStarsAndFormatsTimestamps() {
        val cues = listOf(
            SubtitleCue(startSec = 1.25f, endSec = 2.5f, text = "Отримай *бонус* 500 грн")
        )
        val srt = TextUtils.formatSrt(cues)
        assertTrue(srt.contains("1\n00:00:01,250 --> 00:00:02,500\nОтримай бонус 500 грн"))
    }

    @Test
    fun semVerComparison_detectsNewerReleases() {
        assertTrue(UpdateManager.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(UpdateManager.isNewerVersion("1.1.0", "1.0.9"))
        assertTrue(UpdateManager.isNewerVersion("v2.0.0", "1.9.9"))
        assertFalse(UpdateManager.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(UpdateManager.isNewerVersion("1.0.0", "1.0.1"))
        assertFalse(UpdateManager.isNewerVersion("0.9.5", "1.0.0"))
    }
}
