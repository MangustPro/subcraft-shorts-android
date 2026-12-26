package com.mangustpro.subcraft.render

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.mangustpro.subcraft.model.AdaptiveContrast
import com.mangustpro.subcraft.model.AnimMode
import com.mangustpro.subcraft.model.SubtitleCue
import com.mangustpro.subcraft.model.SubtitleFont
import com.mangustpro.subcraft.model.SubtitleStyle
import com.mangustpro.subcraft.stt.StyledWordToken
import com.mangustpro.subcraft.stt.TextUtils
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

/**
 * Single source of truth for subtitle drawing.
 * Used identically by BOTH live Jetpack Compose preview AND Media3 CanvasOverlay MP4 export (1:1 parity).
 */
object SubtitleRenderer {

    private val typefaceCache = ConcurrentHashMap<String, Typeface>()

    private data class WordItem(
        val display: String,
        val isKeyword: Boolean,
        val index: Int,
        val startSec: Float,
        val endSec: Float,
        val widthPx: Float
    )

    fun getTypeface(context: Context, font: SubtitleFont): Typeface {
        return typefaceCache.getOrPut(font.assetPath) {
            try {
                Typeface.createFromAsset(context.assets, font.assetPath)
            } catch (_: Throwable) {
                Typeface.DEFAULT_BOLD
            }
        }
    }

    fun drawFrame(
        context: Context,
        canvas: Canvas,
        width: Int,
        height: Int,
        timeSec: Float,
        cues: List<SubtitleCue>,
        style: SubtitleStyle,
        lumaMap: LumaBandMap? = null
    ) {
        if (width <= 0 || height <= 0 || cues.isEmpty()) return

        val cue = findActiveCue(cues, timeSec) ?: return
        val parsed = TextUtils.parseWordTokens(cue.text)
        if (parsed.isEmpty()) return

        // Scale everything relative to 1080px reference width (standard 1080x1920 Shorts)
        val scale = width / 1080f
        val fontSizePx = (style.fontSizePxRef * scale).coerceAtLeast(10f)
        val outlinePx = (style.outlineWidthRef * scale).coerceAtLeast(0f)

        val tf = getTypeface(context, style.font)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = tf
            textSize = fontSizePx
            textSkewX = if (style.italic) -0.15f else 0f
            textAlign = Paint.Align.LEFT
        }
        val strokePaint = Paint(textPaint).apply {
            this.style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            strokeWidth = outlinePx * 2f
            color = style.outlineColor
        }

        val wordTimings = computeWordTimings(cue, parsed)
        val localeUk = Locale.forLanguageTag("uk")

        val allItems = parsed.mapIndexed { idx, token ->
            val shown = if (style.uppercase) token.text.uppercase(localeUk) else token.text
            val (wStart, wEnd) = wordTimings[idx]
            WordItem(
                display = shown,
                isKeyword = token.isKeyword,
                index = idx,
                startSec = wStart,
                endSec = wEnd,
                widthPx = textPaint.measureText(shown)
            )
        }

        // Determine currently spoken word index
        var activeIdx = 0
        for (i in allItems.indices) {
            if (timeSec >= allItems[i].startSec - 0.02f) {
                activeIdx = i
            }
        }

        // In POP_IN mode, only show words spoken up to current time
        val visibleItems = if (style.animMode == AnimMode.POP_IN) {
            allItems.subList(0, (activeIdx + 1).coerceIn(1, allItems.size))
        } else {
            allItems
        }

        val spaceWidth = textPaint.measureText(" ") * 1.18f
        val maxLineWidth = width * (style.maxWidthPercent / 100f)
        val lines = wrapBalanced(visibleItems, spaceWidth, maxLineWidth)
        if (lines.isEmpty()) return

        val fm = textPaint.fontMetrics
        val textHeight = fm.descent - fm.ascent
        val lineStep = textHeight * 1.18f
        val totalBlockHeight = textHeight + (lines.size - 1) * lineStep

        // Center block vertically around style.yPercent, clamped inside frame with padding
        val marginV = 24f * scale
        val desiredCenterY = height * (style.yPercent / 100f)
        val minCenterY = marginV + totalBlockHeight / 2f
        val maxCenterY = (height - marginV - totalBlockHeight / 2f).coerceAtLeast(minCenterY)
        val centerY = desiredCenterY.coerceIn(minCenterY, maxCenterY)
        val blockTopY = centerY - totalBlockHeight / 2f

        // Compute adaptive contrast scrim if needed
        val bgLuma = lumaMap?.sampleLuma(timeSec, style.yPercent / 100f) ?: 0.25f
        val scrimAlpha = when (style.adaptiveContrast) {
            AdaptiveContrast.OFF -> 0f
            AdaptiveContrast.SCRIM -> 0.72f
            AdaptiveContrast.AUTO -> {
                // Smoothly add crisp dark glass scrim when background is bright (>0.58)
                ((bgLuma - 0.56f) / 0.24f).coerceIn(0f, 1f) * 0.74f
            }
        }

        val maxMeasuredLineW = lines.maxOf { line ->
            line.sumOf { it.widthPx.toDouble() }.toFloat() + max(0, line.size - 1) * spaceWidth
        }

        if (scrimAlpha > 0.03f) {
            val padX = 28f * scale
            val padY = 18f * scale
            val scrimRect = RectF(
                (width - maxMeasuredLineW) / 2f - padX,
                blockTopY - padY,
                (width + maxMeasuredLineW) / 2f + padX,
                blockTopY + totalBlockHeight + padY
            )
            val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((scrimAlpha * 255).toInt().coerceIn(0, 220), 10, 12, 18)
            }
            canvas.drawRoundRect(scrimRect, 20f * scale, 20f * scale, scrimPaint)
        }

        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = style.pillColor
            if (style.shadowEnabled) {
                setShadowLayer(12f * scale, 0f, 4f * scale, Color.argb(140, 0, 0, 0))
            }
        }

        val pillPadX = 16f * scale
        val pillPadY = 8f * scale
        val pillRadius = 16f * scale

        // Draw lines
        lines.forEachIndexed { lineIdx, line ->
            val lineW = line.sumOf { it.widthPx.toDouble() }.toFloat() + max(0, line.size - 1) * spaceWidth
            var cursorX = (width - lineW) / 2f
            val lineTopY = blockTopY + lineIdx * lineStep
            val baselineY = lineTopY - fm.ascent

            line.forEach { item ->
                val isActiveWord = item.index == activeIdx
                val elapsed = (timeSec - item.startSec).coerceAtLeast(0f)

                val wordScale = when {
                    style.animMode == AnimMode.POP_IN && isActiveWord -> {
                        val p = (elapsed / 0.11f).coerceIn(0f, 1f)
                        // Snappy overshoot pop: 0.85 -> 1.06 -> 1.0
                        if (p < 0.65f) {
                            0.85f + (p / 0.65f) * 0.21f
                        } else {
                            1.06f - ((p - 0.65f) / 0.35f) * 0.06f
                        }
                    }
                    style.animMode == AnimMode.PILL && isActiveWord -> {
                        val p = (elapsed / 0.09f).coerceIn(0f, 1f)
                        0.96f + 0.04f * p
                    }
                    style.animMode == AnimMode.WORD_COLOR && isActiveWord -> 1.06f
                    else -> 1f
                }

                val wordCenterX = cursorX + item.widthPx / 2f
                val wordCenterY = lineTopY + textHeight / 2f

                canvas.save()
                if (wordScale != 1f) {
                    canvas.scale(wordScale, wordScale, wordCenterX, wordCenterY)
                }

                val drawPill = style.animMode == AnimMode.PILL && isActiveWord
                if (drawPill) {
                    // Compensate slight right slant of italic text on pill bounds
                    val skewPad = if (style.italic) fontSizePx * 0.08f else 0f
                    val pillRect = RectF(
                        cursorX - pillPadX - skewPad * 0.3f,
                        lineTopY - pillPadY,
                        cursorX + item.widthPx + pillPadX + skewPad,
                        lineTopY + textHeight + pillPadY
                    )
                    canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillPaint)

                    // Crisp text inside pill (no muddy thick outline on bright pill)
                    textPaint.clearShadowLayer()
                    textPaint.color = style.pillTextColor
                    canvas.drawText(item.display, cursorX, baselineY, textPaint)
                } else {
                    val fillColor = when {
                        style.animMode == AnimMode.WORD_COLOR && isActiveWord -> style.keywordColor
                        style.animMode == AnimMode.POP_IN && isActiveWord -> style.keywordColor
                        item.isKeyword -> style.keywordColor
                        else -> style.textColor
                    }

                    if (style.shadowEnabled) {
                        strokePaint.setShadowLayer(
                            10f * scale,
                            0f,
                            4f * scale,
                            Color.argb(190, 0, 0, 0)
                        )
                    } else {
                        strokePaint.clearShadowLayer()
                    }

                    if (outlinePx > 0.2f) {
                        canvas.drawText(item.display, cursorX, baselineY, strokePaint)
                    }
                    textPaint.clearShadowLayer()
                    textPaint.color = fillColor
                    canvas.drawText(item.display, cursorX, baselineY, textPaint)
                }

                canvas.restore()
                cursorX += item.widthPx + spaceWidth
            }
        }
    }

    private fun findActiveCue(cues: List<SubtitleCue>, timeSec: Float): SubtitleCue? {
        // Binary search for fast rendering at 60fps
        var lo = 0
        var hi = cues.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val c = cues[mid]
            when {
                timeSec < c.startSec -> hi = mid - 1
                timeSec > c.endSec -> lo = mid + 1
                else -> return c
            }
        }
        return null
    }

    private fun computeWordTimings(
        cue: SubtitleCue,
        tokens: List<StyledWordToken>
    ): List<Pair<Float, Float>> {
        if (cue.words.size == tokens.size && cue.words.isNotEmpty()) {
            return cue.words.map { it.startSec to it.endSec }
        }
        val totalDur = (cue.endSec - cue.startSec).coerceAtLeast(0.15f)
        val totalChars = tokens.sumOf { max(1, it.text.length) }.toFloat()
        var acc = cue.startSec
        return tokens.map { tok ->
            val frac = max(1, tok.text.length) / totalChars
            val dur = totalDur * frac
            val pair = acc to (acc + dur)
            acc += dur
            pair
        }
    }

    private fun wrapBalanced(
        items: List<WordItem>,
        spaceWidth: Float,
        maxWidth: Float
    ): List<List<WordItem>> {
        if (items.isEmpty()) return emptyList()

        val greedy = mutableListOf<MutableList<WordItem>>()
        var current = mutableListOf<WordItem>()
        var curW = 0f

        for (item in items) {
            val addW = if (current.isEmpty()) item.widthPx else spaceWidth + item.widthPx
            if (current.isNotEmpty() && curW + addW > maxWidth) {
                greedy.add(current)
                current = mutableListOf(item)
                curW = item.widthPx
            } else {
                current.add(item)
                curW += addW
            }
        }
        if (current.isNotEmpty()) greedy.add(current)

        // If exactly 2 lines and unbalanced (e.g. 3 words + 1 tiny word), find cleanest 2-line split
        if (greedy.size == 2 && items.size >= 3) {
            var bestSplit = -1
            var bestDiff = Float.MAX_VALUE
            for (split in 1 until items.size) {
                val w1 = lineWidth(items.subList(0, split), spaceWidth)
                val w2 = lineWidth(items.subList(split, items.size), spaceWidth)
                if (w1 <= maxWidth && w2 <= maxWidth) {
                    val diff = kotlin.math.abs(w1 - w2)
                    if (diff < bestDiff) {
                        bestDiff = diff
                        bestSplit = split
                    }
                }
            }
            if (bestSplit > 0) {
                return listOf(
                    items.subList(0, bestSplit),
                    items.subList(bestSplit, items.size)
                )
            }
        }

        return greedy
    }

    private fun lineWidth(line: List<WordItem>, spaceWidth: Float): Float {
        if (line.isEmpty()) return 0f
        return line.sumOf { it.widthPx.toDouble() }.toFloat() + (line.size - 1) * spaceWidth
    }
}
