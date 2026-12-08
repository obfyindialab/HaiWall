package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.example.R
import com.example.data.WallpaperBitmapProcessor
import com.example.model.WallpaperApplyUiState
import com.example.model.WallpaperErrorReason
import com.example.model.WallpaperTarget
import kotlinx.coroutines.delay

private const val SUCCESS_AUTO_DISMISS_MS = 2_000L
private const val LARGE_FONT_SCALE_THRESHOLD = 1.4f
private const val PREVIEW_WIDTH_STANDARD_PX = 720
private const val PREVIEW_HEIGHT_STANDARD_PX = 1280
private const val PREVIEW_WIDTH_DATA_SAVER_PX = 360
private const val PREVIEW_HEIGHT_DATA_SAVER_PX = 640

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallpaperBottomSheet(
    imageUrl: String,
    imageLoader: ImageLoader,
    selectedTarget: WallpaperTarget,
    applyState: WallpaperApplyUiState,
    windowWidthSizeClass: WindowWidthSizeClass,
    isLowEnd: Boolean,
    isSlowOrMetered: Boolean,
    onTargetSelected: (WallpaperTarget) -> Unit,
    onApplyClick: () -> Unit,
    onRetryClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val systemReduceMotion = rememberAnimationsDisabled()
    // On low-end devices skip confetti and heavy spring/shake animations (keep simple fades).
    val skipHeavyAnimations = systemReduceMotion || isLowEnd
    val view = LocalView.current
    val density = LocalDensity.current

    // Keep the sheet height stable across Idle/Loading -> Success | Failed so it never jumps.
    var lockedContentHeightPx by remember { mutableIntStateOf(0) }
    val lockedMinHeight: Dp = with(density) { lockedContentHeightPx.toDp() }

    // Compact: full width. Medium / Expanded: centered sheet with max width 560 dp.
    val sheetMaxWidth = if (windowWidthSizeClass == WindowWidthSizeClass.Compact) {
        Dp.Unspecified
    } else {
        560.dp
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Haptics and 2-second auto-dismiss for Success
    LaunchedEffect(applyState) {
        when (applyState) {
            is WallpaperApplyUiState.Success -> {
                performConfirmHaptic(view)
                delay(SUCCESS_AUTO_DISMISS_MS)
                onDismiss()
            }

            is WallpaperApplyUiState.Failed -> {
                performRejectHaptic(view)
            }

            else -> Unit
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss, // Cancels in-flight apply work in MainViewModel
        sheetState = sheetState,
        sheetMaxWidth = sheetMaxWidth,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(width = 44.dp, height = 5.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)),
            )
        },
        modifier = Modifier.testTag("wallpaper_bottom_sheet"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 20.dp)
                .navigationBarsPadding(),
        ) {
            AnimatedContent(
                targetState = applyState,
                contentKey = { state ->
                    when (state) {
                        is WallpaperApplyUiState.Idle,
                        is WallpaperApplyUiState.Loading,
                        -> "form"
                        is WallpaperApplyUiState.Success -> "success"
                        is WallpaperApplyUiState.Failed -> "failed"
                    }
                },
                transitionSpec = {
                    if (systemReduceMotion) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        fadeIn(tween(durationMillis = 200)) togetherWith
                            fadeOut(tween(durationMillis = 150))
                    }
                },
                label = "wallpaper_sheet_apply_state",
            ) { state ->
                when (state) {
                    is WallpaperApplyUiState.Idle,
                    is WallpaperApplyUiState.Loading,
                    -> {
                        WallpaperFormContent(
                            imageUrl = imageUrl,
                            imageLoader = imageLoader,
                            selectedTarget = selectedTarget,
                            isApplying = state is WallpaperApplyUiState.Loading,
                            isLowEnd = isLowEnd,
                            isSlowOrMetered = isSlowOrMetered,
                            reduceMotion = systemReduceMotion,
                            onTargetSelected = onTargetSelected,
                            onApplyClick = onApplyClick,
                            onDismiss = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { size ->
                                    if (size.height > lockedContentHeightPx) {
                                        lockedContentHeightPx = size.height
                                    }
                                },
                        )
                    }

                    is WallpaperApplyUiState.Success -> {
                        WallpaperSuccessContent(
                            target = state.target,
                            reduceMotion = skipHeavyAnimations,
                            minHeight = lockedMinHeight,
                            onDoneClick = onDismiss,
                        )
                    }

                    is WallpaperApplyUiState.Failed -> {
                        WallpaperFailedContent(
                            reason = state.reason,
                            reduceMotion = skipHeavyAnimations,
                            minHeight = lockedMinHeight,
                            onTryAgainClick = onRetryClick,
                            onCloseClick = onDismiss,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WallpaperFormContent(
    imageUrl: String,
    imageLoader: ImageLoader,
    selectedTarget: WallpaperTarget,
    isApplying: Boolean,
    isLowEnd: Boolean,
    isSlowOrMetered: Boolean,
    reduceMotion: Boolean,
    onTargetSelected: (WallpaperTarget) -> Unit,
    onApplyClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val useVerticalTargetList = density.fontScale >= LARGE_FONT_SCALE_THRESHOLD
    val context = LocalContext.current

    // Decode a smaller preview on metered/slow links or low-end devices.
    val previewRequest = remember(imageUrl, isLowEnd, isSlowOrMetered, reduceMotion) {
        val useSmallPreview = isSlowOrMetered || isLowEnd
        val reqW = if (useSmallPreview) PREVIEW_WIDTH_DATA_SAVER_PX else PREVIEW_WIDTH_STANDARD_PX
        val reqH = if (useSmallPreview) PREVIEW_HEIGHT_DATA_SAVER_PX else PREVIEW_HEIGHT_STANDARD_PX
        ImageRequest.Builder(context)
            .data(imageUrl)
            .allowHardware(false)
            .bitmapConfig(WallpaperBitmapProcessor.preferredBitmapConfig(isLowEnd))
            .size(reqW, reqH)
            .scale(Scale.FILL)
            .diskCachePolicy(CachePolicy.DISABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .crossfade(!reduceMotion && !isLowEnd)
            .build()
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Header row with neo-brutalist yellow icon badge
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primary,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Wallpaper,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .padding(6.dp)
                        .size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.sheet_set_wallpaper_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(R.string.sheet_set_wallpaper_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(20.dp))

        // 9:16 ExtraLarge rounded preview with neo-brutalist offset shadow frame
        val previewShape = MaterialTheme.shapes.extraLarge
        Box(
            modifier = Modifier
                .height(264.dp)
                .aspectRatio(9f / 16f),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(x = 6.dp, y = 6.dp)
                    .clip(previewShape)
                    .background(MaterialTheme.colorScheme.secondary)
                    .border(2.dp, MaterialTheme.colorScheme.outline, previewShape),
            )

            SubcomposeAsyncImage(
                model = previewRequest,
                imageLoader = imageLoader,
                contentDescription = stringResource(R.string.sheet_preview_content_description),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(previewShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(2.5.dp, MaterialTheme.colorScheme.outline, previewShape)
                    .testTag("wallpaper_preview_image"),
                loading = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 3.dp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
                error = {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BrokenImage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.sheet_preview_error),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                },
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = stringResource(R.string.sheet_target_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
        )

        val targets = WallpaperTarget.entries
        if (useVerticalTargetList) {
            // Prevents label truncation at large accessibility font scales (up to 200%)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                targets.forEach { target ->
                    val isSelected = target == selectedTarget
                    val containerColor = if (isSelected) {
                        targetAccentColor(target)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    }
                    val contentColor = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isApplying) containerColor.copy(alpha = 0.6f) else containerColor,
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .selectable(
                                selected = isSelected,
                                enabled = !isApplying,
                                role = Role.RadioButton,
                                onClick = { onTargetSelected(target) },
                            )
                            .testTag("target_option_${target.name.lowercase()}"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Icon(
                                imageVector = targetIcon(target, isSelected),
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(target.labelRes),
                                style = MaterialTheme.typography.titleSmall,
                                color = contentColor,
                                modifier = Modifier.weight(1f),
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = contentColor,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            ) {
                targets.forEachIndexed { index, target ->
                    val isSelected = target == selectedTarget
                    SegmentedButton(
                        selected = isSelected,
                        onClick = { onTargetSelected(target) },
                        enabled = !isApplying,
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = targets.size,
                            baseShape = MaterialTheme.shapes.medium,
                        ),
                        border = SegmentedButtonDefaults.borderStroke(
                            color = MaterialTheme.colorScheme.outline,
                            width = 2.dp,
                        ),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = targetAccentColor(target),
                            activeContentColor = MaterialTheme.colorScheme.onPrimary,
                            inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            inactiveContentColor = MaterialTheme.colorScheme.onSurface,
                            disabledActiveContainerColor = targetAccentColor(target).copy(alpha = 0.55f),
                            disabledActiveContentColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f),
                            disabledInactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f),
                            disabledInactiveContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                        ),
                        icon = {
                            Icon(
                                imageVector = targetIcon(target, isSelected),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("target_option_${target.name.lowercase()}"),
                    ) {
                        Text(
                            text = stringResource(target.labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        NeoBrutalistPrimaryButton(
            onClick = onApplyClick,
            enabled = !isApplying,
            testTag = "apply_wallpaper_button",
        ) {
            AnimatedContent(
                targetState = isApplying,
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        fadeIn() togetherWith fadeOut()
                    }
                },
                label = "apply_button_content",
            ) { applying ->
                if (applying) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.action_applying),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_apply),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Always enabled so the user can cancel in-flight wallpaper downloads cleanly.
        TextButton(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("cancel_wallpaper_button"),
        ) {
            Text(
                text = stringResource(R.string.action_cancel),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun WallpaperSuccessContent(
    target: WallpaperTarget,
    reduceMotion: Boolean,
    minHeight: Dp,
    onDoneClick: () -> Unit,
) {
    val title = stringResource(R.string.wallpaper_applied_title)
    val subtitle = stringResource(target.appliedSubtitleRes)
    val announcement = "$title $subtitle"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .testTag("wallpaper_success_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = announcement
                },
        ) {
            AnimatedSuccessBadge(
                reduceMotion = reduceMotion,
                iconContentDescription = stringResource(R.string.wallpaper_applied_icon_cd),
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            NeoBrutalistPrimaryButton(
                onClick = onDoneClick,
                enabled = true,
                testTag = "done_wallpaper_button",
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_done),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(modifier = Modifier.height(58.dp))
        }
    }
}

@Composable
private fun WallpaperFailedContent(
    reason: WallpaperErrorReason,
    reduceMotion: Boolean,
    minHeight: Dp,
    onTryAgainClick: () -> Unit,
    onCloseClick: () -> Unit,
) {
    val title = stringResource(R.string.wallpaper_failed_title)
    val reasonText = stringResource(reason.messageRes)
    val announcement = "$title. $reasonText"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .testTag("wallpaper_failed_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Assertive
                    contentDescription = announcement
                },
        ) {
            AnimatedFailureBadge(
                reduceMotion = reduceMotion,
                iconContentDescription = stringResource(R.string.wallpaper_failed_icon_cd),
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = reasonText,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            NeoBrutalistPrimaryButton(
                onClick = onTryAgainClick,
                enabled = true,
                testTag = "retry_wallpaper_button",
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_try_again),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            TextButton(
                onClick = onCloseClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("close_wallpaper_button"),
            ) {
                Text(
                    text = stringResource(R.string.action_close),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun NeoBrutalistPrimaryButton(
    onClick: () -> Unit,
    enabled: Boolean,
    testTag: String,
    content: @Composable () -> Unit,
) {
    val buttonShape = MaterialTheme.shapes.medium
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 3.dp, y = 4.dp)
                .clip(buttonShape)
                .background(MaterialTheme.colorScheme.outline),
        )
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = buttonShape,
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                disabledContentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .testTag(testTag),
        ) {
            content()
        }
    }
}

@Composable
private fun targetAccentColor(target: WallpaperTarget) = when (target) {
    WallpaperTarget.HOME -> MaterialTheme.colorScheme.secondary
    WallpaperTarget.LOCK -> MaterialTheme.colorScheme.tertiary
    WallpaperTarget.BOTH -> MaterialTheme.colorScheme.primary
}

private fun targetIcon(target: WallpaperTarget, selected: Boolean): ImageVector {
    return when (target) {
        WallpaperTarget.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
        WallpaperTarget.LOCK -> if (selected) Icons.Rounded.Lock else Icons.Outlined.Lock
        WallpaperTarget.BOTH -> if (selected) Icons.Rounded.Smartphone else Icons.Outlined.Smartphone
    }
}
