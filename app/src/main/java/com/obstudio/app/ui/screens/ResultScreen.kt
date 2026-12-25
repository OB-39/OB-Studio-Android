package com.obstudio.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.obstudio.app.R
import com.obstudio.app.media.FormatUtils
import com.obstudio.app.media.OptimizationResult
import com.obstudio.app.media.OptimizedOutputFile
import com.obstudio.app.media.WhatsAppTarget
import com.obstudio.app.share.WhatsAppAvailability
import com.obstudio.app.ui.components.HdTipCard
import com.obstudio.app.ui.components.ProChipShape
import com.obstudio.app.ui.components.StudioCard
import com.obstudio.app.ui.components.StudioPrimaryButton
import com.obstudio.app.ui.components.StudioSecondaryButton
import com.obstudio.app.ui.components.StudioSectionHeader
import com.obstudio.app.ui.components.StudioTag
import com.obstudio.app.ui.theme.StudioAccent
import com.obstudio.app.ui.theme.StudioAccentSurface
import com.obstudio.app.ui.theme.StudioAmber
import com.obstudio.app.ui.theme.StudioAmberSurface
import com.obstudio.app.ui.theme.StudioBorder
import com.obstudio.app.ui.theme.StudioObsidian
import com.obstudio.app.ui.theme.StudioSurface
import com.obstudio.app.ui.theme.StudioSurfaceElevated
import com.obstudio.app.ui.theme.StudioTextMuted
import com.obstudio.app.ui.theme.StudioTextPrimary
import com.obstudio.app.ui.theme.StudioTextSecondary

@Composable
fun ResultScreen(
    result: OptimizationResult,
    selectedSegmentIndex: Int,
    whatsAppAvailability: WhatsAppAvailability,
    preferredTarget: WhatsAppTarget,
    isSavingToGallery: Boolean,
    savedToGallery: Boolean,
    onSegmentSelected: (Int) -> Unit,
    onShareWhatsApp: (shareAll: Boolean) -> Unit,
    onShareWhatsAppBusiness: (shareAll: Boolean) -> Unit,
    onShareOther: () -> Unit,
    onSaveToGallery: () -> Unit,
    onNewMedia: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val safeIndex = selectedSegmentIndex.coerceIn(0, result.outputs.lastIndex)
    val activeOutput = result.outputs[safeIndex]
    val hasMultipleSegments = result.outputs.size > 1

    val savedPercent = FormatUtils.computeSavedPercent(
        beforeBytes = result.source.sizeBytes,
        afterBytes = result.totalOutputSizeBytes
    )
    val keptPercent = FormatUtils.computeKeptPercent(
        beforeBytes = result.source.sizeBytes,
        afterBytes = result.totalOutputSizeBytes
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian)
    ) {
        // En-tête Résultat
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
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = StudioAccent,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.result_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = StudioTextPrimary
                        )
                        Text(
                            text = result.presetLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioAccent
                        )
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

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Comparaison Avant -> Après
            BeforeAfterComparisonCard(
                beforeResolution = result.source.resolutionText,
                afterResolution = activeOutput.resolutionText,
                beforeSize = FormatUtils.formatFileSize(result.source.sizeBytes),
                afterSize = FormatUtils.formatFileSize(result.totalOutputSizeBytes),
                savedPercent = savedPercent,
                keptPercent = keptPercent,
                formatSummary = activeOutput.formatSummary,
                removedBlackBars = result.removedBlackBars,
                appliedClarityFilter = result.appliedClarityFilter,
                usedFallback = result.usedFallback
            )

            // 2. Aperçu du fichier optimisé (+ sélecteur de segments si découpe auto)
            OptimizedPreviewCard(
                activeOutput = activeOutput,
                allOutputs = result.outputs,
                selectedIndex = safeIndex,
                onSegmentSelected = onSegmentSelected
            )

            // 3. Actions de partage WhatsApp & Galerie
            val preferBusinessFirst = preferredTarget == WhatsAppTarget.WHATSAPP_BUSINESS ||
                (preferredTarget == WhatsAppTarget.AUTO &&
                    !whatsAppAvailability.isWhatsAppInstalled &&
                    whatsAppAvailability.isWhatsAppBusinessInstalled)

            if (preferBusinessFirst) {
                WhatsAppBusinessPrimaryButton(
                    installed = whatsAppAvailability.isWhatsAppBusinessInstalled,
                    onClick = { onShareWhatsAppBusiness(false) }
                )
                WhatsAppSecondaryButton(
                    installed = whatsAppAvailability.isWhatsAppInstalled,
                    onClick = { onShareWhatsApp(false) }
                )
            } else {
                WhatsAppPrimaryButton(
                    installed = whatsAppAvailability.isWhatsAppInstalled,
                    onClick = { onShareWhatsApp(false) }
                )
                WhatsAppBusinessSecondaryButton(
                    installed = whatsAppAvailability.isWhatsAppBusinessInstalled,
                    onClick = { onShareWhatsAppBusiness(false) }
                )
            }

            if (hasMultipleSegments) {
                StudioSecondaryButton(
                    text = stringResource(R.string.action_share_whatsapp_all, result.outputs.size),
                    icon = Icons.AutoMirrored.Outlined.Send,
                    accentBorder = StudioAccent.copy(alpha = 0.65f),
                    contentColor = StudioAccent,
                    onClick = {
                        if (preferBusinessFirst) {
                            onShareWhatsAppBusiness(true)
                        } else {
                            onShareWhatsApp(true)
                        }
                    }
                )
            }

            // Ligne Partager ailleurs + Enregistrer en galerie
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioSecondaryButton(
                    text = stringResource(R.string.action_share_other),
                    icon = Icons.Outlined.Share,
                    onClick = onShareOther,
                    modifier = Modifier.weight(1f)
                )

                if (isSavingToGallery) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = ProChipShape,
                        color = StudioSurfaceElevated,
                        border = BorderStroke(1.dp, StudioBorder)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                color = StudioAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else {
                    StudioSecondaryButton(
                        text = if (savedToGallery) {
                            stringResource(R.string.action_saved_gallery)
                        } else {
                            stringResource(R.string.action_save_gallery)
                        },
                        icon = if (savedToGallery) Icons.Outlined.DownloadDone else Icons.Outlined.SaveAlt,
                        accentBorder = if (savedToGallery) StudioAccent else StudioBorder,
                        contentColor = if (savedToGallery) StudioAccent else StudioTextPrimary,
                        onClick = onSaveToGallery,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 4. Mini-guide « Astuce HD » (déplié par défaut sur l'écran de résultat)
            HdTipCard(initiallyExpanded = true)

            // 5. Nouveau média
            StudioSecondaryButton(
                text = stringResource(R.string.action_new_media),
                icon = Icons.Outlined.AddPhotoAlternate,
                onClick = onNewMedia
            )

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BeforeAfterComparisonCard(
    beforeResolution: String,
    afterResolution: String,
    beforeSize: String,
    afterSize: String,
    savedPercent: Int,
    keptPercent: Int,
    formatSummary: String,
    removedBlackBars: Boolean,
    appliedClarityFilter: Boolean,
    usedFallback: Boolean
) {
    StudioCard(
        contentPadding = PaddingValues(16.dp),
        borderColor = StudioAccent.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${stringResource(R.string.result_before)} → ${stringResource(R.string.result_after)}",
                style = MaterialTheme.typography.labelMedium,
                color = StudioTextSecondary
            )

            val deltaBadgeText = if (savedPercent > 0) {
                stringResource(R.string.result_saved_percent, savedPercent)
            } else {
                stringResource(R.string.result_kept_percent, keptPercent)
            }
            StudioTag(
                text = deltaBadgeText,
                containerColor = StudioAccentSurface,
                contentColor = StudioAccent
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ComparisonColumn(
                header = stringResource(R.string.result_before),
                resolution = beforeResolution,
                sizeText = beforeSize,
                highlighted = false,
                modifier = Modifier.weight(1f)
            )

            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = null,
                tint = StudioAccent,
                modifier = Modifier.size(20.dp)
            )

            ComparisonColumn(
                header = stringResource(R.string.result_after),
                resolution = afterResolution,
                sizeText = afterSize,
                highlighted = true,
                modifier = Modifier.weight(1f)
            )
        }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 12.dp),
            color = StudioBorder
        )

        Text(
            text = stringResource(R.string.result_format_label).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = StudioTextMuted
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = formatSummary,
            style = MaterialTheme.typography.labelMedium,
            color = StudioTextPrimary
        )

        if (removedBlackBars || appliedClarityFilter || usedFallback) {
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (removedBlackBars) {
                    StudioTag(
                        text = stringResource(R.string.result_black_bars_removed),
                        containerColor = StudioAccentSurface,
                        contentColor = StudioAccent
                    )
                }
                if (appliedClarityFilter) {
                    StudioTag(
                        text = stringResource(R.string.result_clarity_applied),
                        containerColor = StudioAccentSurface,
                        contentColor = StudioAccent
                    )
                }
                if (usedFallback) {
                    StudioTag(
                        text = stringResource(R.string.result_fallback_used),
                        containerColor = StudioAmberSurface,
                        contentColor = StudioAmber
                    )
                }
            }
        }
    }
}

@Composable
private fun ComparisonColumn(
    header: String,
    resolution: String,
    sizeText: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = ProChipShape,
        color = if (highlighted) StudioAccentSurface.copy(alpha = 0.7f) else StudioSurfaceElevated,
        border = BorderStroke(1.dp, if (highlighted) StudioAccent.copy(alpha = 0.6f) else StudioBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = header,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlighted) StudioAccent else StudioTextMuted
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = sizeText,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = StudioTextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = resolution,
                style = MaterialTheme.typography.labelMedium,
                color = StudioTextSecondary
            )
        }
    }
}

@Composable
private fun OptimizedPreviewCard(
    activeOutput: OptimizedOutputFile,
    allOutputs: List<OptimizedOutputFile>,
    selectedIndex: Int,
    onSegmentSelected: (Int) -> Unit
) {
    val previewBitmap = remember(activeOutput.thumbnail) {
        activeOutput.thumbnail?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    StudioCard(contentPadding = PaddingValues(14.dp)) {
        if (allOutputs.size > 1) {
            StudioSectionHeader(
                title = stringResource(R.string.result_segments_title, allOutputs.size)
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                allOutputs.forEachIndexed { idx, segment ->
                    val selected = idx == selectedIndex
                    Surface(
                        modifier = Modifier.clickable { onSegmentSelected(idx) },
                        shape = ProChipShape,
                        color = if (selected) StudioAccentSurface else StudioSurfaceElevated,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) StudioAccent else StudioBorder
                        )
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                            Text(
                                text = stringResource(R.string.result_segment_chip, idx + 1),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) StudioAccent else StudioTextPrimary
                            )
                            Text(
                                text = buildString {
                                    segment.durationMs?.let { append(FormatUtils.formatDuration(it)).append(" · ") }
                                    append(FormatUtils.formatFileSize(segment.sizeBytes))
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        // Aperçu visuel centré dans un moniteur sombre
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp),
            shape = ProChipShape,
            color = StudioObsidian,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap,
                        contentDescription = stringResource(R.string.cd_result_preview),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(ProChipShape)
                    )
                }

                // Étiquette technique incrustée
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .background(StudioObsidian.copy(alpha = 0.85f), ProChipShape)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = activeOutput.resolutionText,
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioAccent
                    )
                    Text(
                        text = FormatUtils.formatFileSize(activeOutput.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextPrimary
                    )
                    activeOutput.durationMs?.let { dur ->
                        Text(
                            text = FormatUtils.formatDuration(dur),
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WhatsAppPrimaryButton(
    installed: Boolean,
    onClick: () -> Unit
) {
    if (installed) {
        StudioPrimaryButton(
            text = stringResource(R.string.action_share_whatsapp),
            icon = Icons.AutoMirrored.Outlined.Send,
            onClick = onClick
        )
    } else {
        StudioSecondaryButton(
            text = stringResource(R.string.action_share_whatsapp),
            icon = Icons.AutoMirrored.Outlined.Send,
            badgeText = stringResource(R.string.whatsapp_badge_not_installed),
            onClick = onClick
        )
    }
}

@Composable
private fun WhatsAppBusinessPrimaryButton(
    installed: Boolean,
    onClick: () -> Unit
) {
    if (installed) {
        StudioPrimaryButton(
            text = stringResource(R.string.action_share_whatsapp_business),
            icon = Icons.Outlined.Storefront,
            onClick = onClick
        )
    } else {
        StudioSecondaryButton(
            text = stringResource(R.string.action_share_whatsapp_business),
            icon = Icons.Outlined.Storefront,
            badgeText = stringResource(R.string.whatsapp_badge_not_installed),
            onClick = onClick
        )
    }
}

@Composable
private fun WhatsAppSecondaryButton(
    installed: Boolean,
    onClick: () -> Unit
) {
    StudioSecondaryButton(
        text = stringResource(R.string.action_share_whatsapp),
        icon = Icons.AutoMirrored.Outlined.Send,
        accentBorder = if (installed) StudioAccent.copy(alpha = 0.5f) else StudioBorder,
        badgeText = if (installed) null else stringResource(R.string.whatsapp_badge_not_installed),
        onClick = onClick
    )
}

@Composable
private fun WhatsAppBusinessSecondaryButton(
    installed: Boolean,
    onClick: () -> Unit
) {
    StudioSecondaryButton(
        text = stringResource(R.string.action_share_whatsapp_business),
        icon = Icons.Outlined.Storefront,
        accentBorder = if (installed) StudioAccent.copy(alpha = 0.5f) else StudioBorder,
        badgeText = if (installed) null else stringResource(R.string.whatsapp_badge_not_installed),
        onClick = onClick
    )
}
