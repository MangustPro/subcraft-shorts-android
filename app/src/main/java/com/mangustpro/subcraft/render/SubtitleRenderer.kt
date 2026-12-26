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
import kotlin.math.abs
import kotlin.math.max

/**
 * Single source of truth for subtitle drawing (1:1 parity between live preview and Media3 MP4 export).
 * Supports scaleY vertical stretch, letterSpacing, solid box opacity, and Auto-Tint / Scrim contrast.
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

        val scale = width / 1080f
        val fontSizePx = (style.fontSizePxRef * scale).coerceAtLeast(10f)
        val outlinePx = (style.outlineWidthRef * scale).coerceAtLeast(0f)
        val scaleYFactor = (style.scaleYPercent / 100f).coerceIn(0.75f, 1.4f)

        val tf = getTypeface(context, style.font)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = tf
            textSize = fontSizePx
            textSkewX = if (style.italic) -0.15f else 0f
            letterSpacing = style.letterSpacingEm.coerceIn(-0.06f, 0.18f)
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

        var activeIdx = 0
        for (i in allItems.indices) {
            if (timeSec >= allItems[i].startSec - 0.02f) {
                activeIdx = i
            }
        }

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
        val rawTextHeight = fm.descent - fm.ascent
        val textHeight = rawTextHeight * scaleYFactor
        val lineStep = textHeight * 1.18f
        val totalBlockHeight = textHeight + (lines.size - 1) * lineStep

        val marginV = 24f * scale
        val desiredCenterY = height * (style.yPercent / 100f)
        val minCenterY = marginV + totalBlockHeight / 2f
        val maxCenterY = (height - marginV - totalBlockHeight / 2f).coerceAtLeast(minCenterY)
        val centerY = desiredCenterY.coerceIn(minCenterY, maxCenterY)
        val blockTopY = centerY - totalBlockHeight / 2f

        // Compute adaptive contrast behavior
        val bgLuma = lumaMap?.sampleLuma(timeSec, style.yPercent / 100f) ?: 0.25f
        val isBrightBg = bgLuma > 0.64f
        val useAutoDarkText = style.adaptiveContrast == AdaptiveContrast.AUTO_TINT && isBrightBg && style.bgBoxOpacity < 0.35f

        val scrimAlpha = max(
            style.bgBoxOpacity.coerceIn(0f, 0.92f),
            when (style.adaptiveContrast) {
                AdaptiveContrast.SCRIM -> ((bgLuma - 0.42f) / 0.28f).coerceIn(0.45f, 0.78f)
                AdaptiveContrast.AUTO_TINT -> 0f
                AdaptiveContrast.OFF -> 0f
            }
        )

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
                color = Color.argb((scrimAlpha * 255).toInt().coerceIn(0, 235), 9, 11, 16)
            }
            canvas.drawRoundRect(scrimRect, 20f * scale, 20f * scale, scrimPaint)
        }

        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = style.pillColor
            if (style.shadowEnabled) {
                setShadowLayer(12f * scale, 0f, 4f * scale, Color.argb(145, 0, 0, 0))
            }
        }

        val pillPadX = 16f * scale
        val pillPadY = 8f * scale
        val pillRadius = 16f * scale

        lines.forEachIndexed { lineIdx, line ->
            val lineW = line.sumOf { it.widthPx.toDouble() }.toFloat() + max(0, line.size - 1) * spaceWidth
            var cursorX = (width - lineW) / 2f
            val lineTopY = blockTopY + lineIdx * lineStep
            val lineCenterY = lineTopY + textHeight / 2f
            val unscaledBaselineY = lineCenterY - (fm.ascent + fm.descent) / 2f

            line.forEach { item ->
                val isActiveWord = item.index == activeIdx
                val elapsed = (timeSec - item.startSec).coerceAtLeast(0f)

                val wordScale = when {
                    style.animMode == AnimMode.POP_IN && isActiveWord -> {
                        val p = (elapsed / 0.11f).coerceIn(0f, 1f)
                        if (p < 0.65f) 0.85f + (p / 0.65f) * 0.21f
                        else 1.06f - ((p - 0.65f) / 0.35f) * 0.06f
                    }
                    style.animMode == AnimMode.PILL && isActiveWord -> {
                        val p = (elapsed / 0.09f).coerceIn(0f, 1f)
                        0.96f + 0.04f * p
                    }
                    style.animMode == AnimMode.WORD_COLOR && isActiveWord -> 1.06f
                    else -> 1f
                }

                val wordCenterX = cursorX + item.widthPx / 2f
                val drawPill = style.animMode == AnimMode.PILL && isActiveWord

                canvas.save()
                if (wordScale != 1f) {
                    canvas.scale(wordScale, wordScale, wordCenterX, lineCenterY)
                }

                if (drawPill) {
                    val skewPad = if (style.italic) fontSizePx * 0.08f else 0f
                    val pillRect = RectF(
                        cursorX - pillPadX - skewPad * 0.3f,
                        lineTopY - pillPadY,
                        cursorX + item.widthPx + pillPadX + skewPad,
                        lineTopY + textHeight + pillPadY
                    )
                    canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillPaint)

                    canvas.save()
                    if (scaleYFactor != 1f) {
                        canvas.scale(1f, scaleYFactor, wordCenterX, lineCenterY)
                    }
                    textPaint.clearShadowLayer()
                    textPaint.color = style.pillTextColor
                    canvas.drawText(item.display, cursorX, unscaledBaselineY, textPaint)
                    canvas.restore()
                } else {
                    val baseFillColor = when {
                        style.animMode == AnimMode.WORD_COLOR && isActiveWord -> style.keywordColor
                        style.animMode == AnimMode.POP_IN && isActiveWord -> style.keywordColor
                        item.isKeyword -> style.keywordColor
                        else -> style.textColor
                    }

                    val effectiveFill = if (useAutoDarkText && isLightColor(baseFillColor)) {
                        0xFF10131A.toInt()
                    } else {
                        baseFillColor
                    }
                    val effectiveOutline = if (useAutoDarkText && isLightColor(baseFillColor)) {
                        0xF2FFFFFF.toInt()
                    } else {
                        style.outlineColor
                    }

                    strokePaint.color = effectiveOutline
                    if (style.shadowEnabled && !useAutoDarkText) {
                        strokePaint.setShadowLayer(
                            10f * scale,
                            0f,
                            4f * scale,
                            Color.argb(195, 0, 0, 0)
                        )
                    } else {
                        strokePaint.clearShadowLayer()
                    }

                    canvas.save()
                    if (scaleYFactor != 1f) {
                        canvas.scale(1f, scaleYFactor, wordCenterX, lineCenterY)
                    }
                    if (outlinePx > 0.2f) {
                        canvas.drawText(item.display, cursorX, unscaledBaselineY, strokePaint)
                    }
                    textPaint.clearShadowLayer()
                    textPaint.color = effectiveFill
                    canvas.drawText(item.display, cursorX, unscaledBaselineY, textPaint)
                    canvas.restore()
                }

                canvas.restore()
                cursorX += item.widthPx + spaceWidth
            }
        }
    }

    private fun isLightColor(argb: Int): Boolean {
        val r = Color.red(argb) / 255.0
        val g = Color.green(argb) / 255.0
        val b = Color.blue(argb) / 255.0
        val luma = 0.2126 * r + 0.7152 * g + 0.0722 * b
        return luma > 0.65
    }

    private fun findActiveCue(cues: List<SubtitleCue>, timeSec: Float): SubtitleCue? {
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

        if (greedy.size == 2 && items.size >= 3) {
            var bestSplit = -1
            var bestDiff = Float.MAX_VALUE
            for (split in 1 until items.size) {
                val w1 = lineWidth(items.subList(0, split), spaceWidth)
                val w2 = lineWidth(items.subList(split, items.size), spaceWidth)
                if (w1 <= maxWidth && w2 <= maxWidth) {
                    val diff = abs(w1 - w2)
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
