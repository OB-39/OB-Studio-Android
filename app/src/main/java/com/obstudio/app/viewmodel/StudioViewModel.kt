package com.obstudio.app.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.obstudio.app.R
import com.obstudio.app.data.SettingsDataStore
import com.obstudio.app.data.UserSettings
import com.obstudio.app.media.AutoSplitMode
import com.obstudio.app.media.CacheManager
import com.obstudio.app.media.CustomVideoConfig
import com.obstudio.app.media.FormatUtils
import com.obstudio.app.media.ImageOptimizationRequest
import com.obstudio.app.media.ImageOptimizer
import com.obstudio.app.media.ImagePreset
import com.obstudio.app.media.MediaInfoReader
import com.obstudio.app.media.MediaOptimizationException
import com.obstudio.app.media.MediaSourceInfo
import com.obstudio.app.media.MediaType
import com.obstudio.app.media.OptimizationProgress
import com.obstudio.app.media.OptimizationResult
import com.obstudio.app.media.VideoOptimizationRequest
import com.obstudio.app.media.VideoOptimizer
import com.obstudio.app.media.VideoPreset
import com.obstudio.app.media.WhatsAppTarget
import com.obstudio.app.share.GallerySaveOutcome
import com.obstudio.app.share.ShareOutcome
import com.obstudio.app.share.WhatsAppAvailability
import com.obstudio.app.share.WhatsAppSharer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class StudioDestination {
    STUDIO,
    PROCESSING,
    RESULT,
    SETTINGS
}

data class StudioUiState(
    val destination: StudioDestination = StudioDestination.STUDIO,
    val selectedMedia: MediaSourceInfo? = null,
    val isReadingMedia: Boolean = false,
    val videoPreset: VideoPreset = VideoPreset.STATUS_MASTER_HD,
    val imagePreset: ImagePreset = ImagePreset.STANDARD_STATUS,
    val customVideoConfig: CustomVideoConfig = CustomVideoConfig(),
    val cropTo9By16: Boolean = false,
    val autoCropBlackBars: Boolean = true,
    val enableClarityFilter: Boolean = true,
    val splitMode: AutoSplitMode = AutoSplitMode.OFF,
    val progress: OptimizationProgress? = null,
    val result: OptimizationResult? = null,
    val selectedSegmentIndex: Int = 0,
    val isSavingToGallery: Boolean = false,
    val savedToGallery: Boolean = false,
    val needsGalleryPermissionPrompt: Boolean = false,
    val whatsAppAvailability: WhatsAppAvailability = WhatsAppAvailability(),
    val settings: UserSettings = UserSettings(),
    val cacheSizeBytes: Long = 0L,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null
)

/**
 * ViewModel principal (MVVM + Unidirectional Data Flow) survivant aux changements de configuration.
 */
class StudioViewModel(
    private val appContext: Context,
    private val settingsDataStore: SettingsDataStore,
    private val cacheManager: CacheManager,
    private val mediaInfoReader: MediaInfoReader,
    private val videoOptimizer: VideoOptimizer,
    private val imageOptimizer: ImageOptimizer,
    private val whatsAppSharer: WhatsAppSharer
) : ViewModel() {

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var optimizationJob: Job? = null
    private var previousDestinationBeforeSettings: StudioDestination = StudioDestination.STUDIO
    private var initialPreferencesLoaded = false

    init {
        refreshWhatsAppAvailability()
        cleanupStaleCacheAndRefreshSize()
        observeSettings()
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settingsDataStore.settingsFlow.collect { userSettings ->
                _uiState.update { state ->
                    if (!initialPreferencesLoaded) {
                        initialPreferencesLoaded = true
                        state.copy(
                            settings = userSettings,
                            videoPreset = userSettings.defaultVideoPreset,
                            imagePreset = userSettings.defaultImagePreset,
                            customVideoConfig = userSettings.customVideoConfig,
                            autoCropBlackBars = userSettings.autoCropBlackBars,
                            enableClarityFilter = userSettings.enableClarityFilter
                        )
                    } else {
                        state.copy(settings = userSettings)
                    }
                }
            }
        }
    }

    private fun cleanupStaleCacheAndRefreshSize() {
        viewModelScope.launch(Dispatchers.IO) {
            cacheManager.cleanupStaleFiles()
            val size = cacheManager.getCacheSizeBytes()
            _uiState.update { it.copy(cacheSizeBytes = size) }
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            val size = cacheManager.getCacheSizeBytes()
            _uiState.update { it.copy(cacheSizeBytes = size) }
        }
    }

    fun refreshWhatsAppAvailability() {
        val availability = whatsAppSharer.checkAvailability()
        _uiState.update { it.copy(whatsAppAvailability = availability) }
    }

    fun onMediaPicked(uri: Uri, type: MediaType) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isReadingMedia = true,
                    errorMessage = null,
                    result = null,
                    savedToGallery = false,
                    selectedSegmentIndex = 0
                )
            }
            try {
                val settings = settingsDataStore.settingsFlow.first()
                val sourceInfo = mediaInfoReader.readSourceInfo(uri, type)
                _uiState.update { state ->
                    state.copy(
                        destination = StudioDestination.STUDIO,
                        selectedMedia = sourceInfo,
                        isReadingMedia = false,
                        videoPreset = settings.defaultVideoPreset,
                        imagePreset = settings.defaultImagePreset,
                        customVideoConfig = settings.customVideoConfig,
                        autoCropBlackBars = settings.autoCropBlackBars,
                        enableClarityFilter = settings.enableClarityFilter,
                        splitMode = if (type == MediaType.VIDEO) state.splitMode else AutoSplitMode.OFF,
                        errorMessage = null
                    )
                }
            } catch (_: Throwable) {
                _uiState.update {
                    it.copy(
                        isReadingMedia = false,
                        errorMessage = appContext.getString(R.string.error_read_media)
                    )
                }
            }
        }
    }

    fun onVideoPresetSelected(preset: VideoPreset) {
        _uiState.update {
            it.copy(
                videoPreset = preset,
                enableClarityFilter = if (preset == VideoPreset.STATUS_MASTER_HD) true else it.enableClarityFilter
            )
        }
        viewModelScope.launch {
            settingsDataStore.saveDefaultVideoPreset(preset)
            if (preset == VideoPreset.STATUS_MASTER_HD) {
                settingsDataStore.saveEnableClarityFilter(true)
            }
        }
    }

    fun onImagePresetSelected(preset: ImagePreset) {
        _uiState.update { it.copy(imagePreset = preset) }
        viewModelScope.launch {
            settingsDataStore.saveDefaultImagePreset(preset)
        }
    }

    fun onCustomVideoConfigChanged(config: CustomVideoConfig) {
        _uiState.update { it.copy(customVideoConfig = config) }
        viewModelScope.launch {
            settingsDataStore.saveCustomVideoConfig(config)
        }
    }

    fun onCropTo9By16Changed(enabled: Boolean) {
        _uiState.update { it.copy(cropTo9By16 = enabled) }
    }

    fun onAutoCropBlackBarsChanged(enabled: Boolean) {
        _uiState.update { it.copy(autoCropBlackBars = enabled) }
        viewModelScope.launch {
            settingsDataStore.saveAutoCropBlackBars(enabled)
        }
    }

    fun onEnableClarityFilterChanged(enabled: Boolean) {
        _uiState.update { it.copy(enableClarityFilter = enabled) }
        viewModelScope.launch {
            settingsDataStore.saveEnableClarityFilter(enabled)
        }
    }

    fun onSplitModeChanged(mode: AutoSplitMode) {
        _uiState.update { it.copy(splitMode = mode) }
    }

    fun startOptimization() {
        val state = _uiState.value
        val source = state.selectedMedia ?: return
        if (optimizationJob?.isActive == true) return

        _uiState.update {
            it.copy(
                destination = StudioDestination.PROCESSING,
                errorMessage = null,
                result = null,
                savedToGallery = false,
                selectedSegmentIndex = 0,
                progress = OptimizationProgress(
                    fraction = 0f,
                    stageMessage = appContext.getString(R.string.processing_step_analyzing)
                )
            )
        }

        optimizationJob = viewModelScope.launch {
            try {
                val result = when (source.mediaType) {
                    MediaType.VIDEO -> {
                        val request = VideoOptimizationRequest(
                            source = source,
                            preset = state.videoPreset,
                            customConfig = state.customVideoConfig,
                            cropTo9By16 = state.cropTo9By16,
                            splitMode = state.splitMode,
                            autoCropBlackBars = state.autoCropBlackBars,
                            enableClarityFilter = state.enableClarityFilter
                        )
                        videoOptimizer.optimize(request) { progress ->
                            _uiState.update { current ->
                                if (current.destination == StudioDestination.PROCESSING) {
                                    current.copy(progress = progress)
                                } else {
                                    current
                                }
                            }
                        }
                    }

                    MediaType.PHOTO -> {
                        val request = ImageOptimizationRequest(
                            source = source,
                            preset = state.imagePreset,
                            cropTo9By16 = state.cropTo9By16
                        )
                        imageOptimizer.optimize(request) { progress ->
                            _uiState.update { current ->
                                if (current.destination == StudioDestination.PROCESSING) {
                                    current.copy(progress = progress)
                                } else {
                                    current
                                }
                            }
                        }
                    }
                }

                val updatedCacheSize = withContext(Dispatchers.IO) {
                    cacheManager.getCacheSizeBytes()
                }
                _uiState.update {
                    it.copy(
                        destination = StudioDestination.RESULT,
                        result = result,
                        progress = null,
                        selectedSegmentIndex = 0,
                        cacheSizeBytes = updatedCacheSize,
                        whatsAppAvailability = whatsAppSharer.checkAvailability()
                    )
                }
            } catch (_: CancellationException) {
                refreshCacheSize()
                _uiState.update {
                    it.copy(
                        destination = StudioDestination.STUDIO,
                        progress = null,
                        snackbarMessage = appContext.getString(R.string.error_cancelled)
                    )
                }
            } catch (e: MediaOptimizationException) {
                refreshCacheSize()
                _uiState.update {
                    it.copy(
                        destination = StudioDestination.STUDIO,
                        progress = null,
                        errorMessage = e.message
                    )
                }
            } catch (t: Throwable) {
                refreshCacheSize()
                _uiState.update {
                    it.copy(
                        destination = StudioDestination.STUDIO,
                        progress = null,
                        errorMessage = t.localizedMessage
                            ?: appContext.getString(R.string.error_video_generic, t.javaClass.simpleName)
                    )
                }
            }
        }
    }

    fun cancelOptimization() {
        optimizationJob?.cancel()
        optimizationJob = null
    }

    fun onSegmentSelected(index: Int) {
        val count = _uiState.value.result?.outputs?.size ?: return
        if (index in 0 until count) {
            _uiState.update { it.copy(selectedSegmentIndex = index) }
        }
    }

    fun shareCurrentToWhatsApp(activityContext: Context, business: Boolean, shareAllSegments: Boolean = false) {
        val result = _uiState.value.result ?: return
        val targets = if (shareAllSegments && result.outputs.size > 1) {
            result.outputs
        } else {
            val idx = _uiState.value.selectedSegmentIndex.coerceIn(0, result.outputs.lastIndex)
            listOf(result.outputs[idx])
        }

        when (val outcome = whatsAppSharer.shareToWhatsApp(activityContext, targets, business)) {
            is ShareOutcome.Launched -> Unit
            is ShareOutcome.NotInstalled -> {
                _uiState.update { it.copy(snackbarMessage = outcome.message) }
            }
            is ShareOutcome.Failed -> {
                _uiState.update { it.copy(snackbarMessage = outcome.message) }
            }
        }
    }

    fun shareCurrentWithChooser(activityContext: Context) {
        val result = _uiState.value.result ?: return
        val idx = _uiState.value.selectedSegmentIndex.coerceIn(0, result.outputs.lastIndex)
        val targets = if (result.outputs.size > 1) result.outputs else listOf(result.outputs[idx])
        when (val outcome = whatsAppSharer.shareWithChooser(activityContext, targets)) {
            is ShareOutcome.Launched -> Unit
            is ShareOutcome.NotInstalled -> _uiState.update { it.copy(snackbarMessage = outcome.message) }
            is ShareOutcome.Failed -> _uiState.update { it.copy(snackbarMessage = outcome.message) }
        }
    }

    fun saveResultToGallery() {
        val result = _uiState.value.result ?: return
        if (_uiState.value.isSavingToGallery) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSavingToGallery = true,
                    needsGalleryPermissionPrompt = false
                )
            }
            when (val outcome = whatsAppSharer.saveToGallery(result.outputs)) {
                is GallerySaveOutcome.Saved -> {
                    val msg = if (outcome.count > 1) {
                        appContext.getString(R.string.gallery_saved_multiple_success, outcome.count)
                    } else {
                        appContext.getString(R.string.gallery_saved_success)
                    }
                    _uiState.update {
                        it.copy(
                            isSavingToGallery = false,
                            savedToGallery = true,
                            snackbarMessage = msg
                        )
                    }
                }

                GallerySaveOutcome.PermissionRequired -> {
                    _uiState.update {
                        it.copy(
                            isSavingToGallery = false,
                            needsGalleryPermissionPrompt = true
                        )
                    }
                }

                is GallerySaveOutcome.Failed -> {
                    _uiState.update {
                        it.copy(
                            isSavingToGallery = false,
                            snackbarMessage = outcome.message
                        )
                    }
                }
            }
        }
    }

    fun onLegacyGalleryPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(needsGalleryPermissionPrompt = false) }
        if (granted) {
            saveResultToGallery()
        } else {
            _uiState.update {
                it.copy(snackbarMessage = appContext.getString(R.string.gallery_permission_needed))
            }
        }
    }

    fun resetForNewMedia() {
        _uiState.update {
            it.copy(
                destination = StudioDestination.STUDIO,
                selectedMedia = null,
                result = null,
                progress = null,
                savedToGallery = false,
                selectedSegmentIndex = 0,
                errorMessage = null
            )
        }
        refreshCacheSize()
    }

    fun openSettings() {
        val current = _uiState.value.destination
        if (current == StudioDestination.PROCESSING || current == StudioDestination.SETTINGS) return
        previousDestinationBeforeSettings = current
        refreshCacheSize()
        _uiState.update { it.copy(destination = StudioDestination.SETTINGS) }
    }

    fun closeSettings() {
        if (_uiState.value.destination == StudioDestination.SETTINGS) {
            _uiState.update { it.copy(destination = previousDestinationBeforeSettings) }
        }
    }

    fun updateDefaultVideoPreset(preset: VideoPreset) {
        _uiState.update { it.copy(videoPreset = preset) }
        viewModelScope.launch {
            settingsDataStore.saveDefaultVideoPreset(preset)
        }
    }

    fun updateDefaultImagePreset(preset: ImagePreset) {
        _uiState.update { it.copy(imagePreset = preset) }
        viewModelScope.launch {
            settingsDataStore.saveDefaultImagePreset(preset)
        }
    }

    fun updatePreferredWhatsAppTarget(target: WhatsAppTarget) {
        viewModelScope.launch {
            settingsDataStore.savePreferredWhatsAppTarget(target)
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) {
                cacheManager.clearAllCache()
            }
            val msg = if (freed > 0L) {
                appContext.getString(R.string.cache_cleared_message, FormatUtils.formatFileSize(freed))
            } else {
                appContext.getString(R.string.cache_already_empty)
            }
            _uiState.update { state ->
                // Si un résultat pointait vers des fichiers supprimés, revenir au Studio
                val resetResult = state.result != null && freed > 0L
                if (resetResult && previousDestinationBeforeSettings == StudioDestination.RESULT) {
                    previousDestinationBeforeSettings = StudioDestination.STUDIO
                }
                state.copy(
                    cacheSizeBytes = 0L,
                    result = if (resetResult) null else state.result,
                    snackbarMessage = msg
                )
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        optimizationJob?.cancel()
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val context = application.applicationContext
                    val cacheManager = CacheManager(context)
                    val mediaInfoReader = MediaInfoReader(context)
                    return StudioViewModel(
                        appContext = context,
                        settingsDataStore = SettingsDataStore(context),
                        cacheManager = cacheManager,
                        mediaInfoReader = mediaInfoReader,
                        videoOptimizer = VideoOptimizer(context, cacheManager, mediaInfoReader),
                        imageOptimizer = ImageOptimizer(context, cacheManager, mediaInfoReader),
                        whatsAppSharer = WhatsAppSharer(context)
                    ) as T
                }
            }
    }
}
