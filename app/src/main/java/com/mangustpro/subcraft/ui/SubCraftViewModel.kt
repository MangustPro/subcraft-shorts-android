package com.mangustpro.subcraft.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mangustpro.subcraft.model.StylePreset
import com.mangustpro.subcraft.model.StylePresets
import com.mangustpro.subcraft.model.SubtitleCue
import com.mangustpro.subcraft.model.SubtitleStyle
import com.mangustpro.subcraft.model.UpdateInfo
import com.mangustpro.subcraft.model.VideoClipInfo
import com.mangustpro.subcraft.render.LumaAnalyzer
import com.mangustpro.subcraft.render.LumaBandMap
import com.mangustpro.subcraft.render.SavedExport
import com.mangustpro.subcraft.render.VideoExporter
import com.mangustpro.subcraft.render.VideoMetadataHelper
import com.mangustpro.subcraft.stt.AudioDecoder
import com.mangustpro.subcraft.stt.ModelDownloadBus
import com.mangustpro.subcraft.stt.ModelDownloadEvent
import com.mangustpro.subcraft.stt.ModelDownloadService
import com.mangustpro.subcraft.stt.ModelManager
import com.mangustpro.subcraft.stt.ParakeetEngine
import com.mangustpro.subcraft.stt.TextUtils
import com.mangustpro.subcraft.update.UpdateManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class TaskProgress(
    val phase: String,
    val progress: Float,
    val detail: String = ""
)

data class SubCraftUiState(
    val modelReady: Boolean = false,
    val modelSizeMb: Long = 0L,
    val resumableMb: Long = 0L,
    val modelTask: TaskProgress? = null,

    val clips: List<VideoClipInfo> = emptyList(),
    val cues: List<SubtitleCue> = emptyList(),
    val style: SubtitleStyle = StylePresets.all.first().style,
    val activePresetId: String? = StylePresets.all.first().id,
    val lumaMap: LumaBandMap? = null,
    val showSafeZone: Boolean = false,

    val sttTask: TaskProgress? = null,
    val exportTask: TaskProgress? = null,
    val lastExport: SavedExport? = null,

    val updateInfo: UpdateInfo? = null,
    val updateChecking: Boolean = false,
    val updateTask: TaskProgress? = null,
    val pendingInstallApkPath: String? = null,

    val toastMessage: String? = null
) {
    val totalDurationMs: Long get() = clips.sumOf { it.durationMs }
    val hasProject: Boolean get() = clips.isNotEmpty()
}

class SubCraftViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val parakeetEngine = ParakeetEngine(appContext)

    private val _state = MutableStateFlow(SubCraftUiState())
    val state: StateFlow<SubCraftUiState> = _state.asStateFlow()

    private var sttJob: Job? = null
    private var lumaJob: Job? = null
    private var exportJob: Job? = null
    private var updateJob: Job? = null

    init {
        refreshModelStatus()
        observeBackgroundModelDownload()
        checkForUpdates(silent = true)
    }

    private fun observeBackgroundModelDownload() {
        viewModelScope.launch {
            ModelDownloadBus.event.collect { evt ->
                when (evt) {
                    ModelDownloadEvent.Idle -> Unit
                    is ModelDownloadEvent.Running -> {
                        _state.update {
                            it.copy(
                                modelTask = TaskProgress(
                                    phase = evt.progress.phase,
                                    progress = evt.progress.progress,
                                    detail = evt.progress.detail
                                )
                            )
                        }
                    }
                    ModelDownloadEvent.Completed -> {
                        refreshModelStatus()
                        _state.update {
                            it.copy(
                                modelTask = null,
                                toastMessage = "Parakeet v3 встановлено! Тепер працює 100% офлайн."
                            )
                        }
                        ModelDownloadBus.resetToIdle()
                    }
                    ModelDownloadEvent.Paused -> {
                        refreshModelStatus()
                        _state.update {
                            it.copy(
                                modelTask = null,
                                toastMessage = "Завантаження на паузі — прогрес збережено для докачки."
                            )
                        }
                        ModelDownloadBus.resetToIdle()
                    }
                    is ModelDownloadEvent.Failed -> {
                        refreshModelStatus()
                        _state.update {
                            it.copy(
                                modelTask = null,
                                toastMessage = "Завантаження призупинено (прогрес збережено): ${evt.message}"
                            )
                        }
                        ModelDownloadBus.resetToIdle()
                    }
                }
            }
        }
    }

    fun refreshModelStatus() {
        val ready = ModelManager.isModelReady(appContext)
        val sizeMb = ModelManager.getModelSizeBytes(appContext) / (1024L * 1024L)
        val resumableMb = if (ready) 0L else ModelManager.getResumableBytes(appContext) / (1024L * 1024L)
        _state.update {
            it.copy(
                modelReady = ready,
                modelSizeMb = sizeMb,
                resumableMb = resumableMb
            )
        }
    }

    fun startModelDownload() {
        if (ModelDownloadBus.event.value is ModelDownloadEvent.Running) return
        _state.update {
            it.copy(modelTask = TaskProgress("Запуск фонового завантаження…", 0.01f, "6 потоків • докачка"))
        }
        ModelDownloadService.start(appContext)
    }

    fun cancelModelDownload() {
        ModelDownloadService.pause(appContext)
    }

    fun deleteModel() {
        cancelModelDownload()
        cancelStt()
        parakeetEngine.release()
        ModelManager.deleteModel(appContext)
        refreshModelStatus()
        _state.update { it.copy(toastMessage = "Модель Parakeet v3 видалено з пам'яті.") }
    }

    fun openClips(uris: List<Uri>) {
        if (uris.isEmpty()) return
        cancelStt()
        cancelExport()
        lumaJob?.cancel()

        viewModelScope.launch {
            val inspected = VideoMetadataHelper.inspectClips(appContext, uris)
            _state.update {
                it.copy(
                    clips = inspected,
                    cues = emptyList(),
                    lumaMap = null,
                    lastExport = null
                )
            }
            startLumaAnalysis(uris, inspected.map { it.durationMs })
        }
    }

    fun appendClips(newUris: List<Uri>) {
        if (newUris.isEmpty()) return
        val existingUris = _state.value.clips.map { Uri.parse(it.uriString) }
        val combined = existingUris + newUris
        openClips(combined)
    }

    fun moveClip(index: Int, delta: Int) {
        val current = _state.value.clips
        val target = index + delta
        if (index !in current.indices || target !in current.indices) return
        val mutable = current.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(target, item)
        _state.update { it.copy(clips = mutable, cues = emptyList(), lumaMap = null) }
        startLumaAnalysis(mutable.map { Uri.parse(it.uriString) }, mutable.map { it.durationMs })
    }

    fun removeClip(index: Int) {
        val current = _state.value.clips
        if (current.size <= 1 || index !in current.indices) return
        val updated = current.filterIndexed { i, _ -> i != index }
        _state.update { it.copy(clips = updated, cues = emptyList(), lumaMap = null) }
        startLumaAnalysis(updated.map { Uri.parse(it.uriString) }, updated.map { it.durationMs })
    }

    fun closeProject() {
        cancelStt()
        cancelExport()
        lumaJob?.cancel()
        _state.update {
            it.copy(
                clips = emptyList(),
                cues = emptyList(),
                lumaMap = null,
                lastExport = null
            )
        }
    }

    private fun startLumaAnalysis(uris: List<Uri>, durationsMs: List<Long>) {
        lumaJob?.cancel()
        lumaJob = viewModelScope.launch {
            try {
                val map = LumaAnalyzer.analyzeClips(appContext, uris, durationsMs)
                _state.update { it.copy(lumaMap = map) }
            } catch (_: Throwable) {
                // Optional optimization, safe to ignore
            }
        }
    }

    fun generateSubtitles() {
        val current = _state.value
        if (current.clips.isEmpty()) return
        if (!current.modelReady) {
            _state.update { it.copy(toastMessage = "Спочатку завантаж локальну модель Parakeet v3.") }
            return
        }
        if (sttJob?.isActive == true) return

        val uris = current.clips.map { Uri.parse(it.uriString) }
        val maxWords = current.style.maxWordsPerCue
        val autoKeys = current.style.autoKeywords

        sttJob = viewModelScope.launch {
            try {
                _state.update {
                    it.copy(sttTask = TaskProgress("Витягування аудіо…", 0.03f, "MediaCodec 16 кГц"))
                }
                val decoded = AudioDecoder.decodeClipsTo16kMono(appContext, uris) { frac ->
                    _state.update {
                        it.copy(
                            sttTask = TaskProgress(
                                "Витягування аудіо…",
                                0.03f + frac * 0.25f,
                                "${(frac * 100).toInt()}%"
                            )
                        )
                    }
                }
                if (decoded.samples.isEmpty()) {
                    _state.update {
                        it.copy(sttTask = null, toastMessage = "У відео не знайдено аудіодоріжки.")
                    }
                    return@launch
                }

                val cues = parakeetEngine.transcribe(
                    samples = decoded.samples,
                    sampleRate = decoded.sampleRate,
                    maxWordsPerCue = maxWords,
                    applyAutoKeywords = autoKeys
                ) { phase, frac ->
                    _state.update {
                        it.copy(
                            sttTask = TaskProgress(
                                phase,
                                0.28f + frac * 0.72f,
                                "${((0.28f + frac * 0.72f) * 100).toInt()}%"
                            )
                        )
                    }
                }

                _state.update {
                    it.copy(
                        cues = cues,
                        sttTask = null,
                        toastMessage = if (cues.isEmpty()) {
                            "Мовлення не розпізнано — спробуй гучніше відео."
                        } else {
                            "Готово: ${cues.size} фраз (Parakeet v3)"
                        }
                    )
                }
            } catch (_: CancellationException) {
                _state.update { it.copy(sttTask = null, toastMessage = "Генерацію зупинено.") }
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        sttTask = null,
                        toastMessage = "Помилка розпізнавання: ${t.localizedMessage ?: "невідома"}"
                    )
                }
            }
        }
    }

    fun cancelStt() {
        sttJob?.cancel()
        sttJob = null
    }

    fun applyPreset(preset: StylePreset) {
        _state.update { state ->
            val keepY = state.style.yPercent
            state.copy(
                activePresetId = preset.id,
                style = preset.style.copy(yPercent = keepY)
            )
        }
    }

    fun updateStyle(transform: (SubtitleStyle) -> SubtitleStyle) {
        _state.update { state ->
            state.copy(style = transform(state.style), activePresetId = null)
        }
    }

    fun toggleSafeZone() {
        _state.update { it.copy(showSafeZone = !it.showSafeZone) }
    }

    fun setMaxWordsPerCue(maxWords: Int) {
        _state.update { state ->
            val newStyle = state.style.copy(maxWordsPerCue = maxWords)
            val rechunked = if (state.cues.isNotEmpty()) {
                TextUtils.rechunkCues(state.cues, maxWords, newStyle.autoKeywords)
            } else {
                state.cues
            }
            state.copy(style = newStyle, cues = rechunked)
        }
    }

    fun applyAutoKeywordsToAll() {
        _state.update { state ->
            val updated = state.cues.map { cue ->
                cue.copy(text = TextUtils.autoMarkKeywords(cue.text))
            }
            state.copy(cues = updated, toastMessage = "Ключові слова виділено автоматично ★")
        }
    }

    fun updateCue(cueId: String, newText: String, newStartSec: Float, newEndSec: Float) {
        _state.update { state ->
            val safeStart = newStartSec.coerceAtLeast(0f)
            val safeEnd = newEndSec.coerceAtLeast(safeStart + 0.15f)
            val updated = state.cues.map { cue ->
                if (cue.id == cueId) {
                    val sameWordCount = TextUtils.parseWordTokens(newText).size == cue.words.size &&
                        TextUtils.stripKeywordStars(newText).trim() == TextUtils.stripKeywordStars(cue.text).trim()
                    cue.copy(
                        text = newText.trim(),
                        startSec = safeStart,
                        endSec = safeEnd,
                        words = if (sameWordCount) cue.words else emptyList()
                    )
                } else {
                    cue
                }
            }.sortedBy { it.startSec }
            state.copy(cues = updated)
        }
    }

    fun toggleCueWordKeyword(cueId: String, wordIndex: Int) {
        _state.update { state ->
            val updated = state.cues.map { cue ->
                if (cue.id == cueId) {
                    cue.copy(text = TextUtils.toggleKeywordAt(cue.text, wordIndex))
                } else {
                    cue
                }
            }
            state.copy(cues = updated)
        }
    }

    fun deleteCue(cueId: String) {
        _state.update { state ->
            state.copy(cues = state.cues.filterNot { it.id == cueId })
        }
    }

    fun addCueAt(timeSec: Float) {
        val safeStart = timeSec.coerceAtLeast(0f)
        val newCue = SubtitleCue(
            startSec = safeStart,
            endSec = safeStart + 1.4f,
            text = "Нова *фраза*"
        )
        _state.update { state ->
            state.copy(cues = (state.cues + newCue).sortedBy { it.startSec })
        }
    }

    fun buildSrtContent(): String = TextUtils.formatSrt(_state.value.cues)

    fun exportVideo() {
        val current = _state.value
        if (current.clips.isEmpty() || exportJob?.isActive == true) return

        val uris = current.clips.map { Uri.parse(it.uriString) }
        exportJob = viewModelScope.launch {
            try {
                _state.update {
                    it.copy(
                        exportTask = TaskProgress("Підготовка експорту…", 0.02f, "Media3 GPU"),
                        lastExport = null
                    )
                }
                val saved = VideoExporter.exportToGallery(
                    context = appContext,
                    clipUris = uris,
                    cues = current.cues,
                    style = current.style,
                    lumaMap = current.lumaMap
                ) { phase, frac ->
                    _state.update {
                        it.copy(
                            exportTask = TaskProgress(phase, frac, "${(frac * 100).toInt()}%")
                        )
                    }
                }
                _state.update {
                    it.copy(
                        exportTask = null,
                        lastExport = saved
                    )
                }
            } catch (_: CancellationException) {
                _state.update { it.copy(exportTask = null, toastMessage = "Експорт зупинено.") }
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        exportTask = null,
                        toastMessage = "Помилка експорту: ${t.localizedMessage ?: "спробуй інше відео"}"
                    )
                }
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
    }

    fun clearLastExport() {
        _state.update { it.copy(lastExport = null) }
    }

    // --- GitHub Auto-Updater ---

    fun checkForUpdates(silent: Boolean = false) {
        if (_state.value.updateChecking) return
        viewModelScope.launch {
            _state.update { it.copy(updateChecking = true) }
            try {
                val info = UpdateManager.checkLatestRelease()
                _state.update { state ->
                    state.copy(
                        updateChecking = false,
                        updateInfo = info,
                        toastMessage = when {
                            info != null && !silent -> "Знайдено нову версію v${info.versionName}!"
                            info == null && !silent -> "У тебе встановлена найновіша версія ✓"
                            else -> state.toastMessage
                        }
                    )
                }
            } catch (t: Throwable) {
                _state.update { state ->
                    state.copy(
                        updateChecking = false,
                        toastMessage = if (!silent) {
                            "Не вдалося перевірити оновлення: ${t.localizedMessage ?: "немає мережі"}"
                        } else {
                            state.toastMessage
                        }
                    )
                }
            }
        }
    }

    fun downloadAndInstallUpdate() {
        val info = _state.value.updateInfo ?: return
        if (updateJob?.isActive == true) return

        // If APK was already downloaded (e.g. returning from "Allow unknown apps" settings)
        val cachedPath = _state.value.pendingInstallApkPath
        if (cachedPath != null) {
            val f = File(cachedPath)
            if (f.exists()) {
                val launched = UpdateManager.launchApkInstall(appContext, f)
                if (!launched) {
                    _state.update {
                        it.copy(toastMessage = "Дозволь встановлення для SubCraft і натисни «Оновити» ще раз.")
                    }
                }
                return
            }
        }

        updateJob = viewModelScope.launch {
            try {
                _state.update {
                    it.copy(updateTask = TaskProgress("Завантаження v${info.versionName}…", 0.02f))
                }
                val apkFile = UpdateManager.downloadApk(appContext, info) { frac, detail ->
                    _state.update {
                        it.copy(updateTask = TaskProgress("Завантаження v${info.versionName}…", frac, detail))
                    }
                }
                _state.update {
                    it.copy(
                        updateTask = null,
                        pendingInstallApkPath = apkFile.absolutePath
                    )
                }
                val launched = UpdateManager.launchApkInstall(appContext, apkFile)
                if (!launched) {
                    _state.update {
                        it.copy(toastMessage = "Дозволь встановлення з цього джерела і натисни «Встановити» ще раз.")
                    }
                }
            } catch (_: CancellationException) {
                _state.update { it.copy(updateTask = null, toastMessage = "Оновлення скасовано.") }
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        updateTask = null,
                        toastMessage = "Помилка оновлення: ${t.localizedMessage ?: "перевір мережу"}"
                    )
                }
            }
        }
    }

    fun cancelUpdateDownload() {
        updateJob?.cancel()
        updateJob = null
    }

    fun dismissUpdateBanner() {
        _state.update { it.copy(updateInfo = null) }
    }

    fun showMessage(msg: String) {
        _state.update { it.copy(toastMessage = msg) }
    }

    fun clearMessage() {
        _state.update { it.copy(toastMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        // NOTE: Do NOT cancel ModelDownloadService here — it continues downloading safely in the background!
        sttJob?.cancel()
        lumaJob?.cancel()
        exportJob?.cancel()
        updateJob?.cancel()
        parakeetEngine.release()
    }
}
