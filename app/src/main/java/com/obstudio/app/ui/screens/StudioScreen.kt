package com.obstudio.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.CropPortrait
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.obstudio.app.R
import com.obstudio.app.media.AutoSplitMode
import com.obstudio.app.media.CustomVideoConfig
import com.obstudio.app.media.ImagePreset
import com.obstudio.app.media.MediaGeometry
import com.obstudio.app.media.MediaType
import com.obstudio.app.media.VideoPreset
import com.obstudio.app.ui.components.HdTipCard
import com.obstudio.app.ui.components.ImagePresetSelector
import com.obstudio.app.ui.components.MediaPreviewCard
import com.obstudio.app.ui.components.ProButtonShape
import com.obstudio.app.ui.components.ProChipShape
import com.obstudio.app.ui.components.SegmentedChoiceChip
import com.obstudio.app.ui.components.StudioCard
import com.obstudio.app.ui.components.StudioErrorBanner
import com.obstudio.app.ui.components.StudioPrimaryButton
import com.obstudio.app.ui.components.StudioSectionHeader
import com.obstudio.app.ui.components.StudioTag
import com.obstudio.app.ui.components.VideoPresetSelector
import com.obstudio.app.ui.theme.StudioAccent
import com.obstudio.app.ui.theme.StudioAccentSurface
import com.obstudio.app.ui.theme.StudioBorder
import com.obstudio.app.ui.theme.StudioObsidian
import com.obstudio.app.ui.theme.StudioSurface
import com.obstudio.app.ui.theme.StudioSurfaceElevated
import com.obstudio.app.ui.theme.StudioTextMuted
import com.obstudio.app.ui.theme.StudioTextPrimary
import com.obstudio.app.ui.theme.StudioTextSecondary
import com.obstudio.app.viewmodel.StudioUiState

@Composable
fun StudioScreen(
    uiState: StudioUiState,
    onPickVideo: () -> Unit,
    onPickPhoto: () -> Unit,
    onVideoPresetSelected: (VideoPreset) -> Unit,
    onImagePresetSelected: (ImagePreset) -> Unit,
    onCustomVideoConfigChanged: (CustomVideoConfig) -> Unit,
    onCropTo9By16Changed: (Boolean) -> Unit,
    onAutoCropBlackBarsChanged: (Boolean) -> Unit,
    onEnableClarityFilterChanged: (Boolean) -> Unit,
    onSplitModeChanged: (AutoSplitMode) -> Unit,
    onStartOptimization: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val media = uiState.selectedMedia

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian)
    ) {
        // En-tête Studio
        StudioTopHeader(onOpenSettings = onOpenSettings)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AnimatedVisibility(
                visible = uiState.errorMessage != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                uiState.errorMessage?.let { msg ->
                    StudioErrorBanner(
                        message = msg,
                        onDismiss = onDismissError
                    )
                }
            }

            if (uiState.isReadingMedia) {
                StudioCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = StudioAccent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.processing_step_analyzing),
                            style = MaterialTheme.typography.bodyMedium,
                            color = StudioTextSecondary
                        )
                    }
                }
            } else if (media == null) {
                // Grande carte d'importation principale
                ImportHeroCard(
                    onPickVideo = onPickVideo,
                    onPickPhoto = onPickPhoto
                )
                HdTipCard(initiallyExpanded = false)
            } else {
                // Aperçu du média sélectionné + bouton pour changer
                MediaPreviewCard(
                    media = media,
                    onChangeMedia = {
                        if (media.mediaType == MediaType.VIDEO) onPickVideo() else onPickPhoto()
                    }
                )

                // Boutons rapides de changement de type (Vidéo / Photo)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactImportButton(
                        label = stringResource(R.string.action_pick_video),
                        icon = Icons.Outlined.VideoLibrary,
                        highlighted = media.mediaType == MediaType.VIDEO,
                        onClick = onPickVideo,
                        modifier = Modifier.weight(1f)
                    )
                    CompactImportButton(
                        label = stringResource(R.string.action_pick_photo),
                        icon = Icons.Outlined.PhotoLibrary,
                        highlighted = media.mediaType == MediaType.PHOTO,
                        onClick = onPickPhoto,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Sélecteur de preset selon le type
                when (media.mediaType) {
                    MediaType.VIDEO -> {
                        VideoPresetSelector(
                            selectedPreset = uiState.videoPreset,
                            customConfig = uiState.customVideoConfig,
                            onPresetSelected = onVideoPresetSelected,
                            onCustomConfigChanged = onCustomVideoConfigChanged
                        )
                    }

                    MediaType.PHOTO -> {
                        ImagePresetSelector(
                            selectedPreset = uiState.imagePreset,
                            onPresetSelected = onImagePresetSelected
                        )
                    }
                }

                // Options : Recadrage 9:16 et Découpage automatique (vidéo)
                StudioSectionHeader(title = stringResource(R.string.section_options))
                StudioCard(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CropPortrait,
                                contentDescription = null,
                                tint = StudioAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.option_crop_9_16_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = StudioTextPrimary
                                )
                                Text(
                                    text = if (media.mediaType == MediaType.VIDEO) {
                                        stringResource(R.string.option_crop_9_16_video_desc)
                                    } else {
                                        stringResource(R.string.option_crop_9_16_photo_desc)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudioTextSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Switch(
                            checked = uiState.cropTo9By16,
                            onCheckedChange = onCropTo9By16Changed,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = StudioObsidian,
                                checkedTrackColor = StudioAccent,
                                uncheckedThumbColor = StudioTextSecondary,
                                uncheckedTrackColor = StudioSurfaceElevated,
                                uncheckedBorderColor = StudioBorder
                            )
                        )
                    }

                    if (media.mediaType == MediaType.VIDEO) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 12.dp),
                            color = StudioBorder
                        )
                        StudioSwitchRow(
                            icon = Icons.Outlined.Crop,
                            title = stringResource(R.string.option_auto_crop_title),
                            description = stringResource(R.string.option_auto_crop_desc),
                            checked = uiState.autoCropBlackBars,
                            onCheckedChange = onAutoCropBlackBarsChanged
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 12.dp),
                            color = StudioBorder
                        )
                        StudioSwitchRow(
                            icon = Icons.Outlined.AutoFixHigh,
                            title = stringResource(R.string.option_clarity_filter_title),
                            description = stringResource(R.string.option_clarity_filter_desc),
                            checked = uiState.enableClarityFilter,
                            onCheckedChange = onEnableClarityFilterChanged
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 12.dp),
                            color = StudioBorder
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCut,
                                contentDescription = null,
                                tint = StudioAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.option_split_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = StudioTextPrimary
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SegmentedChoiceChip(
                                label = stringResource(R.string.option_split_off),
                                selected = uiState.splitMode == AutoSplitMode.OFF,
                                onClick = { onSplitModeChanged(AutoSplitMode.OFF) },
                                modifier = Modifier.weight(1f)
                            )
                            SegmentedChoiceChip(
                                label = stringResource(R.string.option_split_30s),
                                selected = uiState.splitMode == AutoSplitMode.SECONDS_30,
                                onClick = { onSplitModeChanged(AutoSplitMode.SECONDS_30) },
                                modifier = Modifier.weight(1f)
                            )
                            SegmentedChoiceChip(
                                label = stringResource(R.string.option_split_60s),
                                selected = uiState.splitMode == AutoSplitMode.SECONDS_60,
                                onClick = { onSplitModeChanged(AutoSplitMode.SECONDS_60) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (uiState.splitMode != AutoSplitMode.OFF) {
                            val segmentCount = MediaGeometry.computeVideoSegments(
                                durationMs = media.durationMs ?: 0L,
                                splitMode = uiState.splitMode
                            ).size
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (segmentCount > 1) {
                                    stringResource(R.string.option_split_preview, segmentCount)
                                } else {
                                    stringResource(R.string.option_split_not_needed)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (segmentCount > 1) StudioAccent else StudioTextMuted
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
            }
        }

        // Barre d'action fixe en bas dès qu'un média est chargé
        if (media != null && !uiState.isReadingMedia) {
            Surface(
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    StudioPrimaryButton(
                        text = if (media.mediaType == MediaType.VIDEO) {
                            stringResource(R.string.action_optimize_video)
                        } else {
                            stringResource(R.string.action_optimize_photo)
                        },
                        icon = Icons.Outlined.AutoAwesome,
                        onClick = onStartOptimization
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioTopHeader(onOpenSettings: () -> Unit) {
    Surface(
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Monogramme studio rectangulaire OB
                Surface(
                    shape = ProChipShape,
                    color = StudioAccentSurface,
                    border = BorderStroke(1.dp, StudioAccent)
                ) {
                    Text(
                        text = "OB",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Black,
                        color = StudioAccent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = StudioTextPrimary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = StudioAccent,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.badge_offline_adfree),
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextSecondary
                        )
                    }
                }
            }

            Surface(
                shape = ProChipShape,
                color = StudioSurfaceElevated,
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.cd_settings),
                        tint = StudioTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportHeroCard(
    onPickVideo: () -> Unit,
    onPickPhoto: () -> Unit
) {
    StudioCard(
        contentPadding = PaddingValues(18.dp),
        borderColor = StudioBorder
    ) {
        StudioTag(
            text = stringResource(R.string.badge_offline_adfree).uppercase(),
            containerColor = StudioAccentSurface,
            contentColor = StudioAccent
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = stringResource(R.string.studio_import_title),
            style = MaterialTheme.typography.headlineSmall,
            color = StudioTextPrimary
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(R.string.studio_import_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = StudioTextSecondary
        )

        Spacer(modifier = Modifier.height(20.dp))

        ImportActionTile(
            title = stringResource(R.string.action_pick_video),
            subtitle = stringResource(R.string.import_video_subtitle),
            icon = Icons.Outlined.VideoLibrary,
            isPrimary = true,
            onClick = onPickVideo
        )

        Spacer(modifier = Modifier.height(10.dp))

        ImportActionTile(
            title = stringResource(R.string.action_pick_photo),
            subtitle = stringResource(R.string.import_photo_subtitle),
            icon = Icons.Outlined.PhotoLibrary,
            isPrimary = false,
            onClick = onPickPhoto
        )
    }
}

@Composable
private fun ImportActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isPrimary: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = ProButtonShape,
        color = if (isPrimary) StudioAccentSurface else StudioSurfaceElevated,
        border = BorderStroke(
            width = if (isPrimary) 1.5.dp else 1.dp,
            color = if (isPrimary) StudioAccent else StudioBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = ProChipShape,
                color = if (isPrimary) StudioAccent else StudioSurface,
                border = BorderStroke(1.dp, if (isPrimary) StudioAccent else StudioBorder)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isPrimary) StudioObsidian else StudioAccent,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = StudioTextPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextSecondary
                )
            }
        }
    }
}

@Composable
private fun CompactImportButton(
    label: String,
    icon: ImageVector,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(40.dp)
            .clickable(onClick = onClick),
        shape = ProChipShape,
        color = if (highlighted) StudioSurfaceElevated else StudioSurface,
        border = BorderStroke(1.dp, if (highlighted) StudioAccent.copy(alpha = 0.6f) else StudioBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) StudioAccent else StudioTextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlighted) StudioTextPrimary else StudioTextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StudioSwitchRow(
    icon: ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = StudioAccent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioTextPrimary
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextSecondary
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = StudioObsidian,
                checkedTrackColor = StudioAccent,
                uncheckedThumbColor = StudioTextSecondary,
                uncheckedTrackColor = StudioSurfaceElevated,
                uncheckedBorderColor = StudioBorder
            )
        )
    }
}
