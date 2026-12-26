package com.mangustpro.subcraft.ui

import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.mangustpro.subcraft.model.AdaptiveContrast
import com.mangustpro.subcraft.model.AnimMode
import com.mangustpro.subcraft.model.StylePresets
import com.mangustpro.subcraft.model.SubtitleCue
import com.mangustpro.subcraft.model.SubtitleFont
import com.mangustpro.subcraft.render.SubtitleRenderer
import com.mangustpro.subcraft.stt.TextUtils

private enum class EditorTab(val title: String) {
    SUBTITLES("Субтитри"),
    STYLE("Стиль"),
    CLIPS("Кліпи")
}

private val SWATCH_ACCENTS = listOf(
    0xFFFFD23F.toInt(), // MangustPro Yellow
    0xFFF97362.toInt(), // Veed Coral
    0xFF22C55E.toInt(), // Neon Green
    0xFF3B82F6.toInt(), // Vivid Blue
    0xFFA855F7.toInt(), // Violet
    0xFFEC4899.toInt(), // Pink
    0xFFFFFFFF.toInt(), // White
    0xFF0A0C12.toInt()  // Black
)

@OptIn(UnstableApi::class)
@Composable
fun EditorScreen(
    state: SubCraftUiState,
    viewModel: SubCraftViewModel,
    onDownloadModel: () -> Unit,
    onAddMoreClips: () -> Unit,
    onSaveSrt: () -> Unit,
    onShareExported: (Uri) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(EditorTab.SUBTITLES) }
    var editingCue by remember { mutableStateOf<SubtitleCue?>(null) }
    var isDraggingY by remember { mutableStateOf(false) }

    // Precompute cumulative start offsets for multi-clip seamless playback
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

    // First clip's portrait aspect ratio (default 9:16 for Shorts)
    val videoAspect = remember(state.clips) {
        val first = state.clips.firstOrNull()
        val w = first?.displayWidth?.takeIf { it > 0 } ?: 1080
        val h = first?.displayHeight?.takeIf { it > 0 } ?: 1920
        (w.toFloat() / h.toFloat()).coerceIn(0.45f, 1.8f)
    }

    // ExoPlayer instance bound to this editor session
    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
        }
    }

    var isPlaying by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(0L) }

    // Sync playlist whenever clip list changes
    LaunchedEffect(state.clips) {
        val items = state.clips.map { MediaItem.fromUri(Uri.parse(it.uriString)) }
        exoPlayer.setMediaItems(items)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = false
        currentPosMs = 0L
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

    // 60fps position ticker while playing so Canvas subtitles animate smoothly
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
                // While paused, wait until user seeks or resumes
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
            .background(SubCraftColors.BgDark)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. Compact Top Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    exoPlayer.pause()
                    viewModel.closeProject()
                }) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Назад",
                        tint = SubCraftColors.TextPrimary
                    )
                }
                Column {
                    Text(
                        text = if (state.clips.size > 1) "${state.clips.size} кліпи (склейка)" else state.clips.firstOrNull()?.displayName ?: "Shorts",
                        color = SubCraftColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(128.dp)
                    )
                    Text(
                        text = "${TextUtils.formatShortTime(totalDurationMs / 1000f)} • ${state.cues.size} фраз",
                        color = SubCraftColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = { viewModel.toggleSafeZone() }) {
                    Icon(
                        Icons.Rounded.CropPortrait,
                        contentDescription = "Сітка Shorts",
                        tint = if (state.showSafeZone) SubCraftColors.AccentYellow else SubCraftColors.TextSecondary
                    )
                }
                if (state.cues.isNotEmpty()) {
                    IconButton(onClick = onSaveSrt) {
                        Icon(
                            Icons.Rounded.Subtitles,
                            contentDescription = "Зберегти SRT",
                            tint = SubCraftColors.TextSecondary
                        )
                    }
                }
                Button(
                    onClick = {
                        exoPlayer.pause()
                        viewModel.exportVideo()
                    },
                    enabled = state.exportTask == null && state.sttTask == null,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SubCraftColors.AccentYellow,
                        contentColor = SubCraftColors.AccentYellowDark
                    )
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Експорт", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                }
            }
        }

        // 2. Portrait Video Preview Stage (1:1 Canvas Overlay + Drag Y + Safe Zone)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.50f)
                .background(Color(0xFF05060A))
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(videoAspect)
                    .clip(RoundedCornerShape(14.dp))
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

                // Exact 1:1 SubtitleRenderer Canvas overlay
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

                    // Optional Shorts / TikTok Safe-Zone Guide
                    if (state.showSafeZone) {
                        val danger = Color(0x44F43F5E)
                        // Bottom caption/UI danger zone (~22%)
                        drawRect(
                            color = danger,
                            topLeft = Offset(0f, size.height * 0.78f),
                            size = Size(size.width, size.height * 0.22f)
                        )
                        // Right side icons danger zone (~16% width, middle-bottom)
                        drawRect(
                            color = danger,
                            topLeft = Offset(size.width * 0.84f, size.height * 0.42f),
                            size = Size(size.width * 0.16f, size.height * 0.36f)
                        )
                        // Safe line indicator at 78%
                        drawLine(
                            color = Color(0xCCFFD23F),
                            start = Offset(0f, size.height * 0.78f),
                            end = Offset(size.width, size.height * 0.78f),
                            strokeWidth = 2f
                        )
                    }
                }

                // Live Y-position badge while dragging subtitle vertically
                if (isDraggingY) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xCC090B10))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Висота Y: ${state.style.yPercent.toInt()}%",
                            color = SubCraftColors.AccentYellow,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Subtle Play icon overlay when paused
                if (!isPlaying) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0x88000000)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = "Відтворити",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }
        }

        // 3. Playback Scrubber Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SubCraftColors.SurfaceDark)
                .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Пауза" else "Старт",
                    tint = SubCraftColors.AccentYellow
                )
            }
            Text(
                text = TextUtils.formatShortTime(currentSec),
                color = SubCraftColors.TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Slider(
                value = currentPosMs.toFloat(),
                onValueChange = { seekGlobal(it.toLong()) },
                valueRange = 0f..totalDurationMs.toFloat(),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                colors = SliderDefaults.colors(
                    thumbColor = SubCraftColors.AccentYellow,
                    activeTrackColor = SubCraftColors.AccentYellow,
                    inactiveTrackColor = SubCraftColors.Border
                )
            )
            Text(
                text = TextUtils.formatShortTime(totalDurationMs / 1000f),
                color = SubCraftColors.TextSecondary,
                fontSize = 11.sp
            )
        }

        // 4. Bottom Tab Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SubCraftColors.SurfaceDark)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val tabs = listOf(EditorTab.SUBTITLES, EditorTab.STYLE, EditorTab.CLIPS)
            tabs.forEach { tab ->
                val selected = selectedTab == tab
                val label = if (tab == EditorTab.CLIPS) "${tab.title} (${state.clips.size})" else tab.title
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) SubCraftColors.AccentYellow else SubCraftColors.SurfaceElevated)
                        .clickable { selectedTab = tab }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) SubCraftColors.AccentYellowDark else SubCraftColors.TextSecondary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }

        // 5. Tab Content Area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.50f)
                .background(SubCraftColors.BgDark)
        ) {
            when (selectedTab) {
                EditorTab.SUBTITLES -> SubtitlesTabContent(
                    state = state,
                    currentSec = currentSec,
                    onGenerate = { viewModel.generateSubtitles() },
                    onCancelStt = { viewModel.cancelStt() },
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

    // Cue Editor Dialog (text + tap word chips for *keywords* + timing)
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

    // Export Progress Modal
    if (state.exportTask != null) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = SubCraftColors.SurfaceDark,
            title = { Text("Експорт Shorts MP4", color = SubCraftColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "${state.exportTask.phase} (${state.exportTask.detail})",
                        color = SubCraftColors.TextSecondary,
                        fontSize = 14.sp
                    )
                    LinearProgressIndicator(
                        progress = { state.exportTask.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp)),
                        color = SubCraftColors.AccentYellow,
                        trackColor = SubCraftColors.SurfaceElevated
                    )
                    Text(
                        "Апаратний рендер GPU • SubCraft зберігає напряму в Галерею",
                        color = SubCraftColors.TextMuted,
                        fontSize = 12.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.cancelExport() },
                    colors = ButtonDefaults.buttonColors(containerColor = SubCraftColors.AccentRed)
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
            containerColor = SubCraftColors.SurfaceDark,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SubCraftColors.AccentGreen)
                    Text("Збережено в Галерею!", color = SubCraftColors.TextPrimary, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                val mb = saved.sizeBytes / (1024f * 1024f)
                Text(
                    "Файл: ${saved.displayName}\nПапка: Movies/SubCraft\nРозмір: ${String.format("%.1f МБ", mb)}",
                    color = SubCraftColors.TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { onShareExported(saved.galleryUri) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SubCraftColors.AccentYellow,
                        contentColor = SubCraftColors.AccentYellowDark
                    )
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
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Active Model Download Progress
        if (state.modelTask != null) {
            TaskProgressCard(
                task = state.modelTask,
                onCancel = onCancelModel
            )
            return
        }

        // Active STT Progress
        if (state.sttTask != null) {
            TaskProgressCard(
                task = state.sttTask,
                onCancel = onCancelStt
            )
            return
        }

        // Empty state: One-tap generate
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
                                "Збережено ${state.resumableMb} МБ — можна продовжити у фоні"
                            } else {
                                "Завантаж локальну модель Parakeet v3 (6 потоків, працює у фоні)"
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
                            Text("Завантажити Parakeet v3", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = onGenerate,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(15.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SubCraftColors.AccentYellow,
                                contentColor = SubCraftColors.AccentYellowDark
                            )
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Згенерувати субтитри (Parakeet v3)", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        }
                        Text(
                            "Порада: перетягуй текст пальцем вгору/вниз прямо на відео",
                            color = SubCraftColors.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            }
            return
        }

        // Quick Actions Strip when cues exist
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
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) SubCraftColors.AccentYellow else SubCraftColors.SurfaceElevated)
                        .clickable { onChangeMaxWords(count) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "$count сл.",
                        color = if (active) SubCraftColors.AccentYellowDark else SubCraftColors.TextSecondary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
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
                        if (isActive) SubCraftColors.AccentYellow else SubCraftColors.Border
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = TextUtils.formatShortTime(cue.startSec),
                            color = if (isActive) SubCraftColors.AccentYellow else SubCraftColors.TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = cue.text,
                            color = SubCraftColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = { onEditCue(cue) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Edit,
                                contentDescription = "Редагувати",
                                tint = SubCraftColors.TextSecondary,
                                modifier = Modifier.size(17.dp)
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
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Shorts Presets
        SectionLabel("Готові пресети для Shorts")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StylePresets.all.forEach { preset ->
                val active = state.activePresetId == preset.id
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { viewModel.applyPreset(preset) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) Color(preset.badgeColor).copy(alpha = 0.2f) else SubCraftColors.SurfaceDark,
                    border = BorderStroke(
                        1.5.dp,
                        if (active) Color(preset.badgeColor) else SubCraftColors.Border
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(Color(preset.badgeColor))
                        )
                        Text(
                            text = preset.name,
                            color = SubCraftColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        // 2. Animation Mode
        SectionLabel("Режим анімації")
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

        // 3. Font Picker (5 lightweight Cyrillic Shorts fonts)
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

        // 4. Quick Toggles + Adaptive Contrast
        SectionLabel("Вигляд та контраст")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ChoicePill(
                text = "ВЕЛИКІ",
                selected = style.uppercase,
                onClick = { viewModel.updateStyle { it.copy(uppercase = !it.uppercase) } }
            )
            ChoicePill(
                text = "Курсив",
                selected = style.italic,
                onClick = { viewModel.updateStyle { it.copy(italic = !it.italic) } }
            )
            ChoicePill(
                text = "Тінь",
                selected = style.shadowEnabled,
                onClick = { viewModel.updateStyle { it.copy(shadowEnabled = !it.shadowEnabled) } }
            )
            AdaptiveContrast.entries.forEach { mode ->
                ChoicePill(
                    text = "Фон: ${mode.labelUa}",
                    selected = style.adaptiveContrast == mode,
                    onClick = { viewModel.updateStyle { it.copy(adaptiveContrast = mode) } }
                )
            }
        }

        // 5. Color Swatches
        SectionLabel("Колір плашки / ключових слів")
        ColorSwatchRow(
            selectedColor = style.pillColor,
            onSelect = { color ->
                // Auto pick readable text inside pill
                val isBright = color == 0xFFFFD23F.toInt() || color == 0xFFFFFFFF.toInt() || color == 0xFF22C55E.toInt()
                viewModel.updateStyle {
                    it.copy(
                        pillColor = color,
                        keywordColor = color,
                        pillTextColor = if (isBright) 0xFF0A0C12.toInt() else 0xFFFFFFFF.toInt()
                    )
                }
            }
        )

        SectionLabel("Колір основного тексту")
        ColorSwatchRow(
            selectedColor = style.textColor,
            onSelect = { color -> viewModel.updateStyle { it.copy(textColor = color) } }
        )

        // 6. Sliders
        LabeledSlider(
            label = "Розмір шрифту",
            valueText = "${style.fontSizePxRef.toInt()} px",
            value = style.fontSizePxRef,
            range = 36f..110f,
            onChange = { v -> viewModel.updateStyle { it.copy(fontSizePxRef = v) } }
        )
        LabeledSlider(
            label = "Позиція по висоті (Y)",
            valueText = "${style.yPercent.toInt()}%",
            value = style.yPercent,
            range = 12f..92f,
            onChange = { v -> viewModel.updateStyle { it.copy(yPercent = v) } }
        )
        LabeledSlider(
            label = "Максимальна ширина",
            valueText = "${style.maxWidthPercent.toInt()}%",
            value = style.maxWidthPercent,
            range = 55f..95f,
            onChange = { v -> viewModel.updateStyle { it.copy(maxWidthPercent = v) } }
        )
        LabeledSlider(
            label = "Товщина обводки",
            valueText = "${style.outlineWidthRef.toInt()}",
            value = style.outlineWidthRef,
            range = 0f..14f,
            onChange = { v -> viewModel.updateStyle { it.copy(outlineWidthRef = v) } }
        )

        Spacer(Modifier.height(12.dp))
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
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Порядок відео (${state.clips.size})",
                color = SubCraftColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            OutlinedButton(
                onClick = onAddMore,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                border = BorderStroke(1.dp, SubCraftColors.AccentYellow)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = SubCraftColors.AccentYellow, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Додати кліп", color = SubCraftColors.AccentYellow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.clips.indices.toList()) { idx ->
                val clip = state.clips[idx]
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = SubCraftColors.SurfaceDark,
                    border = BorderStroke(1.dp, SubCraftColors.Border)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${idx + 1}.",
                            color = SubCraftColors.AccentYellow,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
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
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Вгору", tint = if (idx > 0) SubCraftColors.TextPrimary else SubCraftColors.Border, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { onMove(idx, +1) },
                                enabled = idx < state.clips.lastIndex,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Вниз", tint = if (idx < state.clips.lastIndex) SubCraftColors.TextPrimary else SubCraftColors.Border, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { onRemove(idx) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Видалити", tint = SubCraftColors.AccentRed, modifier = Modifier.size(18.dp))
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
        containerColor = SubCraftColors.SurfaceDark,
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

                // Timing nudges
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
                )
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
                fontWeight = FontWeight.Bold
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
private fun TaskProgressCard(task: TaskProgress, onCancel: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SubCraftColors.SurfaceDark,
        border = BorderStroke(1.dp, SubCraftColors.AccentYellow.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(task.phase, color = SubCraftColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(task.detail, color = SubCraftColors.AccentYellow, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            LinearProgressIndicator(
                progress = { task.progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(RoundedCornerShape(5.dp)),
                color = SubCraftColors.AccentYellow,
                trackColor = SubCraftColors.SurfaceElevated
            )
            Button(
                onClick = onCancel,
                modifier = Modifier.align(Alignment.End),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SubCraftColors.AccentRed)
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Зупинити", fontWeight = FontWeight.Bold)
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
            .clip(RoundedCornerShape(10.dp))
            .background(SubCraftColors.SurfaceElevated)
            .border(1.dp, SubCraftColors.Border, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = SubCraftColors.AccentYellow, modifier = Modifier.size(14.dp))
        Text(text, color = SubCraftColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ChoicePill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) SubCraftColors.AccentYellow else SubCraftColors.SurfaceDark)
            .border(1.dp, if (selected) SubCraftColors.AccentYellow else SubCraftColors.Border, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            color = if (selected) SubCraftColors.AccentYellowDark else SubCraftColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ColorSwatchRow(selectedColor: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SWATCH_ACCENTS.forEach { argb ->
            val selected = selectedColor == argb
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) Color.White else SubCraftColors.Border,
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
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = SubCraftColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(valueText, color = SubCraftColors.AccentYellow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = SubCraftColors.AccentYellow,
                activeTrackColor = SubCraftColors.AccentYellow,
                inactiveTrackColor = SubCraftColors.Border
            )
        )
    }
}
