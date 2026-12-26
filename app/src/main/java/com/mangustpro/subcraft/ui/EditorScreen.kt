package com.mangustpro.subcraft.ui

import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropPortrait
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.mangustpro.subcraft.model.AdaptiveContrast
import com.mangustpro.subcraft.model.AnimMode
import com.mangustpro.subcraft.model.StylePreset
import com.mangustpro.subcraft.model.StylePresets
import com.mangustpro.subcraft.model.SubtitleCue
import com.mangustpro.subcraft.model.SubtitleFont
import com.mangustpro.subcraft.render.SubtitleRenderer
import com.mangustpro.subcraft.stt.TextUtils
import java.util.Locale

private enum class EditorTab(val title: String) {
    SUBTITLES("Субтитри"),
    STYLE("Стиль"),
    CLIPS("Кліпи")
}

private val SWATCH_ACCENTS = listOf(
    0xFFFFD23F.toInt(), // MangustPro Yellow
    0xFFF97362.toInt(), // TikTok Coral
    0xFF22C55E.toInt(), // Emerald Green
    0xFF2563EB.toInt(), // Royal Blue
    0xFF38BDF8.toInt(), // Cyan
    0xFFA855F7.toInt(), // Violet
    0xFFEC4899.toInt(), // Pink
    0xFFFFFFFF.toInt(), // White
    0xFF0A0C12.toInt()  // Black
)

private val SWATCH_TEXT = listOf(
    0xFFFFFFFF.toInt(),
    0xFFFFF3B0.toInt(),
    0xFFFFD23F.toInt(),
    0xFF38BDF8.toInt(),
    0xFF4ADE80.toInt(),
    0xFF0A0C12.toInt()
)

private val SWATCH_PILL_TEXT = listOf(
    0xFF0A0C12.toInt(),
    0xFFFFFFFF.toInt(),
    0xFFFFF9DB.toInt()
)

private val SWATCH_OUTLINE = listOf(
    0xFF000000.toInt(),
    0xFF1E293B.toInt(),
    0xFFFFFFFF.toInt(),
    0xFFFFD23F.toInt()
)

@OptIn(UnstableApi::class)
@Composable
fun EditorScreen(
    state: SubCraftUiState,
    viewModel: SubCraftViewModel,
    onDownloadModel: () -> Unit,
    onStartStt: () -> Unit,
    onStartExport: () -> Unit,
    onAddMoreClips: () -> Unit,
    onSaveSrt: () -> Unit,
    onShareExported: (Uri) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedTab by remember { mutableStateOf(EditorTab.SUBTITLES) }
    var editingCue by remember { mutableStateOf<SubtitleCue?>(null) }
    var isDraggingY by remember { mutableStateOf(false) }

    val clipOffsetsMs = remember(state.clips) {
        val list = mutableListOf<Long>()
        var acc = 0L
        for (c in state.clips) {
            list.add(acc)
            acc += c.durationMs.coerceAtLeast(0L)
        }
        list
    }
    val totalDurationMs = state.totalDurationMs.coerceAtLeast(1000L)

    val videoAspect = remember(state.clips) {
        val first = state.clips.firstOrNull()
        val w = first?.displayWidth?.takeIf { it > 0 } ?: 1080
        val h = first?.displayHeight?.takeIf { it > 0 } ?: 1920
        (w.toFloat() / h.toFloat()).coerceIn(0.45f, 1.8f)
    }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
        }
    }

    var isPlaying by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(state.clips) {
        val items = state.clips.map { MediaItem.fromUri(Uri.parse(it.uriString)) }
        exoPlayer.setMediaItems(items)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = false
        currentPosMs = 0L
    }

    // Pause preview playback cleanly when user switches apps (background services keep running!)
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, isPlaying, clipOffsetsMs) {
        while (true) {
            withFrameNanos {
                val idx = exoPlayer.currentMediaItemIndex.coerceIn(0, (clipOffsetsMs.size - 1).coerceAtLeast(0))
                val base = clipOffsetsMs.getOrElse(idx) { 0L }
                val pos = base + exoPlayer.currentPosition.coerceAtLeast(0L)
                if (pos != currentPosMs) {
                    currentPosMs = pos.coerceIn(0L, totalDurationMs)
                }
            }
            if (!isPlaying) {
                kotlinx.coroutines.delay(120L)
            }
        }
    }

    fun seekGlobal(targetMs: Long) {
        val clamped = targetMs.coerceIn(0L, totalDurationMs)
        var targetIdx = 0
        for (i in clipOffsetsMs.indices) {
            if (clamped >= clipOffsetsMs[i]) targetIdx = i
        }
        val localMs = (clamped - clipOffsetsMs.getOrElse(targetIdx) { 0L }).coerceAtLeast(0L)
        exoPlayer.seekTo(targetIdx, localMs)
        currentPosMs = clamped
    }

    val currentSec = currentPosMs / 1000f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SubCraftColors.BgOled)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. Sleek Single-Row Top Toolbar (guaranteed NEVER to wrap vertically!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(SubCraftColors.SurfaceDark)
                    .clickable {
                        exoPlayer.pause()
                        viewModel.closeProject()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Назад",
                    tint = SubCraftColors.TextPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (state.clips.size > 1) "${state.clips.size} кліпи" else state.clips.firstOrNull()?.displayName ?: "Shorts",
                    color = SubCraftColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${TextUtils.formatShortTime(totalDurationMs / 1000f)} • ${state.cues.size} фраз",
                    color = SubCraftColors.TextMuted,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }

            ToolbarIconBtn(
                icon = Icons.Rounded.CropPortrait,
                contentDescription = "Сітка Shorts",
                active = state.showSafeZone,
                onClick = { viewModel.toggleSafeZone() }
            )

            if (state.cues.isNotEmpty()) {
                ToolbarIconBtn(
                    icon = Icons.Rounded.Subtitles,
                    contentDescription = "Зберегти SRT",
                    active = false,
                    onClick = onSaveSrt
                )
            }

            // Crisp single-line Export Pill Button
            val exportEnabled = state.exportTask == null && state.sttTask == null
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        if (exportEnabled) SubCraftColors.AccentYellow
                        else SubCraftColors.SurfaceElevated
                    )
                    .clickable(enabled = exportEnabled) {
                        exoPlayer.pause()
                        onStartExport()
                    }
                    .padding(horizontal = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        Icons.Rounded.Download,
                        contentDescription = null,
                        tint = if (exportEnabled) SubCraftColors.AccentYellowDark else SubCraftColors.TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Експорт",
                        color = if (exportEnabled) SubCraftColors.AccentYellowDark else SubCraftColors.TextMuted,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // 2. Generous OLED Portrait Video Stage (54% height, 1:1 Canvas Overlay)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.54f)
                .background(SubCraftColors.BgOled)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(videoAspect)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, SubCraftColors.BorderSubtle, RoundedCornerShape(16.dp))
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragStart = { isDraggingY = true },
                            onDragEnd = { isDraggingY = false },
                            onDragCancel = { isDraggingY = false },
                            onVerticalDrag = { _, dragAmount ->
                                val h = size.height.coerceAtLeast(1)
                                val deltaPct = (dragAmount / h) * 100f
                                viewModel.updateStyle { cur ->
                                    cur.copy(yPercent = (cur.yPercent + deltaPct).coerceIn(12f, 92f))
                                }
                            }
                        )
                    }
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            player = exoPlayer
                        }
                    },
                    update = { view ->
                        if (view.player != exoPlayer) view.player = exoPlayer
                    }
                )

                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawIntoCanvas { canvas ->
                        SubtitleRenderer.drawFrame(
                            context = context,
                            canvas = canvas.nativeCanvas,
                            width = size.width.toInt(),
                            height = size.height.toInt(),
                            timeSec = currentSec,
                            cues = state.cues,
                            style = state.style,
                            lumaMap = state.lumaMap
                        )
                    }

                    if (state.showSafeZone) {
                        val danger = Color(0x40F43F5E)
                        drawRect(
                            color = danger,
                            topLeft = Offset(0f, size.height * 0.78f),
                            size = Size(size.width, size.height * 0.22f)
                        )
                        drawRect(
                            color = danger,
                            topLeft = Offset(size.width * 0.84f, size.height * 0.42f),
                            size = Size(size.width * 0.16f, size.height * 0.36f)
                        )
                        drawLine(
                            color = Color(0xCCFFD23F),
                            start = Offset(0f, size.height * 0.78f),
                            end = Offset(size.width, size.height * 0.78f),
                            strokeWidth = 2f
                        )
                    }
                }

                if (isDraggingY) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xD9090B10))
                            .border(1.dp, SubCraftColors.AccentYellow.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Висота Y: ${state.style.yPercent.toInt()}%",
                            color = SubCraftColors.AccentYellow,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (!isPlaying) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Color(0x8A000000))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = "Відтворити",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }

        // 3. Sleek CapCut-Style Slim Playback Scrubber
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(SubCraftColors.SurfaceDark)
                    .border(1.dp, SubCraftColors.BorderSubtle, CircleShape)
                    .clickable { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Пауза" else "Старт",
                    tint = SubCraftColors.AccentYellow,
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = TextUtils.formatShortTime(currentSec),
                color = SubCraftColors.TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )

            SlimStudioSlider(
                value = (currentPosMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f),
                onValueChange = { frac -> seekGlobal((frac * totalDurationMs).toLong()) },
                modifier = Modifier.weight(1f)
            )

            Text(
                text = TextUtils.formatShortTime(totalDurationMs / 1000f),
                color = SubCraftColors.TextMuted,
                fontSize = 11.sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }

        // 4. Elevated Matte Studio Bottom Sheet (Rounded top corners + segmented tabs)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.46f),
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            color = SubCraftColors.SheetBg,
            border = BorderStroke(1.dp, SubCraftColors.BorderSubtle)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Recessed Segmented Control
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SubCraftColors.BgOled)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val tabs = listOf(EditorTab.SUBTITLES, EditorTab.STYLE, EditorTab.CLIPS)
                    tabs.forEach { tab ->
                        val selected = selectedTab == tab
                        val label = if (tab == EditorTab.CLIPS) "${tab.title} (${state.clips.size})" else tab.title
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (selected) SubCraftColors.AccentYellow else Color.Transparent
                                )
                                .clickable { selectedTab = tab },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (selected) SubCraftColors.AccentYellowDark else SubCraftColors.TextSecondary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (selectedTab) {
                        EditorTab.SUBTITLES -> SubtitlesTabContent(
                            state = state,
                            currentSec = currentSec,
                            onGenerate = onStartStt,
                            onCancelStt = { viewModel.cancelProcessing() },
                            onDownloadModel = onDownloadModel,
                            onCancelModel = { viewModel.cancelModelDownload() },
                            onAutoKeywords = { viewModel.applyAutoKeywordsToAll() },
                            onChangeMaxWords = { viewModel.setMaxWordsPerCue(it) },
                            onAddCue = { viewModel.addCueAt(currentSec) },
                            onSeekTo = { seekGlobal((it * 1000f).toLong()) },
                            onEditCue = {
                                exoPlayer.pause()
                                editingCue = it
                            }
                        )
                        EditorTab.STYLE -> StyleTabContent(
                            state = state,
                            viewModel = viewModel
                        )
                        EditorTab.CLIPS -> ClipsTabContent(
                            state = state,
                            onAddMore = onAddMoreClips,
                            onMove = { idx, delta -> viewModel.moveClip(idx, delta) },
                            onRemove = { idx -> viewModel.removeClip(idx) }
                        )
                    }
                }
            }
        }
    }

    editingCue?.let { cue ->
        CueEditDialog(
            cue = cue,
            onDismiss = { editingCue = null },
            onSave = { newText, newStart, newEnd ->
                viewModel.updateCue(cue.id, newText, newStart, newEnd)
                editingCue = null
            },
            onDelete = {
                viewModel.deleteCue(cue.id)
                editingCue = null
            }
        )
    }

    // Background-Capable Export Progress Modal
    if (state.exportTask != null) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = SubCraftColors.SheetBg,
            title = { Text("Експорт Shorts MP4", color = SubCraftColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "${state.exportTask.phase} (${state.exportTask.detail})",
                        color = SubCraftColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    LinearProgressIndicator(
                        progress = { state.exportTask.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = SubCraftColors.AccentYellow,
                        trackColor = SubCraftColors.SurfaceElevated
                    )
                    Text(
                        "Працює у фоні (GPU) — можеш згорнути додаток, по завершенню прийде сповіщення.",
                        color = SubCraftColors.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.cancelProcessing() },
                    colors = ButtonDefaults.buttonColors(containerColor = SubCraftColors.AccentRed),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Зупинити", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Export Completed Modal
    state.lastExport?.let { saved ->
        AlertDialog(
            onDismissRequest = { viewModel.clearLastExport() },
            containerColor = SubCraftColors.SheetBg,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SubCraftColors.AccentGreen)
                    Text("Збережено в Галерею!", color = SubCraftColors.TextPrimary, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                val mb = saved.sizeBytes / (1024f * 1024f)
                Text(
                    "Файл: ${saved.displayName}\nПапка: Movies/SubCraft\nРозмір: ${String.format(Locale.US, "%.1f МБ", mb)}",
                    color = SubCraftColors.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { onShareExported(saved.galleryUri) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SubCraftColors.AccentYellow,
                        contentColor = SubCraftColors.AccentYellowDark
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("У TikTok / Reels", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.clearLastExport() }) {
                    Text("Готово", color = SubCraftColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun ToolbarIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (active) SubCraftColors.AccentYellow.copy(alpha = 0.16f)
                else SubCraftColors.SurfaceDark
            )
            .border(
                1.dp,
                if (active) SubCraftColors.AccentYellow.copy(alpha = 0.6f) else SubCraftColors.BorderSubtle,
                RoundedCornerShape(10.dp)
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (active) SubCraftColors.AccentYellow else SubCraftColors.TextSecondary,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Custom thin, responsive studio scrubber / slider (replaces chunky Material3 slider).
 */
@Composable
private fun SlimStudioSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    val clamped = value.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .height(26.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onValueChange((offset.x / widthPx).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    onValueChange((change.position.x / widthPx).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val trackH = 4.dp.toPx()
            val cy = size.height / 2f
            val r = trackH / 2f
            val thumbR = 6.5.dp.toPx()
            val usableW = (size.width - thumbR * 2f).coerceAtLeast(1f)
            val thumbX = thumbR + usableW * clamped

            // Inactive track
            drawRoundRect(
                color = Color(0xFF232939),
                topLeft = Offset(thumbR, cy - r),
                size = Size(usableW, trackH),
                cornerRadius = CornerRadius(r, r)
            )
            // Active track
            drawRoundRect(
                color = SubCraftColors.AccentYellow,
                topLeft = Offset(thumbR, cy - r),
                size = Size((thumbX - thumbR).coerceAtLeast(0f), trackH),
                cornerRadius = CornerRadius(r, r)
            )
            // Soft glow halo
            drawCircle(
                color = SubCraftColors.AccentYellow.copy(alpha = 0.24f),
                radius = thumbR * 1.65f,
                center = Offset(thumbX, cy)
            )
            // Crisp thumb
            drawCircle(
                color = SubCraftColors.AccentYellow,
                radius = thumbR,
                center = Offset(thumbX, cy)
            )
            drawCircle(
                color = Color(0xFF0A0C12),
                radius = thumbR * 0.35f,
                center = Offset(thumbX, cy)
            )
        }
    }
}

@Composable
private fun SubtitlesTabContent(
    state: SubCraftUiState,
    currentSec: Float,
    onGenerate: () -> Unit,
    onCancelStt: () -> Unit,
    onDownloadModel: () -> Unit,
    onCancelModel: () -> Unit,
    onAutoKeywords: () -> Unit,
    onChangeMaxWords: (Int) -> Unit,
    onAddCue: () -> Unit,
    onSeekTo: (Float) -> Unit,
    onEditCue: (SubtitleCue) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (state.modelTask != null) {
            TaskProgressCard(
                task = state.modelTask,
                subtitleHint = "Качає у фоні — можна згортати додаток",
                cancelLabel = "Пауза",
                onCancel = onCancelModel
            )
            return
        }

        if (state.sttTask != null) {
            TaskProgressCard(
                task = state.sttTask,
                subtitleHint = "Розпізнає у фоні — можна перемкнути додаток",
                cancelLabel = "Зупинити",
                onCancel = onCancelStt
            )
            return
        }

        if (state.cues.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    if (!state.modelReady) {
                        Text(
                            if (state.resumableMb > 0L) {
                                "Збережено ${state.resumableMb} МБ — продовжимо у фоні"
                            } else {
                                "Потрібна локальна модель Parakeet v3 (качає у фоні)"
                            },
                            color = SubCraftColors.TextSecondary,
                            fontSize = 13.sp
                        )
                        Button(
                            onClick = onDownloadModel,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SubCraftColors.AccentYellow,
                                contentColor = SubCraftColors.AccentYellowDark
                            )
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (state.resumableMb > 0L) "Продовжити завантаження" else "Завантажити Parakeet v3",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Button(
                            onClick = onGenerate,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SubCraftColors.AccentYellow,
                                contentColor = SubCraftColors.AccentYellowDark
                            )
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Згенерувати субтитри (Parakeet v3)", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        }
                        Text(
                            "Потягни субтитри пальцем по відео, щоб змінити висоту Y",
                            color = SubCraftColors.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            }
            return
        }

        // Quick Actions Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SmallChipButton("Перегенерувати", Icons.Rounded.AutoAwesome, onClick = onGenerate)
            SmallChipButton("Ключові", Icons.Rounded.Star, onClick = onAutoKeywords)
            SmallChipButton("+ Фраза", Icons.Rounded.Add, onClick = onAddCue)
            listOf(2, 3, 4).forEach { count ->
                val active = state.style.maxWordsPerCue == count
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (active) SubCraftColors.AccentYellow else SubCraftColors.SurfaceDark)
                        .border(1.dp, if (active) SubCraftColors.AccentYellow else SubCraftColors.BorderSubtle, RoundedCornerShape(9.dp))
                        .clickable { onChangeMaxWords(count) }
                        .padding(horizontal = 9.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "$count сл.",
                        color = if (active) SubCraftColors.AccentYellowDark else SubCraftColors.TextSecondary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Cues List
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            items(state.cues, key = { it.id }) { cue ->
                val isActive = currentSec in cue.startSec..cue.endSec
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSeekTo(cue.startSec) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isActive) SubCraftColors.SurfaceElevated else SubCraftColors.SurfaceDark,
                    border = BorderStroke(
                        1.dp,
                        if (isActive) SubCraftColors.AccentYellow.copy(alpha = 0.75f) else SubCraftColors.BorderSubtle
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (isActive) SubCraftColors.AccentYellow else Color.Transparent)
                        )
                        Text(
                            text = TextUtils.formatShortTime(cue.startSec),
                            color = if (isActive) SubCraftColors.AccentYellow else SubCraftColors.TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        Text(
                            text = cue.text,
                            color = SubCraftColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = { onEditCue(cue) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Edit,
                                contentDescription = "Редагувати",
                                tint = SubCraftColors.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StyleTabContent(
    state: SubCraftUiState,
    viewModel: SubCraftViewModel
) {
    val style = state.style
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        // 1. Visual Preset Cards (with miniature preview of each Shorts look!)
        SectionLabel("Стилі для Shorts")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StylePresets.all.forEach { preset ->
                VisualPresetCard(
                    preset = preset,
                    selected = state.activePresetId == preset.id,
                    onClick = { viewModel.applyPreset(preset) }
                )
            }
        }

        // 2. Animation Mode
        SectionLabel("Анімація")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AnimMode.entries.forEach { mode ->
                ChoicePill(
                    text = mode.shortUa,
                    selected = style.animMode == mode,
                    onClick = { viewModel.updateStyle { it.copy(animMode = mode) } }
                )
            }
        }

        // 3. Font Picker
        SectionLabel("Шрифт")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SubtitleFont.entries.forEach { font ->
                ChoicePill(
                    text = font.displayName,
                    selected = style.font == font,
                    onClick = { viewModel.updateStyle { it.copy(font = font) } }
                )
            }
        }

        // 4. Toggles & Adaptive Contrast
        SectionLabel("Вигляд і контраст фону")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ChoicePill("ВЕЛИКІ", style.uppercase) {
                viewModel.updateStyle { it.copy(uppercase = !it.uppercase) }
            }
            ChoicePill("Курсив", style.italic) {
                viewModel.updateStyle { it.copy(italic = !it.italic) }
            }
            ChoicePill("Тінь", style.shadowEnabled) {
                viewModel.updateStyle { it.copy(shadowEnabled = !it.shadowEnabled) }
            }
            AdaptiveContrast.entries.forEach { mode ->
                ChoicePill(
                    text = mode.labelUa,
                    selected = style.adaptiveContrast == mode,
                    onClick = { viewModel.updateStyle { it.copy(adaptiveContrast = mode) } }
                )
            }
        }

        // 5. Granular Color Palettes (like Mac SubCraft Studio!)
        if (style.animMode == AnimMode.PILL) {
            SectionLabel("Колір плашки")
            ColorSwatchRow(SWATCH_ACCENTS, style.pillColor) { c ->
                viewModel.updateStyle { it.copy(pillColor = c) }
            }
            SectionLabel("Текст усередині плашки")
            ColorSwatchRow(SWATCH_PILL_TEXT, style.pillTextColor) { c ->
                viewModel.updateStyle { it.copy(pillTextColor = c) }
            }
        }

        SectionLabel("Ключові слова (*слово*)")
        ColorSwatchRow(SWATCH_ACCENTS, style.keywordColor) { c ->
            viewModel.updateStyle { it.copy(keywordColor = c) }
        }

        SectionLabel("Основний текст")
        ColorSwatchRow(SWATCH_TEXT, style.textColor) { c ->
            viewModel.updateStyle { it.copy(textColor = c) }
        }

        SectionLabel("Колір обводки")
        ColorSwatchRow(SWATCH_OUTLINE, style.outlineColor) { c ->
            viewModel.updateStyle { it.copy(outlineColor = c) }
        }

        // 6. Geometry & Typography Sliders (slim studio style + Reset Geometry!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionLabel("Розмір і форма тексту")
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(SubCraftColors.SurfaceDark)
                    .clickable { viewModel.resetGeometry() }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = SubCraftColors.TextSecondary, modifier = Modifier.size(13.dp))
                Text("Скинути", color = SubCraftColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        StudioRangeSlider("Розмір шрифту", "${style.fontSizePxRef.toInt()} px", style.fontSizePxRef, 36f..110f) { v ->
            viewModel.updateStyle { it.copy(fontSizePxRef = v) }
        }
        StudioRangeSlider("Висота (Y)", "${style.yPercent.toInt()}%", style.yPercent, 12f..92f) { v ->
            viewModel.updateStyle { it.copy(yPercent = v) }
        }
        StudioRangeSlider("Ширина блоку", "${style.maxWidthPercent.toInt()}%", style.maxWidthPercent, 55f..95f) { v ->
            viewModel.updateStyle { it.copy(maxWidthPercent = v) }
        }
        StudioRangeSlider("Розтягнення вгору-вниз", "${style.scaleYPercent.toInt()}%", style.scaleYPercent, 80f..135f) { v ->
            viewModel.updateStyle { it.copy(scaleYPercent = v) }
        }
        StudioRangeSlider(
            "Інтервал літер",
            String.format(Locale.US, "%+.2f", style.letterSpacingEm),
            style.letterSpacingEm,
            -0.04f..0.14f
        ) { v ->
            viewModel.updateStyle { it.copy(letterSpacingEm = v) }
        }
        StudioRangeSlider("Обводка", "${style.outlineWidthRef.toInt()}", style.outlineWidthRef, 0f..14f) { v ->
            viewModel.updateStyle { it.copy(outlineWidthRef = v) }
        }
        StudioRangeSlider("Фон-коробка", "${(style.bgBoxOpacity * 100).toInt()}%", style.bgBoxOpacity, 0f..0.90f) { v ->
            viewModel.updateStyle { it.copy(bgBoxOpacity = v) }
        }

        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun VisualPresetCard(
    preset: StylePreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    val s = preset.style
    Surface(
        modifier = Modifier
            .width(116.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        color = if (selected) SubCraftColors.SurfaceElevated else SubCraftColors.SurfaceDark,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) SubCraftColors.AccentYellow else SubCraftColors.BorderSubtle
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Mini visual badge showing exact preset vibe
            val badgeBg = when {
                s.animMode == AnimMode.PILL -> Color(s.pillColor)
                s.bgBoxOpacity > 0.3f -> Color(0xCC090B10)
                else -> Color(0xFF0A0C12)
            }
            val badgeTextCol = when (s.animMode) {
                AnimMode.PILL -> Color(s.pillTextColor)
                AnimMode.POP_IN, AnimMode.WORD_COLOR -> Color(s.keywordColor)
                AnimMode.CLASSIC -> Color(s.textColor)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(badgeBg)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = preset.previewSample,
                    color = badgeTextCol,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    fontStyle = if (s.italic) FontStyle.Italic else FontStyle.Normal,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Text(
                text = preset.name,
                color = if (selected) SubCraftColors.AccentYellow else SubCraftColors.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ClipsTabContent(
    state: SubCraftUiState,
    onAddMore: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Порядок кліпів (${state.clips.size})",
                color = SubCraftColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
            OutlinedButton(
                onClick = onAddMore,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
                border = BorderStroke(1.dp, SubCraftColors.AccentYellow.copy(alpha = 0.7f))
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = SubCraftColors.AccentYellow, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Додати кліп", color = SubCraftColors.AccentYellow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(7.dp),
            contentPadding = PaddingValues(bottom = 10.dp)
        ) {
            items(state.clips.indices.toList()) { idx ->
                val clip = state.clips[idx]
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = SubCraftColors.SurfaceDark,
                    border = BorderStroke(1.dp, SubCraftColors.BorderSubtle)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${idx + 1}.",
                            color = SubCraftColors.AccentYellow,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = clip.displayName,
                                color = SubCraftColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${TextUtils.formatShortTime(clip.durationMs / 1000f)} • ${clip.displayWidth}×${clip.displayHeight}",
                                color = SubCraftColors.TextMuted,
                                fontSize = 11.sp
                            )
                        }
                        if (state.clips.size > 1) {
                            IconButton(
                                onClick = { onMove(idx, -1) },
                                enabled = idx > 0,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Вгору", tint = if (idx > 0) SubCraftColors.TextPrimary else SubCraftColors.Border, modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = { onMove(idx, +1) },
                                enabled = idx < state.clips.lastIndex,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Вниз", tint = if (idx < state.clips.lastIndex) SubCraftColors.TextPrimary else SubCraftColors.Border, modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = { onRemove(idx) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Видалити", tint = SubCraftColors.AccentRed, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CueEditDialog(
    cue: SubtitleCue,
    onDismiss: () -> Unit,
    onSave: (String, Float, Float) -> Unit,
    onDelete: () -> Unit
) {
    var text by remember(cue.id) { mutableStateOf(cue.text) }
    var startSec by remember(cue.id) { mutableFloatStateOf(cue.startSec) }
    var endSec by remember(cue.id) { mutableFloatStateOf(cue.endSec) }

    val tokens = TextUtils.parseWordTokens(text)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SubCraftColors.SheetBg,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Редагувати фразу", color = SubCraftColors.TextPrimary, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Видалити", tint = SubCraftColors.AccentRed)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Текст (*слово* = акцент)") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = SubCraftColors.TextPrimary,
                        unfocusedTextColor = SubCraftColors.TextPrimary,
                        focusedBorderColor = SubCraftColors.AccentYellow,
                        unfocusedBorderColor = SubCraftColors.Border
                    )
                )

                if (tokens.isNotEmpty()) {
                    Text(
                        "Натисни на слово, щоб виділити ключове:",
                        color = SubCraftColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tokens.forEachIndexed { idx, tok ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (tok.isKeyword) SubCraftColors.AccentYellow
                                        else SubCraftColors.SurfaceElevated
                                    )
                                    .clickable {
                                        text = TextUtils.toggleKeywordAt(text, idx)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = tok.text,
                                    color = if (tok.isKeyword) SubCraftColors.AccentYellowDark else SubCraftColors.TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TimingAdjuster("Початок", startSec) { v ->
                        startSec = v.coerceAtLeast(0f)
                        if (endSec <= startSec + 0.15f) endSec = startSec + 0.25f
                    }
                    TimingAdjuster("Кінець", endSec) { v ->
                        endSec = v.coerceAtLeast(startSec + 0.15f)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(text, startSec, endSec) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = SubCraftColors.AccentYellow,
                    contentColor = SubCraftColors.AccentYellowDark
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Зберегти", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Скасувати", color = SubCraftColors.TextSecondary)
            }
        }
    )
}

@Composable
private fun TimingAdjuster(label: String, valueSec: Float, onChange: (Float) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = SubCraftColors.TextMuted, fontSize = 11.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SmallNudgeBtn("-0.1") { onChange(valueSec - 0.1f) }
            Text(
                TextUtils.formatShortTime(valueSec),
                color = SubCraftColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            SmallNudgeBtn("+0.1") { onChange(valueSec + 0.1f) }
        }
    }
}

@Composable
private fun SmallNudgeBtn(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(SubCraftColors.SurfaceElevated)
            .clickable { onClick() }
            .padding(horizontal = 7.dp, vertical = 4.dp)
    ) {
        Text(label, color = SubCraftColors.AccentYellow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TaskProgressCard(
    task: TaskProgress,
    subtitleHint: String,
    cancelLabel: String,
    onCancel: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SubCraftColors.SurfaceDark,
        border = BorderStroke(1.dp, SubCraftColors.AccentYellow.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(task.phase, color = SubCraftColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(task.detail, color = SubCraftColors.AccentYellow, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            LinearProgressIndicator(
                progress = { task.progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = SubCraftColors.AccentYellow,
                trackColor = SubCraftColors.SurfaceElevated
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    subtitleHint,
                    color = SubCraftColors.TextMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onCancel,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, tint = SubCraftColors.AccentRed, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(cancelLabel, color = SubCraftColors.AccentRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun SmallChipButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(SubCraftColors.SurfaceDark)
            .border(1.dp, SubCraftColors.BorderSubtle, RoundedCornerShape(9.dp))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = SubCraftColors.AccentYellow, modifier = Modifier.size(13.dp))
        Text(text, color = SubCraftColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun ChoicePill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) SubCraftColors.AccentYellow else SubCraftColors.SurfaceDark)
            .border(1.dp, if (selected) SubCraftColors.AccentYellow else SubCraftColors.BorderSubtle, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = text,
            color = if (selected) SubCraftColors.AccentYellowDark else SubCraftColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ColorSwatchRow(colors: List<Int>, selectedColor: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        colors.forEach { argb ->
            val selected = selectedColor == argb
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) SubCraftColors.AccentYellow else SubCraftColors.Border,
                        shape = CircleShape
                    )
                    .clickable { onSelect(argb) }
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = SubCraftColors.TextSecondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.2.sp
    )
}

@Composable
private fun StudioRangeSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    val span = (range.endInclusive - range.start).coerceAtLeast(0.0001f)
    val norm = ((value - range.start) / span).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = SubCraftColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(valueText, color = SubCraftColors.AccentYellow, fontSize = 12.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
        }
        SlimStudioSlider(
            value = norm,
            onValueChange = { f -> onChange(range.start + f * span) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
