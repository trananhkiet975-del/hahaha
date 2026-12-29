package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BlueprintRepository
import com.example.model.ExtractedFrame
import com.example.model.GameBlueprint
import com.example.model.PipelineStage
import com.example.model.TestMode
import com.example.model.UiState
import com.example.model.VideoMetadata
import com.example.pipeline.ExtractedVideoBundle
import com.example.pipeline.VideoFrameExtractor
import com.example.pipeline.VideoPipelineAnalyzer
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab(val labelVi: String) {
    AUTOPLAY("Tự chơi"),
    PIPELINE("Phân tích"),
    SANDBOX("Gỡ lỗi"),
    STUDIO("Kho lưu"),
}

data class PipelineUiState(
    val stage: PipelineStage = PipelineStage.IDLE,
    val selectedUri: Uri? = null,
    val metadata: VideoMetadata? = null,
    val frames: List<ExtractedFrame> = emptyList(),
    val averageMotion: Float = 0f,
    val streamingSnippet: String = "",
    val modelUsed: String = "",
    val generatedBlueprint: GameBlueprint? = null,
    val errorMessage: String? = null,
    val userPrompt: String = "",
)

class MainViewModel(
    private val repository: BlueprintRepository?,
    private val currentUserId: String,
    private val frameExtractor: VideoFrameExtractor,
    private val analyzer: VideoPipelineAnalyzer = VideoPipelineAnalyzer(),
) : ViewModel() {

    val blueprintsState: StateFlow<UiState<List<GameBlueprint>>> =
        (repository?.observeBlueprints(currentUserId) ?: flowOf(emptyList()))
            .map<List<GameBlueprint>, UiState<List<GameBlueprint>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing blueprints", root)
                emit(UiState.Error(root.message ?: "Không thể tải danh sách trò chơi."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = if (repository == null) UiState.Success(emptyList()) else UiState.Loading,
            )

    private val _currentTab = MutableStateFlow(AppTab.AUTOPLAY)
    val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

    private val _activeBlueprint = MutableStateFlow<GameBlueprint?>(null)
    val activeBlueprint: StateFlow<GameBlueprint?> = _activeBlueprint.asStateFlow()

    private val _originalBlueprint = MutableStateFlow<GameBlueprint?>(null)
    val originalBlueprint: StateFlow<GameBlueprint?> = _originalBlueprint.asStateFlow()

    private val _pipelineState = MutableStateFlow(PipelineUiState())
    val pipelineState: StateFlow<PipelineUiState> = _pipelineState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private var extractedBundle: ExtractedVideoBundle? = null

    fun selectTab(tab: AppTab) {
        _currentTab.value = tab
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun updateUserPrompt(prompt: String) {
        _pipelineState.update { it.copy(userPrompt = prompt.take(400)) }
    }

    fun onVideoSelected(uri: Uri) {
        viewModelScope.launch {
            _pipelineState.update {
                it.copy(
                    stage = PipelineStage.EXTRACTING_FRAMES,
                    selectedUri = uri,
                    errorMessage = null,
                    generatedBlueprint = null,
                    streamingSnippet = "",
                )
            }
            try {
                val bundle = frameExtractor.extract(uri)
                extractedBundle = bundle
                _pipelineState.update {
                    it.copy(
                        stage = PipelineStage.IDLE,
                        metadata = bundle.metadata,
                        frames = bundle.frames,
                        averageMotion = bundle.averageMotion,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Frame extraction failed", e)
                _pipelineState.update {
                    it.copy(
                        stage = PipelineStage.ERROR,
                        errorMessage = e.localizedMessage ?: "Không thể đọc khung hình từ video.",
                    )
                }
            }
        }
    }

    fun runVideoPipeline(openSandboxWhenReady: Boolean = false) {
        val bundle = extractedBundle
        if (bundle == null) {
            _pipelineState.update {
                it.copy(errorMessage = "Hãy chọn một video gameplay trước khi phân tích.")
            }
            return
        }
        viewModelScope.launch {
            _pipelineState.update {
                it.copy(
                    stage = PipelineStage.ANALYZING_AI,
                    errorMessage = null,
                    streamingSnippet = "",
                    generatedBlueprint = null,
                )
            }
            try {
                val result = analyzer.analyzeVideoBundle(
                    bundle = bundle,
                    userPrompt = _pipelineState.value.userPrompt,
                    onStreamProgress = { partialJson ->
                        _pipelineState.update {
                            it.copy(
                                stage = if (partialJson.length > 260) {
                                    PipelineStage.BUILDING_RULES
                                } else {
                                    PipelineStage.ANALYZING_AI
                                },
                                streamingSnippet = partialJson.takeLast(320),
                            )
                        }
                    },
                )

                val persisted = if (repository != null) {
                    repository.createBlueprint(result.blueprint).getOrElse { err ->
                        Log.w(TAG, "Saving generated blueprint failed", err)
                        _statusBanner.value = "Đã tạo game nhưng chưa lưu lên đám mây: ${err.localizedMessage}"
                        result.blueprint
                    }
                } else {
                    _statusBanner.value = "Đã tạo quy tắc mới (chế độ Offline)."
                    result.blueprint
                }

                _pipelineState.update {
                    it.copy(
                        stage = PipelineStage.READY,
                        generatedBlueprint = persisted,
                        modelUsed = result.modelUsed,
                    )
                }
                _activeBlueprint.value = persisted
                _originalBlueprint.value = persisted
                if (openSandboxWhenReady) {
                    _currentTab.value = AppTab.SANDBOX
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Video AI analysis timed out", e)
                _pipelineState.update {
                    it.copy(
                        stage = PipelineStage.ERROR,
                        errorMessage = "Quá thời gian phân tích AI. Vui lòng thử lại với video ngắn hơn.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video AI pipeline failed", e)
                _pipelineState.update {
                    it.copy(
                        stage = PipelineStage.ERROR,
                        errorMessage = e.localizedMessage ?: "Phân tích video thất bại.",
                    )
                }
            }
        }
    }

    fun openInSandbox(blueprint: GameBlueprint) {
        _activeBlueprint.value = blueprint
        _originalBlueprint.value = blueprint
        _currentTab.value = AppTab.SANDBOX
    }

    fun updateActiveBlueprintLive(updated: GameBlueprint) {
        _activeBlueprint.value = updated
    }

    fun resetActiveBlueprintToOriginal() {
        _originalBlueprint.value?.let { original ->
            _activeBlueprint.value = original
            _statusBanner.value = "Đã khôi phục bộ quy tắc gốc từ AI."
        }
    }

    fun saveActiveBlueprintTuning() {
        val current = _activeBlueprint.value ?: return
        val repo = repository
        if (repo == null) {
            _originalBlueprint.value = current
            _statusBanner.value = "Đã áp dụng thông số tạm thời (chế độ Offline)."
            return
        }
        if (current.id.isBlank()) {
            createBlueprintCopy(current)
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            val result = repo.updateBlueprintTuning(current)
            _isSaving.value = false
            result.onSuccess {
                _originalBlueprint.value = current
                _statusBanner.value = "Đã lưu quy tắc & thông số lên đám mây."
            }.onFailure { err ->
                _statusBanner.value = "Lưu thất bại: ${err.localizedMessage}"
            }
        }
    }

    private fun createBlueprintCopy(blueprint: GameBlueprint) {
        val repo = repository ?: return
        viewModelScope.launch {
            _isSaving.value = true
            val result = repo.createBlueprint(blueprint)
            _isSaving.value = false
            result.onSuccess { saved ->
                _activeBlueprint.value = saved
                _originalBlueprint.value = saved
                _statusBanner.value = "Đã lưu bản thiết kế mới."
            }.onFailure { err ->
                _statusBanner.value = "Lưu thất bại: ${err.localizedMessage}"
            }
        }
    }

    fun reportRunScore(blueprintId: String, score: Long, mode: TestMode) {
        val active = _activeBlueprint.value
        if (active != null && active.id == blueprintId && score > active.bestScore) {
            _activeBlueprint.value = active.copy(bestScore = score, lastTestMode = mode.name)
        }
        val repo = repository ?: return
        if (blueprintId.isBlank()) return
        viewModelScope.launch {
            val baseBest = if (active?.id == blueprintId) active.bestScore else 0L
            val currentBest = maxOf(score, baseBest)
            repo.updateBestScore(blueprintId, currentBest, mode.name)
        }
    }

    fun deleteBlueprint(blueprint: GameBlueprint) {
        val repo = repository ?: run {
            _statusBanner.value = "Chế độ Offline không hỗ trợ xóa đám mây."
            return
        }
        viewModelScope.launch {
            val res = repo.deleteBlueprint(blueprint.id)
            res.onSuccess {
                if (_activeBlueprint.value?.id == blueprint.id) {
                    _activeBlueprint.value = null
                    _originalBlueprint.value = null
                }
                _statusBanner.value = "Đã xóa \"${blueprint.title}\"."
            }.onFailure { err ->
                _statusBanner.value = "Không thể xóa: ${err.localizedMessage}"
            }
        }
    }

    fun resetPipeline() {
        extractedBundle = null
        _pipelineState.value = PipelineUiState()
    }

    companion object {
        private const val TAG = "MainViewModel"

        fun create(context: Context, db: FirebaseFirestore?, userId: String): MainViewModel {
            val appCtx = context.applicationContext
            return MainViewModel(
                repository = db?.let { BlueprintRepository(it) },
                currentUserId = userId,
                frameExtractor = VideoFrameExtractor(appCtx),
                analyzer = VideoPipelineAnalyzer(),
            )
        }
    }
}
