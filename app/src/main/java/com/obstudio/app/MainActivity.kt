package com.obstudio.app

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.obstudio.app.media.MediaType
import com.obstudio.app.ui.components.ProChipShape
import com.obstudio.app.ui.screens.ProcessingScreen
import com.obstudio.app.ui.screens.ResultScreen
import com.obstudio.app.ui.screens.SettingsScreen
import com.obstudio.app.ui.screens.StudioScreen
import com.obstudio.app.ui.theme.OBStudioTheme
import com.obstudio.app.ui.theme.StudioAccent
import com.obstudio.app.ui.theme.StudioObsidian
import com.obstudio.app.ui.theme.StudioSurfaceElevated
import com.obstudio.app.ui.theme.StudioTextPrimary
import com.obstudio.app.viewmodel.StudioDestination
import com.obstudio.app.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(0xFF0A0C10.toInt()),
            navigationBarStyle = SystemBarStyle.dark(0xFF0A0C10.toInt())
        )

        setContent {
            OBStudioTheme {
                val viewModel: StudioViewModel = viewModel(
                    factory = StudioViewModel.factory(application)
                )
                OBStudioAppRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun OBStudioAppRoot(viewModel: StudioViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Android Photo Picker natif : aucune permission de stockage requise
    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onMediaPicked(uri, MediaType.VIDEO)
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onMediaPicked(uri, MediaType.PHOTO)
        }
    }

    // Permission héritée uniquement sur Android 8/9 (API 26-28) pour sauvegarder en galerie
    val legacyWritePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onLegacyGalleryPermissionResult(granted)
    }

    LaunchedEffect(uiState.needsGalleryPermissionPrompt) {
        if (uiState.needsGalleryPermissionPrompt) {
            legacyWritePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeSnackbar()
        }
    }

    // Rafraîchit la détection WhatsApp / WhatsApp Business au retour dans l'application
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshWhatsAppAvailability()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = uiState.destination == StudioDestination.SETTINGS) {
        viewModel.closeSettings()
    }

    BackHandler(enabled = uiState.destination == StudioDestination.RESULT) {
        viewModel.resetForNewMedia()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = StudioObsidian,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = ProChipShape,
                    containerColor = StudioSurfaceElevated,
                    contentColor = StudioTextPrimary,
                    actionColor = StudioAccent
                )
            }
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = uiState.destination,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            transitionSpec = {
                fadeIn(animationSpec = tween(220)) togetherWith
                    fadeOut(animationSpec = tween(180))
            },
            label = "ob_studio_destination"
        ) { destination ->
            when (destination) {
                StudioDestination.STUDIO -> {
                    StudioScreen(
                        uiState = uiState,
                        onPickVideo = {
                            pickVideoLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        onPickPhoto = {
                            pickPhotoLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onVideoPresetSelected = viewModel::onVideoPresetSelected,
                        onImagePresetSelected = viewModel::onImagePresetSelected,
                        onCustomVideoConfigChanged = viewModel::onCustomVideoConfigChanged,
                        onCropTo9By16Changed = viewModel::onCropTo9By16Changed,
                        onAutoCropBlackBarsChanged = viewModel::onAutoCropBlackBarsChanged,
                        onEnableClarityFilterChanged = viewModel::onEnableClarityFilterChanged,
                        onSplitModeChanged = viewModel::onSplitModeChanged,
                        onStartOptimization = viewModel::startOptimization,
                        onOpenSettings = viewModel::openSettings,
                        onDismissError = viewModel::dismissError
                    )
                }

                StudioDestination.PROCESSING -> {
                    ProcessingScreen(
                        media = uiState.selectedMedia,
                        progress = uiState.progress,
                        onCancel = viewModel::cancelOptimization
                    )
                }

                StudioDestination.RESULT -> {
                    val result = uiState.result
                    if (result != null) {
                        ResultScreen(
                            result = result,
                            selectedSegmentIndex = uiState.selectedSegmentIndex,
                            whatsAppAvailability = uiState.whatsAppAvailability,
                            preferredTarget = uiState.settings.preferredWhatsAppTarget,
                            isSavingToGallery = uiState.isSavingToGallery,
                            savedToGallery = uiState.savedToGallery,
                            onSegmentSelected = viewModel::onSegmentSelected,
                            onShareWhatsApp = { shareAll ->
                                viewModel.shareCurrentToWhatsApp(
                                    activityContext = context,
                                    business = false,
                                    shareAllSegments = shareAll
                                )
                            },
                            onShareWhatsAppBusiness = { shareAll ->
                                viewModel.shareCurrentToWhatsApp(
                                    activityContext = context,
                                    business = true,
                                    shareAllSegments = shareAll
                                )
                            },
                            onShareOther = {
                                viewModel.shareCurrentWithChooser(activityContext = context)
                            },
                            onSaveToGallery = viewModel::saveResultToGallery,
                            onNewMedia = viewModel::resetForNewMedia,
                            onOpenSettings = viewModel::openSettings
                        )
                    }
                }

                StudioDestination.SETTINGS -> {
                    SettingsScreen(
                        settings = uiState.settings,
                        cacheSizeBytes = uiState.cacheSizeBytes,
                        onDefaultVideoPresetChange = viewModel::updateDefaultVideoPreset,
                        onDefaultImagePresetChange = viewModel::updateDefaultImagePreset,
                        onPreferredWhatsAppTargetChange = viewModel::updatePreferredWhatsAppTarget,
                        onClearCache = viewModel::clearCache,
                        onBack = viewModel::closeSettings
                    )
                }
            }
        }
    }
}
