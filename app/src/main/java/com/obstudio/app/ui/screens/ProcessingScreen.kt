package com.obstudio.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.obstudio.app.R
import com.obstudio.app.media.FormatUtils
import com.obstudio.app.media.MediaSourceInfo
import com.obstudio.app.media.OptimizationProgress
import com.obstudio.app.ui.components.ProChipShape
import com.obstudio.app.ui.components.StudioCard
import com.obstudio.app.ui.components.StudioSecondaryButton
import com.obstudio.app.ui.components.StudioTag
import com.obstudio.app.ui.theme.StudioAccent
import com.obstudio.app.ui.theme.StudioAccentSurface
import com.obstudio.app.ui.theme.StudioAmber
import com.obstudio.app.ui.theme.StudioAmberSurface
import com.obstudio.app.ui.theme.StudioBorder
import com.obstudio.app.ui.theme.StudioCrimson
import com.obstudio.app.ui.theme.StudioObsidian
import com.obstudio.app.ui.theme.StudioSurfaceElevated
import com.obstudio.app.ui.theme.StudioTextMuted
import com.obstudio.app.ui.theme.StudioTextPrimary
import com.obstudio.app.ui.theme.StudioTextSecondary

@Composable
fun ProcessingScreen(
    media: MediaSourceInfo?,
    progress: OptimizationProgress?,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Empêche la mise en veille pendant un encodage matériel long
    KeepScreenOnEffect()

    val rawFraction = (progress?.fraction ?: 0f).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "ob_studio_progress"
    )
    val displayedPercent = progress?.percent ?: 0

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        StudioCard(
            contentPadding = PaddingValues(22.dp),
            borderColor = StudioBorder
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Memory,
                        contentDescription = null,
                        tint = StudioAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.processing_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = StudioTextPrimary
                    )
                }

                if ((progress?.totalSegments ?: 1) > 1) {
                    StudioTag(
                        text = "${progress?.currentSegment ?: 1}/${progress?.totalSegments ?: 1}",
                        containerColor = StudioAccentSurface,
                        contentColor = StudioAccent
                    )
                }
            }

            if (media != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${media.displayName} · ${media.resolutionText}",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextMuted,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.height(26.dp))

            // Affichage grand format du pourcentage façon console studio
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = "$displayedPercent %",
                    style = MaterialTheme.typography.displaySmall,
                    color = StudioAccent
                )
                val etaText = progress?.estimatedRemainingMs?.let { rem ->
                    if (rem > 0L) {
                        stringResource(R.string.processing_eta, FormatUtils.formatEta(rem))
                    } else {
                        null
                    }
                } ?: stringResource(R.string.processing_eta_calculating)

                Text(
                    text = etaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextSecondary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Barre de progression rectangulaire nette
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp),
                shape = ProChipShape,
                color = StudioSurfaceElevated,
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                LinearProgressIndicator(
                    progress = { animatedFraction },
                    modifier = Modifier.fillMaxSize(),
                    color = StudioAccent,
                    trackColor = StudioSurfaceElevated,
                    strokeCap = StrokeCap.Butt
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Étape en cours
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = ProChipShape,
                color = StudioSurfaceElevated,
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        tint = StudioAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = progress?.stageMessage
                            ?: stringResource(R.string.processing_step_analyzing),
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextPrimary
                    )
                }
            }

            if (progress?.usedFallback == true) {
                Spacer(modifier = Modifier.height(10.dp))
                StudioTag(
                    text = stringResource(R.string.processing_step_fallback),
                    containerColor = StudioAmberSurface,
                    contentColor = StudioAmber
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.processing_keep_screen_note),
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextMuted
            )

            Spacer(modifier = Modifier.height(22.dp))

            StudioSecondaryButton(
                text = stringResource(R.string.action_cancel),
                icon = Icons.Outlined.Close,
                accentBorder = StudioCrimson.copy(alpha = 0.65f),
                contentColor = StudioCrimson,
                onClick = onCancel
            )
        }
    }
}

@Composable
private fun KeepScreenOnEffect() {
    val context = LocalContext.current
    DisposableEffect(context) {
        val window = context.findActivity()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
