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
            .background(SubCraftColors.BgDark)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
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
                        fontSize = 18.sp
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "SubCraft Shorts",
                        color = SubCraftColors.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Локальні субтитри • v${BuildConfig.VERSION_NAME}",
                        color = SubCraftColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            IconButton(
                onClick = { showSettings = true },
                modifier = Modifier
                    .clip(CircleShape)
                    .background(SubCraftColors.SurfaceElevated)
            ) {
                Icon(
                    Icons.Rounded.Settings,
                    contentDescription = "Налаштування",
                    tint = SubCraftColors.TextPrimary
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

        // Primary CTA Card: Single Video
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .clickable { onPickSingleVideo() },
            shape = RoundedCornerShape(22.dp),
            color = SubCraftColors.SurfaceCard,
            border = BorderStroke(1.dp, SubCraftColors.AccentYellow.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                SubCraftColors.AccentYellow.copy(alpha = 0.14f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(SubCraftColors.AccentYellow),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.MovieCreation,
                        contentDescription = null,
                        tint = SubCraftColors.AccentYellowDark,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text(
                    text = "Обрати Shorts відео",
                    color = SubCraftColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Відкрий вертикальне відео з Галереї, згенеруй українські субтитри локально та збережи готовий ролик у 1080p.",
                    color = SubCraftColors.TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
                Spacer(Modifier.height(2.dp))
                Button(
                    onClick = onPickSingleVideo,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SubCraftColors.AccentYellow,
                        contentColor = SubCraftColors.AccentYellowDark
                    )
                ) {
                    Text("Вибрати відео з Галереї", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }

        // Secondary CTA Card: Merge Multiple Clips
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable { onPickMultipleVideos() },
            shape = RoundedCornerShape(18.dp),
            color = SubCraftColors.SurfaceDark,
            border = BorderStroke(1.dp, SubCraftColors.Border)
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(SubCraftColors.SurfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Layers,
                        contentDescription = null,
                        tint = SubCraftColors.AccentCoral,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Склеїти кілька відео",
                        color = SubCraftColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Обери 2+ фрагменти по черзі — склеїмо і накладемо спільні субтитри",
                        color = SubCraftColors.TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        // Local Parakeet v3 AI Model Status Card
        ParakeetModelCard(
            state = state,
            onDownload = onDownloadModel,
            onCancel = onCancelModelDownload
        )

        // Lightweight Feature Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FeaturePill("100% офлайн", Modifier.weight(1f))
            FeaturePill("Parakeet v3", Modifier.weight(1f))
            FeaturePill("1:1 Veed плашки", Modifier.weight(1f))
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
        color = SubCraftColors.SurfaceDark,
        border = BorderStroke(
            1.dp,
            if (state.modelReady) SubCraftColors.AccentGreen.copy(alpha = 0.35f)
            else SubCraftColors.Border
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
                Icon(
                    imageVector = if (state.modelReady) Icons.Rounded.CheckCircle else Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = if (state.modelReady) SubCraftColors.AccentGreen else SubCraftColors.AccentYellow,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.modelReady) "Parakeet v3 готовий (офлайн)" else "Потрібна AI-модель Parakeet v3",
                        color = SubCraftColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = if (state.modelReady) {
                            "Локально на пристрої • ${state.modelSizeMb} МБ • Без підписок і інтернету"
                        } else if (state.resumableMb > 0L) {
                            "Збережено ${state.resumableMb} МБ — можна продовжити з того самого місця."
                        } else {
                            "Завантажується 1 раз у 6 потоків (~640 МБ) прямо у фоні — можна згортати додаток."
                        },
                        color = SubCraftColors.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }

            if (state.modelTask != null) {
                LinearProgressIndicator(
                    progress = { state.modelTask.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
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
                            fontSize = 12.sp
                        )
                        Text(
                            text = "${state.modelTask.detail} • Качає у фоні",
                            color = SubCraftColors.TextSecondary,
                            fontSize = 11.sp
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
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Пауза", color = SubCraftColors.AccentRed, fontWeight = FontWeight.Bold)
                    }
                }
            } else if (!state.modelReady) {
                Button(
                    onClick = onDownload,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SubCraftColors.SurfaceElevated,
                        contentColor = SubCraftColors.AccentYellow
                    )
                ) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (state.resumableMb > 0L) {
                            "Продовжити завантаження (є ${state.resumableMb} МБ)"
                        } else {
                            "Завантажити Parakeet v3 (6 потоків)"
                        },
                        fontWeight = FontWeight.Bold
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
        color = SubCraftColors.AccentGreen.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, SubCraftColors.AccentGreen.copy(alpha = 0.45f))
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
                        fontSize = 15.sp
                    )
                    if (!info?.releaseNotes.isNullOrBlank()) {
                        Text(
                            text = info!!.releaseNotes.lines().first().take(90),
                            color = SubCraftColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            if (state.updateTask != null) {
                LinearProgressIndicator(
                    progress = { state.updateTask.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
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
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            if (state.pendingInstallApkPath != null) "Встановити APK" else "Оновити зараз",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Пізніше", color = SubCraftColors.TextSecondary)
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
            .background(SubCraftColors.SurfaceDark)
            .border(1.dp, SubCraftColors.Border, RoundedCornerShape(12.dp))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = SubCraftColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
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
        containerColor = SubCraftColors.SurfaceDark,
        titleContentColor = SubCraftColors.TextPrimary,
        textContentColor = SubCraftColors.TextSecondary,
        title = { Text("Налаштування SubCraft", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    "Версія: v${BuildConfig.VERSION_NAME}\nРепозиторій оновлень: ${BuildConfig.GITHUB_REPO}",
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
                            "Видалити модель Parakeet (${state.modelSizeMb} МБ)",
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
