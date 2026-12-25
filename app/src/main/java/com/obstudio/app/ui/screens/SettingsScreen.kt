package com.obstudio.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.obstudio.app.BuildConfig
import com.obstudio.app.R
import com.obstudio.app.data.UserSettings
import com.obstudio.app.media.FormatUtils
import com.obstudio.app.media.ImagePreset
import com.obstudio.app.media.VideoPreset
import com.obstudio.app.media.WhatsAppTarget
import com.obstudio.app.ui.components.ProChipShape
import com.obstudio.app.ui.components.SegmentedChoiceChip
import com.obstudio.app.ui.components.StudioCard
import com.obstudio.app.ui.components.StudioSecondaryButton
import com.obstudio.app.ui.components.StudioSectionHeader
import com.obstudio.app.ui.components.StudioTag
import com.obstudio.app.ui.theme.StudioAccent
import com.obstudio.app.ui.theme.StudioAccentSurface
import com.obstudio.app.ui.theme.StudioBorder
import com.obstudio.app.ui.theme.StudioCrimson
import com.obstudio.app.ui.theme.StudioObsidian
import com.obstudio.app.ui.theme.StudioSurface
import com.obstudio.app.ui.theme.StudioSurfaceElevated
import com.obstudio.app.ui.theme.StudioTextMuted
import com.obstudio.app.ui.theme.StudioTextPrimary
import com.obstudio.app.ui.theme.StudioTextSecondary

@Composable
fun SettingsScreen(
    settings: UserSettings,
    cacheSizeBytes: Long,
    onDefaultVideoPresetChange: (VideoPreset) -> Unit,
    onDefaultImagePresetChange: (ImagePreset) -> Unit,
    onPreferredWhatsAppTargetChange: (WhatsAppTarget) -> Unit,
    onClearCache: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian)
    ) {
        // Barre supérieure Réglages
        Surface(
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = ProChipShape,
                    color = StudioSurfaceElevated,
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = StudioTextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = StudioTextPrimary
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Préférences par défaut
            StudioSectionHeader(title = stringResource(R.string.settings_section_defaults))

            StudioCard(contentPadding = PaddingValues(14.dp)) {
                Text(
                    text = stringResource(R.string.settings_default_video_preset),
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioTextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SegmentedChoiceChip(
                            label = stringResource(R.string.preset_video_anti_throttle_short),
                            selected = settings.defaultVideoPreset == VideoPreset.STATUS_ANTI_THROTTLE,
                            onClick = { onDefaultVideoPresetChange(VideoPreset.STATUS_ANTI_THROTTLE) },
                            modifier = Modifier.weight(1f)
                        )
                        SegmentedChoiceChip(
                            label = stringResource(R.string.preset_video_fhd_title),
                            selected = settings.defaultVideoPreset == VideoPreset.FULL_HD_PRO,
                            onClick = { onDefaultVideoPresetChange(VideoPreset.FULL_HD_PRO) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SegmentedChoiceChip(
                            label = stringResource(R.string.preset_video_hd_title),
                            selected = settings.defaultVideoPreset == VideoPreset.HD_BALANCED,
                            onClick = { onDefaultVideoPresetChange(VideoPreset.HD_BALANCED) },
                            modifier = Modifier.weight(1f)
                        )
                        SegmentedChoiceChip(
                            label = stringResource(R.string.preset_video_custom_title),
                            selected = settings.defaultVideoPreset == VideoPreset.CUSTOM,
                            onClick = { onDefaultVideoPresetChange(VideoPreset.CUSTOM) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 14.dp),
                    color = StudioBorder
                )

                Text(
                    text = stringResource(R.string.settings_default_image_preset),
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioTextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SegmentedChoiceChip(
                        label = stringResource(R.string.preset_image_standard_title),
                        selected = settings.defaultImagePreset == ImagePreset.STANDARD_STATUS,
                        onClick = { onDefaultImagePresetChange(ImagePreset.STANDARD_STATUS) },
                        modifier = Modifier.weight(1f)
                    )
                    SegmentedChoiceChip(
                        label = stringResource(R.string.preset_image_hd_title),
                        selected = settings.defaultImagePreset == ImagePreset.HD_WHATSAPP,
                        onClick = { onDefaultImagePresetChange(ImagePreset.HD_WHATSAPP) },
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 14.dp),
                    color = StudioBorder
                )

                Text(
                    text = stringResource(R.string.settings_default_whatsapp),
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioTextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SegmentedChoiceChip(
                        label = stringResource(R.string.target_auto),
                        selected = settings.preferredWhatsAppTarget == WhatsAppTarget.AUTO,
                        onClick = { onPreferredWhatsAppTargetChange(WhatsAppTarget.AUTO) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SegmentedChoiceChip(
                            label = stringResource(R.string.target_whatsapp),
                            selected = settings.preferredWhatsAppTarget == WhatsAppTarget.WHATSAPP,
                            onClick = { onPreferredWhatsAppTargetChange(WhatsAppTarget.WHATSAPP) },
                            modifier = Modifier.weight(1f)
                        )
                        SegmentedChoiceChip(
                            label = stringResource(R.string.target_whatsapp_business),
                            selected = settings.preferredWhatsAppTarget == WhatsAppTarget.WHATSAPP_BUSINESS,
                            onClick = { onPreferredWhatsAppTargetChange(WhatsAppTarget.WHATSAPP_BUSINESS) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2. Stockage temporaire & Cache
            StudioSectionHeader(title = stringResource(R.string.settings_section_storage))

            StudioCard(contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_cache_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioTextPrimary
                    )
                    StudioTag(
                        text = stringResource(
                            R.string.settings_cache_value,
                            FormatUtils.formatFileSize(cacheSizeBytes)
                        ),
                        containerColor = StudioSurfaceElevated,
                        contentColor = StudioTextPrimary,
                        borderColor = StudioBorder
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                StudioSecondaryButton(
                    text = stringResource(R.string.action_clear_cache),
                    icon = Icons.Outlined.DeleteSweep,
                    accentBorder = if (cacheSizeBytes > 0L) StudioCrimson.copy(alpha = 0.6f) else StudioBorder,
                    contentColor = if (cacheSizeBytes > 0L) StudioCrimson else StudioTextSecondary,
                    onClick = onClearCache
                )
            }

            // 3. À propos & Confidentialité
            StudioSectionHeader(title = stringResource(R.string.settings_section_about))

            StudioCard(contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = StudioAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_privacy_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioTextPrimary
                        )
                    }
                    StudioTag(
                        text = "v${BuildConfig.VERSION_NAME}",
                        containerColor = StudioAccentSurface,
                        contentColor = StudioAccent
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.settings_privacy_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextSecondary
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = StudioBorder
                )

                Text(
                    text = stringResource(R.string.settings_engine_info),
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextMuted
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "${stringResource(R.string.settings_version_label)} : ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextMuted
                )
            }
        }
    }
}
