package com.obstudio.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.obstudio.app.R
import com.obstudio.app.media.AudioMode
import com.obstudio.app.media.CustomVideoConfig
import com.obstudio.app.media.CustomVideoResolution
import com.obstudio.app.media.ImagePreset
import com.obstudio.app.media.VideoPreset
import com.obstudio.app.ui.theme.StudioAccent
import com.obstudio.app.ui.theme.StudioAccentSurface
import com.obstudio.app.ui.theme.StudioBorder
import com.obstudio.app.ui.theme.StudioObsidian
import com.obstudio.app.ui.theme.StudioSurface
import com.obstudio.app.ui.theme.StudioSurfaceElevated
import com.obstudio.app.ui.theme.StudioTextMuted
import com.obstudio.app.ui.theme.StudioTextPrimary
import com.obstudio.app.ui.theme.StudioTextSecondary
import kotlin.math.roundToInt

@Composable
fun VideoPresetSelector(
    selectedPreset: VideoPreset,
    customConfig: CustomVideoConfig,
    onPresetSelected: (VideoPreset) -> Unit,
    onCustomConfigChanged: (CustomVideoConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        StudioSectionHeader(title = stringResource(R.string.section_preset))
        Spacer(modifier = Modifier.height(10.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PresetChip(
                    title = stringResource(R.string.preset_video_master_status_title),
                    badge = stringResource(R.string.preset_recommended),
                    selected = selectedPreset == VideoPreset.STATUS_MASTER_HD,
                    onClick = { onPresetSelected(VideoPreset.STATUS_MASTER_HD) },
                    modifier = Modifier.weight(1f)
                )
                PresetChip(
                    title = stringResource(R.string.preset_video_fhd_title),
                    badge = stringResource(R.string.preset_badge_chat_hd),
                    selected = selectedPreset == VideoPreset.FULL_HD_PRO,
                    onClick = { onPresetSelected(VideoPreset.FULL_HD_PRO) },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PresetChip(
                    title = stringResource(R.string.preset_video_hd_title),
                    badge = stringResource(R.string.preset_badge_fast),
                    selected = selectedPreset == VideoPreset.HD_BALANCED,
                    onClick = { onPresetSelected(VideoPreset.HD_BALANCED) },
                    modifier = Modifier.weight(1f)
                )
                PresetChip(
                    title = stringResource(R.string.preset_video_custom_title),
                    badge = stringResource(R.string.preset_badge_manual),
                    selected = selectedPreset == VideoPreset.CUSTOM,
                    onClick = { onPresetSelected(VideoPreset.CUSTOM) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        val specDescription = when (selectedPreset) {
            VideoPreset.STATUS_MASTER_HD -> stringResource(R.string.preset_video_master_status_desc)
            VideoPreset.FULL_HD_PRO -> stringResource(R.string.preset_video_fhd_desc)
            VideoPreset.HD_BALANCED -> stringResource(R.string.preset_video_hd_desc)
            VideoPreset.CUSTOM -> stringResource(R.string.preset_video_custom_desc)
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = ProChipShape,
            color = StudioSurfaceElevated,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Text(
                text = specDescription,
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
            )
        }

        AnimatedVisibility(
            visible = selectedPreset == VideoPreset.CUSTOM,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            StudioCard(
                modifier = Modifier.padding(top = 10.dp),
                contentPadding = PaddingValues(14.dp)
            ) {
                // Résolution 720p / 1080p
                Text(
                    text = stringResource(R.string.custom_resolution_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioTextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SegmentedChoiceChip(
                        label = stringResource(R.string.custom_resolution_720p),
                        selected = customConfig.resolution == CustomVideoResolution.P720,
                        onClick = {
                            onCustomConfigChanged(customConfig.copy(resolution = CustomVideoResolution.P720))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    SegmentedChoiceChip(
                        label = stringResource(R.string.custom_resolution_1080p),
                        selected = customConfig.resolution == CustomVideoResolution.P1080,
                        onClick = {
                            onCustomConfigChanged(customConfig.copy(resolution = CustomVideoResolution.P1080))
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Débit vidéo 1 à 8 Mbps (permet de tester un mode ultra-léger < 3 Mo)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.custom_bitrate_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioTextPrimary
                    )
                    StudioTag(
                        text = stringResource(R.string.custom_bitrate_value, customConfig.bitrateMbps),
                        containerColor = StudioAccentSurface,
                        contentColor = StudioAccent
                    )
                }
                Slider(
                    value = customConfig.bitrateMbps,
                    onValueChange = { raw ->
                        val snapped = (raw * 2f).roundToInt() / 2f
                        onCustomConfigChanged(customConfig.copy(bitrateMbps = snapped.coerceIn(1f, 8f)))
                    },
                    valueRange = 1f..8f,
                    steps = 13,
                    colors = SliderDefaults.colors(
                        thumbColor = StudioAccent,
                        activeTrackColor = StudioAccent,
                        inactiveTrackColor = StudioBorder
                    )
                )

                if (customConfig.bitrateMbps <= 2.0f) {
                    Text(
                        text = stringResource(R.string.custom_bitrate_passthrough_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioAccent,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                // Cadence fixe 30 fps
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.custom_fps_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextSecondary
                    )
                    Text(
                        text = stringResource(R.string.custom_fps_value),
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioAccent
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Mode audio : Garder / Muet
                Text(
                    text = stringResource(R.string.custom_audio_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioTextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SegmentedChoiceChip(
                        label = stringResource(R.string.custom_audio_keep),
                        selected = customConfig.audioMode == AudioMode.KEEP,
                        onClick = {
                            onCustomConfigChanged(customConfig.copy(audioMode = AudioMode.KEEP))
                        },
                        icon = Icons.AutoMirrored.Outlined.VolumeUp,
                        modifier = Modifier.weight(1f)
                    )
                    SegmentedChoiceChip(
                        label = stringResource(R.string.custom_audio_mute),
                        selected = customConfig.audioMode == AudioMode.MUTE,
                        onClick = {
                            onCustomConfigChanged(customConfig.copy(audioMode = AudioMode.MUTE))
                        },
                        icon = Icons.AutoMirrored.Outlined.VolumeOff,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun ImagePresetSelector(
    selectedPreset: ImagePreset,
    onPresetSelected: (ImagePreset) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        StudioSectionHeader(title = stringResource(R.string.section_preset))
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PresetChip(
                title = stringResource(R.string.preset_image_standard_title),
                badge = stringResource(R.string.preset_recommended),
                selected = selectedPreset == ImagePreset.STANDARD_STATUS,
                onClick = { onPresetSelected(ImagePreset.STANDARD_STATUS) },
                modifier = Modifier.weight(1f)
            )
            PresetChip(
                title = stringResource(R.string.preset_image_hd_title),
                badge = "2560 px",
                selected = selectedPreset == ImagePreset.HD_WHATSAPP,
                onClick = { onPresetSelected(ImagePreset.HD_WHATSAPP) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        val specDescription = when (selectedPreset) {
            ImagePreset.STANDARD_STATUS -> stringResource(R.string.preset_image_standard_desc)
            ImagePreset.HD_WHATSAPP -> stringResource(R.string.preset_image_hd_desc)
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = ProChipShape,
            color = StudioSurfaceElevated,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Text(
                text = specDescription,
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
            )
        }
    }
}

@Composable
fun PresetChip(
    title: String,
    badge: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(64.dp)
            .clickable(onClick = onClick),
        shape = ProChipShape,
        color = if (selected) StudioAccentSurface else StudioSurface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) StudioAccent else StudioBorder
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) StudioAccent else StudioTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            if (badge != null) {
                Text(
                    text = badge.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) StudioTextPrimary else StudioTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = if (selected) stringResource(R.string.preset_active_state).uppercase() else " ",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) StudioTextPrimary else StudioTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SegmentedChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Surface(
        modifier = modifier
            .height(40.dp)
            .clickable(onClick = onClick),
        shape = ProChipShape,
        color = if (selected) StudioAccentSurface else StudioObsidian,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) StudioAccent else StudioBorder
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) StudioAccent else StudioTextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) StudioAccent else StudioTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
