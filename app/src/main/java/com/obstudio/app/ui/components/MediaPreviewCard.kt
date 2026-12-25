package com.obstudio.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.obstudio.app.R
import com.obstudio.app.media.FormatUtils
import com.obstudio.app.media.MediaSourceInfo
import com.obstudio.app.media.MediaType
import com.obstudio.app.ui.theme.StudioAccent
import com.obstudio.app.ui.theme.StudioAccentSurface
import com.obstudio.app.ui.theme.StudioAmber
import com.obstudio.app.ui.theme.StudioAmberSurface
import com.obstudio.app.ui.theme.StudioBorder
import com.obstudio.app.ui.theme.StudioObsidian
import com.obstudio.app.ui.theme.StudioSurfaceElevated
import com.obstudio.app.ui.theme.StudioTextMuted
import com.obstudio.app.ui.theme.StudioTextPrimary
import com.obstudio.app.ui.theme.StudioTextSecondary
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaPreviewCard(
    media: MediaSourceInfo,
    onChangeMedia: () -> Unit,
    modifier: Modifier = Modifier
) {
    val imageBitmap = remember(media.thumbnail) {
        media.thumbnail?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    StudioCard(
        modifier = modifier,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Cadre miniature rectangulaire façon moniteur de contrôle studio
            Surface(
                modifier = Modifier.size(width = 92.dp, height = 122.dp),
                shape = ProChipShape,
                color = StudioObsidian,
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (imageBitmap != null) {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = stringResource(R.string.cd_media_preview),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(ProChipShape)
                        )
                    } else {
                        Icon(
                            imageVector = if (media.mediaType == MediaType.VIDEO) {
                                Icons.Outlined.Videocam
                            } else {
                                Icons.Outlined.Image
                            },
                            contentDescription = null,
                            tint = StudioTextMuted,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    // Badge type en bas à gauche du viseur
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(5.dp)
                            .background(StudioObsidian.copy(alpha = 0.85f), ProTagShape)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (media.mediaType == MediaType.VIDEO) {
                                stringResource(R.string.media_type_video)
                            } else {
                                stringResource(R.string.media_type_photo)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioAccent
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = media.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onChangeMedia,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = null,
                            tint = StudioAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.action_change_media),
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioAccent
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Métriques techniques tabulaires
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricCell(
                        label = stringResource(R.string.label_resolution),
                        value = media.resolutionText,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCell(
                        label = stringResource(R.string.label_size),
                        value = FormatUtils.formatFileSize(media.sizeBytes),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (media.mediaType == MediaType.VIDEO) {
                        MetricCell(
                            label = stringResource(R.string.label_duration),
                            value = media.durationMs?.let { FormatUtils.formatDuration(it) } ?: "—",
                            modifier = Modifier.weight(1f)
                        )
                        MetricCell(
                            label = stringResource(R.string.label_fps),
                            value = media.fps?.let { "${it.roundToInt()} fps" } ?: "—",
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        MetricCell(
                            label = stringResource(R.string.label_ratio),
                            value = media.aspectLabel,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCell(
                            label = stringResource(R.string.label_definition),
                            value = if (media.megapixels >= 1f) {
                                String.format(Locale.FRANCE, "%.1f MP", media.megapixels)
                            } else {
                                "—"
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Badges de détection intelligente (4K, 60fps, HDR, haute définition)
        val hasTags = (media.mediaType == MediaType.VIDEO && (media.is4KOrAbove || media.isHighFps || media.isHdr)) ||
            (media.mediaType == MediaType.PHOTO && media.megapixels >= 24f)

        if (hasTags) {
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (media.mediaType == MediaType.VIDEO && media.is4KOrAbove) {
                    StudioTag(
                        text = stringResource(R.string.tag_4k_downscale),
                        containerColor = StudioAmberSurface,
                        contentColor = StudioAmber
                    )
                }
                if (media.mediaType == MediaType.VIDEO && media.isHighFps) {
                    StudioTag(
                        text = stringResource(R.string.tag_60fps_norm),
                        containerColor = StudioAmberSurface,
                        contentColor = StudioAmber
                    )
                }
                if (media.mediaType == MediaType.VIDEO && media.isHdr) {
                    StudioTag(
                        text = stringResource(R.string.tag_hdr_norm),
                        containerColor = StudioAmberSurface,
                        contentColor = StudioAmber
                    )
                }
                if (media.mediaType == MediaType.PHOTO && media.megapixels >= 24f) {
                    StudioTag(
                        text = "${stringResource(R.string.tag_high_mp)} · ${media.megapixels.roundToInt()} MP",
                        containerColor = StudioAccentSurface,
                        contentColor = StudioAccent
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = ProTagShape,
        color = StudioSurfaceElevated,
        border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextMuted,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = StudioTextPrimary,
                maxLines = 1
            )
        }
    }
}
