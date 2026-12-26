package com.mangustpro.subcraft

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mangustpro.subcraft.ui.EditorScreen
import com.mangustpro.subcraft.ui.HomeScreen
import com.mangustpro.subcraft.ui.SubCraftColors
import com.mangustpro.subcraft.ui.SubCraftTheme
import com.mangustpro.subcraft.ui.SubCraftViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: SubCraftViewModel by viewModels()
    private var pendingBgAction: (() -> Unit)? = null

    private val pickSingleVideo =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                takePersistableIfPossible(uri)
                viewModel.openClips(listOf(uri))
            }
        }

    private val pickMultipleVideos =
        registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
            if (uris.isNotEmpty()) {
                uris.forEach { takePersistableIfPossible(it) }
                if (viewModel.state.value.hasProject) {
                    viewModel.appendClips(uris)
                } else {
                    viewModel.openClips(uris)
                }
            }
        }

    private val requestNotifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            // Run queued background task regardless (Foreground Service dataSync still works!)
            val action = pendingBgAction
            pendingBgAction = null
            action?.invoke()
        }

    private fun runWithBackgroundNotifPrompt(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingBgAction = action
            requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }

    private val createSrtFile =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/x-subrip")) { uri ->
            if (uri != null) {
                try {
                    val srt = viewModel.buildSrtContent()
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(srt.toByteArray(Charsets.UTF_8))
                    }
                    viewModel.showMessage("Файл субтитрів .SRT збережено ✓")
                } catch (t: Throwable) {
                    viewModel.showMessage("Не вдалося зберегти SRT: ${t.localizedMessage ?: ""}")
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            SubCraftTheme {
                val state by viewModel.state.collectAsState()
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(state.toastMessage) {
                    val msg = state.toastMessage
                    if (!msg.isNullOrBlank()) {
                        snackbarHostState.showSnackbar(msg)
                        viewModel.clearMessage()
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (!state.hasProject) {
                        HomeScreen(
                            state = state,
                            onPickSingleVideo = {
                                pickSingleVideo.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            onPickMultipleVideos = {
                                pickMultipleVideos.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            onDownloadModel = {
                                runWithBackgroundNotifPrompt { viewModel.startModelDownload() }
                            },
                            onCancelModelDownload = { viewModel.cancelModelDownload() },
                            onDeleteModel = { viewModel.deleteModel() },
                            onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
                            onInstallUpdate = { viewModel.downloadAndInstallUpdate() },
                            onCancelUpdate = { viewModel.cancelUpdateDownload() },
                            onDismissUpdate = { viewModel.dismissUpdateBanner() }
                        )
                    } else {
                        EditorScreen(
                            state = state,
                            viewModel = viewModel,
                            onDownloadModel = {
                                runWithBackgroundNotifPrompt { viewModel.startModelDownload() }
                            },
                            onStartStt = {
                                runWithBackgroundNotifPrompt { viewModel.generateSubtitles() }
                            },
                            onStartExport = {
                                runWithBackgroundNotifPrompt { viewModel.exportVideo() }
                            },
                            onAddMoreClips = {
                                pickMultipleVideos.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            onSaveSrt = {
                                createSrtFile.launch("subcraft_shorts.srt")
                            },
                            onShareExported = { uri ->
                                shareVideo(uri)
                            }
                        )
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 12.dp, start = 12.dp, end = 12.dp)
                    ) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = SubCraftColors.SurfaceElevated,
                            contentColor = SubCraftColors.TextPrimary
                        )
                    }
                }
            }
        }
    }

    private fun shareVideo(uri: Uri) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Поділитися Shorts відео"))
    }

    private fun takePersistableIfPossible(uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Throwable) {
            // Photo Picker grants temporary read access automatically
        }
    }
}
