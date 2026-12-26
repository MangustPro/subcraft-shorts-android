package com.mangustpro.subcraft.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mangustpro.subcraft.BuildConfig

@Composable
fun HomeScreen(
    state: SubCraftUiState,
    onPickSingleVideo: () -> Unit,
    onPickMultipleVideos: () -> Unit,
    onDownloadModel: () -> Unit,
    onCancelModelDownload: () -> Unit,
    onDeleteModel: () -> Unit,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
    onCancelUpdate: () -> Unit,
    onDismissUpdate: () -> Unit
) {
    var showSettings by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SubCraftColors.BgOled)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Minimalist Flagship Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(SubCraftColors.AccentYellow, Color(0xFFF59E0B))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "SC",
                        color = SubCraftColors.AccentYellowDark,
                        fontWeight = FontWeight.Black,
                        fontSize = 17.sp,
                        letterSpacing = (-0.5).sp
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "SubCraft",
                            color = SubCraftColors.TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.4).sp
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(SubCraftColors.AccentYellow.copy(alpha = 0.16f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "SHORTS",
                                color = SubCraftColors.AccentYellow,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.6.sp
                            )
                        }
                    }
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} • Локальна студія",
                        color = SubCraftColors.TextMuted,
                        fontSize = 12.sp
                    )
                }
            }

            IconButton(
                onClick = { showSettings = true },
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(SubCraftColors.SurfaceDark)
                    .border(1.dp, SubCraftColors.BorderSubtle, CircleShape)
            ) {
                Icon(
                    Icons.Rounded.Settings,
                    contentDescription = "Налаштування",
                    tint = SubCraftColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // GitHub Auto-Update Banner
        if (state.updateInfo != null || state.updateTask != null) {
            UpdateBannerCard(
                state = state,
                onInstall = onInstallUpdate,
                onCancel = onCancelUpdate,
                onDismiss = onDismissUpdate
            )
        }

        // Hero Studio Action: Single Shorts Video
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .clickable { onPickSingleVideo() },
            shape = RoundedCornerShape(24.dp),
            color = SubCraftColors.SheetBg,
            border = BorderStroke(1.dp, SubCraftColors.AccentYellow.copy(alpha = 0.32f))
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                SubCraftColors.AccentYellow.copy(alpha = 0.10f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(SubCraftColors.AccentYellow),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.MovieCreation,
                            contentDescription = null,
                            tint = SubCraftColors.AccentYellowDark,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Новий проєкт",
                            color = SubCraftColors.TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp
                        )
                        Text(
                            text = "Вертикальні Shorts • TikTok • Reels",
                            color = SubCraftColors.TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                }

                Text(
                    text = "Розпізнавання української мови локально на пристрої, 1:1 Veed-плашки, авто-ключові слова та фоновий GPU рендер.",
                    color = SubCraftColors.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )

                Button(
                    onClick = onPickSingleVideo,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SubCraftColors.AccentYellow,
                        contentColor = SubCraftColors.AccentYellowDark
                    )
                ) {
                    Text(
                        "Обрати відео з Галереї",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Secondary Action: Merge Multiple Clips
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable { onPickMultipleVideos() },
            shape = RoundedCornerShape(18.dp),
            color = SubCraftColors.SheetBg,
            border = BorderStroke(1.dp, SubCraftColors.BorderSubtle)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SubCraftColors.AccentCoral.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Layers,
                        contentDescription = null,
                        tint = SubCraftColors.AccentCoral,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Склеїти кілька відео",
                        color = SubCraftColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "2+ кліпи підряд зі спільними субтитрами",
                        color = SubCraftColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Local Parakeet v3 AI Model Card
        ParakeetModelCard(
            state = state,
            onDownload = onDownloadModel,
            onCancel = onCancelModelDownload
        )

        // Compact Status Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FeaturePill("100% офлайн", Modifier.weight(1f))
            FeaturePill("Фонова робота", Modifier.weight(1f))
            FeaturePill("6 стилів Shorts", Modifier.weight(1f))
        }
    }

    if (showSettings) {
        SettingsDialog(
            state = state,
            onDismiss = { showSettings = false },
            onCheckUpdates = onCheckUpdates,
            onDownloadModel = onDownloadModel,
            onDeleteModel = onDeleteModel
        )
    }
}

@Composable
private fun ParakeetModelCard(
    state: SubCraftUiState,
    onDownload: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = SubCraftColors.SheetBg,
        border = BorderStroke(
            1.dp,
            if (state.modelReady) SubCraftColors.AccentGreen.copy(alpha = 0.30f)
            else SubCraftColors.BorderSubtle
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (state.modelReady) SubCraftColors.AccentGreen.copy(alpha = 0.14f)
                            else SubCraftColors.AccentYellow.copy(alpha = 0.14f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.modelReady) Icons.Rounded.CheckCircle else Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = if (state.modelReady) SubCraftColors.AccentGreen else SubCraftColors.AccentYellow,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.modelReady) "Parakeet v3 готовий" else "AI-модель Parakeet v3",
                        color = SubCraftColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = if (state.modelReady) {
                            "Локально • ${state.modelSizeMb} МБ • Без підписок"
                        } else if (state.resumableMb > 0L) {
                            "Збережено ${state.resumableMb} МБ — можна продовжити"
                        } else {
                            "6 потоків • працює у фоні • 1 раз (~640 МБ)"
                        },
                        color = SubCraftColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            if (state.modelTask != null) {
                LinearProgressIndicator(
                    progress = { state.modelTask.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = SubCraftColors.AccentYellow,
                    trackColor = SubCraftColors.SurfaceElevated
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${state.modelTask.phase} (${(state.modelTask.progress * 100).toInt()}%)",
                            color = SubCraftColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${state.modelTask.detail} • Качає у фоні",
                            color = SubCraftColors.TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = onCancel,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Stop,
                            contentDescription = null,
                            tint = SubCraftColors.AccentRed,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text("Пауза", color = SubCraftColors.AccentRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            } else if (!state.modelReady) {
                Button(
                    onClick = onDownload,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SubCraftColors.SurfaceElevated,
                        contentColor = SubCraftColors.AccentYellow
                    )
                ) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (state.resumableMb > 0L) {
                            "Продовжити (є ${state.resumableMb} МБ)"
                        } else {
                            "Завантажити Parakeet v3"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateBannerCard(
    state: SubCraftUiState,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val info = state.updateInfo
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = SubCraftColors.AccentGreen.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, SubCraftColors.AccentGreen.copy(alpha = 0.40f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = SubCraftColors.AccentGreen
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Доступне оновлення v${info?.versionName ?: ""}",
                        color = SubCraftColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    if (!info?.releaseNotes.isNullOrBlank()) {
                        Text(
                            text = info!!.releaseNotes.lines().first().take(90),
                            color = SubCraftColors.TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (state.updateTask != null) {
                LinearProgressIndicator(
                    progress = { state.updateTask.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = SubCraftColors.AccentGreen,
                    trackColor = SubCraftColors.SurfaceElevated
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(state.updateTask.detail, color = SubCraftColors.TextSecondary, fontSize = 12.sp)
                    TextButton(onClick = onCancel) {
                        Text("Зупинити", color = SubCraftColors.AccentRed, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onInstall,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SubCraftColors.AccentGreen,
                            contentColor = Color(0xFF06130A)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            if (state.pendingInstallApkPath != null) "Встановити APK" else "Оновити зараз",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Пізніше", color = SubCraftColors.TextSecondary, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturePill(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(SubCraftColors.SheetBg)
            .border(1.dp, SubCraftColors.BorderSubtle, RoundedCornerShape(12.dp))
            .padding(vertical = 9.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = SubCraftColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingsDialog(
    state: SubCraftUiState,
    onDismiss: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadModel: () -> Unit,
    onDeleteModel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SubCraftColors.SheetBg,
        titleContentColor = SubCraftColors.TextPrimary,
        textContentColor = SubCraftColors.TextSecondary,
        title = { Text("Налаштування SubCraft", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Версія: v${BuildConfig.VERSION_NAME}\nОновлення: ${BuildConfig.GITHUB_REPO}",
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )

                Button(
                    onClick = onCheckUpdates,
                    enabled = !state.updateChecking,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SubCraftColors.SurfaceElevated,
                        contentColor = SubCraftColors.TextPrimary
                    )
                ) {
                    if (state.updateChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = SubCraftColors.AccentYellow
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Перевірка GitHub…")
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Перевірити оновлення на GitHub")
                    }
                }

                if (state.modelReady) {
                    OutlinedButton(
                        onClick = {
                            onDeleteModel()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SubCraftColors.AccentRed.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = SubCraftColors.AccentRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Видалити Parakeet (${state.modelSizeMb} МБ)",
                            color = SubCraftColors.AccentRed
                        )
                    }
                } else {
                    Button(
                        onClick = {
                            onDownloadModel()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SubCraftColors.AccentYellow,
                            contentColor = SubCraftColors.AccentYellowDark
                        )
                    ) {
                        Text("Завантажити Parakeet v3", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрити", color = SubCraftColors.AccentYellow)
            }
        }
    )
}
