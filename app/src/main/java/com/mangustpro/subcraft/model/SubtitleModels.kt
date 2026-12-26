package com.mangustpro.subcraft.model

import java.util.UUID

data class TimedWord(
    val word: String,
    val startSec: Float,
    val endSec: Float
)

data class SubtitleCue(
    val id: String = UUID.randomUUID().toString(),
    val startSec: Float,
    val endSec: Float,
    val text: String,
    val words: List<TimedWord> = emptyList()
)

enum class AnimMode(val labelUa: String, val shortUa: String) {
    PILL("Плашка (Veed)", "Плашка"),
    POP_IN("Поява по словах", "По словах"),
    WORD_COLOR("Колір активного слова", "Колір слова"),
    CLASSIC("Класика", "Класика")
}

enum class AdaptiveContrast(val labelUa: String) {
    AUTO_TINT("Авто-відтінок"),
    SCRIM("Підложка"),
    OFF("Вимк.")
}

enum class SubtitleFont(val displayName: String, val assetPath: String) {
    MONTSERRAT("Montserrat", "fonts/montserrat_extrabold.ttf"),
    RUBIK("Rubik", "fonts/rubik_bold.ttf"),
    OSWALD("Oswald", "fonts/oswald_bold.ttf"),
    ROBOTO("Roboto", "fonts/roboto_bold.ttf"),
    IMPACT("Impact", "fonts/impact.ttf")
}

data class SubtitleStyle(
    val font: SubtitleFont = SubtitleFont.MONTSERRAT,
    val fontSizePxRef: Float = 66f,    // Reference size on 1080px width video
    val yPercent: Float = 72f,         // 12..92% vertical center
    val maxWidthPercent: Float = 86f,  // 55..95% of frame width
    val scaleYPercent: Float = 100f,   // 80..135% vertical stretch (like Mac SubCraft)
    val letterSpacingEm: Float = 0f,   // -0.04..0.14 em
    val uppercase: Boolean = true,
    val italic: Boolean = true,
    val textColor: Int = 0xFFFFFFFF.toInt(),
    val keywordColor: Int = 0xFFFFD23F.toInt(),
    val pillColor: Int = 0xFFFFD23F.toInt(),
    val pillTextColor: Int = 0xFF0A0C12.toInt(),
    val outlineColor: Int = 0xFF000000.toInt(),
    val outlineWidthRef: Float = 7f,
    val bgBoxOpacity: Float = 0f,      // 0..0.90 optional solid dark box behind block
    val shadowEnabled: Boolean = true,
    val animMode: AnimMode = AnimMode.PILL,
    val adaptiveContrast: AdaptiveContrast = AdaptiveContrast.AUTO_TINT,
    val maxWordsPerCue: Int = 3,
    val autoKeywords: Boolean = true
)

data class StylePreset(
    val id: String,
    val name: String,
    val previewSample: String,
    val style: SubtitleStyle
)

object StylePresets {
    val all: List<StylePreset> = listOf(
        StylePreset(
            id = "mangust_yellow",
            name = "@mangustpro",
            previewSample = "0% КОМІСІЇ",
            style = SubtitleStyle(
                font = SubtitleFont.MONTSERRAT,
                fontSizePxRef = 66f,
                yPercent = 72f,
                maxWidthPercent = 86f,
                scaleYPercent = 104f,
                uppercase = true,
                italic = true,
                textColor = 0xFFFFFFFF.toInt(),
                keywordColor = 0xFFFFD23F.toInt(),
                pillColor = 0xFFFFD23F.toInt(),
                pillTextColor = 0xFF0A0C12.toInt(),
                outlineColor = 0xFF000000.toInt(),
                outlineWidthRef = 7f,
                shadowEnabled = true,
                animMode = AnimMode.PILL,
                adaptiveContrast = AdaptiveContrast.AUTO_TINT,
                maxWordsPerCue = 3
            )
        ),
        StylePreset(
            id = "veed_coral",
            name = "TikTok Корал",
            previewSample = "ТОП ідея",
            style = SubtitleStyle(
                font = SubtitleFont.RUBIK,
                fontSizePxRef = 62f,
                yPercent = 73f,
                maxWidthPercent = 84f,
                scaleYPercent = 100f,
                uppercase = false,
                italic = true,
                textColor = 0xFFFFF3B0.toInt(),
                keywordColor = 0xFFFFD23F.toInt(),
                pillColor = 0xFFF97362.toInt(),
                pillTextColor = 0xFFFFFFFF.toInt(),
                outlineColor = 0xFF000000.toInt(),
                outlineWidthRef = 6f,
                shadowEnabled = true,
                animMode = AnimMode.PILL,
                adaptiveContrast = AdaptiveContrast.AUTO_TINT,
                maxWordsPerCue = 3
            )
        ),
        StylePreset(
            id = "green_pop",
            name = "Зелений Pop",
            previewSample = "ПО СЛОВАХ",
            style = SubtitleStyle(
                font = SubtitleFont.MONTSERRAT,
                fontSizePxRef = 68f,
                yPercent = 70f,
                maxWidthPercent = 86f,
                scaleYPercent = 102f,
                uppercase = true,
                italic = false,
                textColor = 0xFFFFFFFF.toInt(),
                keywordColor = 0xFF4ADE80.toInt(),
                pillColor = 0xFF22C55E.toInt(),
                pillTextColor = 0xFF07130B.toInt(),
                outlineColor = 0xFF000000.toInt(),
                outlineWidthRef = 8f,
                shadowEnabled = true,
                animMode = AnimMode.POP_IN,
                adaptiveContrast = AdaptiveContrast.AUTO_TINT,
                maxWordsPerCue = 3
            )
        ),
        StylePreset(
            id = "neon_blue",
            name = "Неон Синій",
            previewSample = "АКЦЕНТ",
            style = SubtitleStyle(
                font = SubtitleFont.MONTSERRAT,
                fontSizePxRef = 64f,
                yPercent = 72f,
                maxWidthPercent = 86f,
                scaleYPercent = 100f,
                uppercase = true,
                italic = false,
                textColor = 0xFFFFFFFF.toInt(),
                keywordColor = 0xFF38BDF8.toInt(),
                pillColor = 0xFF2563EB.toInt(),
                pillTextColor = 0xFFFFFFFF.toInt(),
                outlineColor = 0xFF000000.toInt(),
                outlineWidthRef = 7f,
                shadowEnabled = true,
                animMode = AnimMode.PILL,
                adaptiveContrast = AdaptiveContrast.AUTO_TINT,
                maxWordsPerCue = 3
            )
        ),
        StylePreset(
            id = "clean_word",
            name = "Колір Слова",
            previewSample = "ЧИСТИЙ",
            style = SubtitleStyle(
                font = SubtitleFont.OSWALD,
                fontSizePxRef = 70f,
                yPercent = 73f,
                maxWidthPercent = 88f,
                scaleYPercent = 108f,
                uppercase = true,
                italic = false,
                textColor = 0xFFFFFFFF.toInt(),
                keywordColor = 0xFFFFD23F.toInt(),
                pillColor = 0xFFFFD23F.toInt(),
                pillTextColor = 0xFF0A0C12.toInt(),
                outlineColor = 0xFF000000.toInt(),
                outlineWidthRef = 8f,
                shadowEnabled = true,
                animMode = AnimMode.WORD_COLOR,
                adaptiveContrast = AdaptiveContrast.AUTO_TINT,
                maxWordsPerCue = 3
            )
        ),
        StylePreset(
            id = "classic_box",
            name = "Класика Бокс",
            previewSample = "На фоні",
            style = SubtitleStyle(
                font = SubtitleFont.ROBOTO,
                fontSizePxRef = 56f,
                yPercent = 76f,
                maxWidthPercent = 88f,
                scaleYPercent = 100f,
                uppercase = false,
                italic = false,
                textColor = 0xFFFFFFFF.toInt(),
                keywordColor = 0xFFFFD23F.toInt(),
                pillColor = 0xFF3B82F6.toInt(),
                pillTextColor = 0xFFFFFFFF.toInt(),
                outlineColor = 0xFF000000.toInt(),
                outlineWidthRef = 3f,
                bgBoxOpacity = 0.72f,
                shadowEnabled = false,
                animMode = AnimMode.CLASSIC,
                adaptiveContrast = AdaptiveContrast.OFF,
                maxWordsPerCue = 4
            )
        )
    )
}

data class VideoClipInfo(
    val uriString: String,
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotation: Int
) {
    val displayWidth: Int get() = if (rotation == 90 || rotation == 270) height else width
    val displayHeight: Int get() = if (rotation == 90 || rotation == 270) width else height
}

data class LumaSample(
    val timeSec: Float,
    val luma: Float
)

data class UpdateInfo(
    val versionName: String,
    val tagName: String,
    val releaseNotes: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val htmlUrl: String
)
