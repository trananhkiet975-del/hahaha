package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.autoplay.AutoPlayController
import com.example.data.CareerCloudRepository
import com.example.football.TrophyPackRepository
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppTab(val labelVi: String) {
    AUTOPLAY("Tự chơi"),
    COACH("Danh hiệu"),
}

class MainViewModel(
    private val appContext: Context,
    private val careerRepository: CareerCloudRepository?,
    private val currentUserId: String,
) : ViewModel() {

    private val _currentTab = MutableStateFlow(AppTab.AUTOPLAY)
    val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private var cloudSyncJob: Job? = null
    private var careerSyncDebounceJob: Job? = null
    private var hasAppliedInitialCloudProfile = false

    /**
     * Gọi khi màn hình của tài khoản này hiển thị. Gọi lại nhiều lần (xoay máy) không sao.
     * Khi đổi tài khoản, ViewModel cũ được tắt hẳn để không ghi nhầm vào tài khoản trước.
     */
    fun activate() {
        if (active === this) return
        active?.deactivate()
        active = this
        startCareerCloudSync()
    }

    private fun deactivate() {
        cloudSyncJob?.cancel()
        cloudSyncJob = null
        careerSyncDebounceJob?.cancel()
        hasAppliedInitialCloudProfile = false
        AutoPlayController.onLocalCareerChanged = null
        TrophyPackRepository.onChanged = null
    }

    private fun startCareerCloudSync() {
        val cloudRepo = careerRepository ?: run {
            AutoPlayController.setCloudSyncStatus("Chế độ Offline", syncing = false)
            return
        }

        AutoPlayController.setCloudSyncStatus("Đang kết nối đám mây...", syncing = false)

        // Hook debounced auto-sync for local config, stats, position & trophy changes
        AutoPlayController.onLocalCareerChanged = { scheduleCareerSync() }
        TrophyPackRepository.onChanged = { scheduleCareerSync() }

        cloudSyncJob = viewModelScope.launch {
            withContext(Dispatchers.IO) {
                AutoPlayController.loadConfigIfNeeded(appContext)
            }
            cloudRepo.observeProfile(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing career cloud profile", error)
                    AutoPlayController.setCloudSyncStatus("Lỗi đọc đám mây", syncing = false)
                }
                .collect { cloud ->
                    val cloudProfile = cloud.profile
                    if (cloudProfile == null) {
                        if (!hasAppliedInitialCloudProfile) {
                            hasAppliedInitialCloudProfile = true
                            // Tài khoản mới: tạo document ngay, không chờ người dùng đổi cài đặt.
                            uploadCareerSnapshot(showBanner = false)
                        }
                        return@collect
                    }
                    // Apply cloud snapshot only on first load to avoid clobbering active mid-edit sliders
                    if (!hasAppliedInitialCloudProfile) {
                        hasAppliedInitialCloudProfile = true
                        withContext(Dispatchers.IO) {
                            AutoPlayController.applyCloudSnapshot(appContext, cloudProfile)
                            TrophyPackRepository.setConqueredIds(
                                appContext,
                                cloudProfile.conqueredTrophyIds.toSet(),
                                notifyCloud = false,
                            )
                            TrophyPackRepository.setTargetClubId(
                                appContext,
                                cloudProfile.targetClubId,
                                notifyCloud = false,
                            )
                        }
                    } else if (cloud.syncedWithServer) {
                        AutoPlayController.setCloudSyncStatus(
                            status = "Đã đồng bộ đám mây",
                            syncing = false,
                            syncTimeMs = cloudProfile.updatedAt?.toDate()?.time,
                        )
                    }
                }
        }
    }

    private fun scheduleCareerSync() {
        // Chưa đọc được dữ liệu trên mây thì chưa tự ghi đè.
        if (careerRepository == null || !hasAppliedInitialCloudProfile) return
        careerSyncDebounceJob?.cancel()
        careerSyncDebounceJob = viewModelScope.launch {
            delay(2_200L)
            uploadCareerSnapshot(showBanner = false)
        }
    }

    fun syncCareerNow() {
        if (careerRepository == null) {
            _statusBanner.value = "Đang ở chế độ Offline — cấu hình vẫn tự động lưu trên máy."
            return
        }
        careerSyncDebounceJob?.cancel()
        viewModelScope.launch {
            uploadCareerSnapshot(showBanner = true)
        }
    }

    private suspend fun uploadCareerSnapshot(showBanner: Boolean) {
        val cloudRepo = careerRepository ?: return
        AutoPlayController.setCloudSyncStatus("Đang đồng bộ...", syncing = true)
        val snapshot = withContext(Dispatchers.IO) {
            AutoPlayController.loadConfigIfNeeded(appContext)
            val conquered = TrophyPackRepository.getConqueredIds(appContext)
            val clubId = TrophyPackRepository.getTargetClubId(appContext)
            AutoPlayController.exportCloudSnapshot(currentUserId, conquered, clubId)
        }
        val result = cloudRepo.saveProfile(snapshot)
        result.onSuccess {
            val now = System.currentTimeMillis()
            AutoPlayController.setCloudSyncStatus("Đã đồng bộ đám mây", syncing = false, syncTimeMs = now)
            if (showBanner) {
                _statusBanner.value = "Đã đồng bộ hồ sơ Football Legacy, cúp và cấu hình lên đám mây."
            }
        }.onFailure { err ->
            Log.w(TAG, "Career cloud upload failed", err)
            AutoPlayController.setCloudSyncStatus("Đồng bộ thất bại", syncing = false)
            if (showBanner) {
                _statusBanner.value = "Đồng bộ thất bại: ${err.localizedMessage}"
            }
        }
    }

    override fun onCleared() {
        if (active === this) {
            deactivate()
            active = null
        }
        super.onCleared()
    }

    fun selectTab(tab: AppTab) {
        _currentTab.value = tab
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    companion object {
        private const val TAG = "MainViewModel"
        private var active: MainViewModel? = null

        fun create(context: Context, db: FirebaseFirestore?, userId: String): MainViewModel {
            val appCtx = context.applicationContext
            return MainViewModel(
                appContext = appCtx,
                careerRepository = db?.let { CareerCloudRepository(it) },
                currentUserId = userId,
            )
        }
    }
}
