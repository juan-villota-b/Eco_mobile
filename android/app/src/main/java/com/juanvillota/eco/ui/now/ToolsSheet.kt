package com.juanvillota.eco.ui.now

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.juanvillota.eco.R
import com.juanvillota.eco.contract.EcoActions
import com.juanvillota.eco.contract.UiState
import com.juanvillota.eco.ui.EcoColors
import com.juanvillota.eco.ui.EcoMotionTokens
import com.juanvillota.eco.ui.EcoType
import com.juanvillota.eco.ui.NowDimens

/**
 * Tools sheet: samples, the composer entry, counting and the privacy footer.
 * Reached from the dock and dismissed by tapping outside; the hidden advanced
 * screen is not linked from here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsSheet(
    state: UiState,
    actions: EcoActions,
    onDismiss: () -> Unit,
    onOpenComposer: () -> Unit,
) {
    val palette = EcoColors
    val motion = EcoMotionTokens
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var samplesOpen by rememberSaveable { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (samplesOpen) 180f else 0f,
        animationSpec = tween(motion.millis(NowDimens.ExpandMs)),
        label = "samplesChevron",
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(
            topStart = NowDimens.SheetCorner,
            topEnd = NowDimens.SheetCorner,
        ),
        containerColor = palette.ink900,
        contentColor = palette.paper,
        scrimColor = Color.Black.copy(alpha = 0.55f),
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(NowDimens.DragHandleWidth, NowDimens.DragHandleHeight)
                        .background(palette.hairline, CircleShape),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.now_tools),
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                    style = androidx.compose.material3.MaterialTheme.typography.headlineMedium,
                    color = palette.paper,
                )
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.now_notice_close),
                        style = EcoType.stateWord.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.paperDim,
                    )
                }
            }
            Spacer(modifier = Modifier.size(4.dp))
            SheetRow(
                glyph = EcoGlyphs.Note,
                title = stringResource(R.string.now_tools_samples),
                onClick = { samplesOpen = !samplesOpen },
                trailing = {
                    Icon(
                        imageVector = EcoGlyphs.ChevronDown,
                        contentDescription = null,
                        tint = palette.paperDim,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer { rotationZ = chevronRotation },
                    )
                },
            )
            if (samplesOpen) {
                SampleRow(
                    tag = "sample_20000_sheet",
                    label = stringResource(R.string.now_sample_20000),
                    description = stringResource(R.string.sample_20000_description),
                    onClick = {
                        actions.onSample("samples/20000.jpg")
                        onDismiss()
                    },
                )
                SampleRow(
                    tag = "sample_10000_sheet",
                    label = stringResource(R.string.now_sample_10000),
                    description = stringResource(R.string.sample_10000_description),
                    onClick = {
                        actions.onSample("samples/10000.jpg")
                        onDismiss()
                    },
                )
                SampleRow(
                    tag = "sample_two_sheet",
                    label = stringResource(R.string.now_sample_two),
                    description = stringResource(R.string.sample_two_description),
                    onClick = {
                        actions.onSample("samples/dos-billetes.jpg")
                        onDismiss()
                    },
                )
            }
            SheetRow(
                glyph = EcoGlyphs.Keyboard,
                title = stringResource(R.string.now_tools_compose),
                onClick = onOpenComposer,
                tag = "composer_toggle_sheet",
                trailing = {
                    Icon(
                        imageVector = EcoGlyphs.ChevronDown,
                        contentDescription = null,
                        tint = palette.paperDim,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer { rotationZ = -90f },
                    )
                },
            )
            SheetRow(
                glyph = EcoGlyphs.Plus,
                title = if (state.count.counting) {
                    stringResource(R.string.now_tools_count_stop)
                } else {
                    stringResource(R.string.now_tools_count)
                },
                onClick = {
                    if (state.count.counting) actions.onCountStop() else actions.onCountStart()
                    onDismiss()
                },
            )
            if (state.count.counting) {
                SheetRow(
                    glyph = EcoGlyphs.Undo,
                    title = stringResource(R.string.now_tools_count_reset),
                    onClick = actions::onCountReset,
                )
            }
            Spacer(modifier = Modifier.size(16.dp))
            HorizontalDivider(thickness = 1.dp, color = palette.hairline)
            Spacer(modifier = Modifier.size(12.dp))
            Text(
                text = stringResource(R.string.now_tools_privacy),
                style = EcoType.stateWord,
                color = palette.paperMute,
            )
            if (state.appVersion.isNotBlank()) {
                Text(
                    text = stringResource(R.string.about_version, state.appVersion),
                    style = EcoType.monoSmall,
                    color = palette.paperMute.copy(alpha = 0.60f),
                )
            }
        }
    }
}

@Composable
private fun SheetRow(
    glyph: ImageVector,
    title: String,
    onClick: () -> Unit,
    tag: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = EcoColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = NowDimens.SheetRowHeight)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = glyph,
            contentDescription = null,
            tint = palette.paperDim,
            modifier = Modifier.size(NowDimens.SheetGlyph),
        )
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
            color = palette.paper,
        )
        trailing?.invoke()
    }
}

@Composable
private fun SampleRow(
    tag: String,
    label: String,
    description: String,
    onClick: () -> Unit,
) {
    val palette = EcoColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = NowDimens.SheetSampleRowHeight)
            .testTag(tag)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description }
            .padding(start = 40.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "├",
            style = EcoType.monoSmall,
            color = palette.hairline,
        )
        Icon(
            imageVector = EcoGlyphs.Note,
            contentDescription = null,
            tint = palette.paperDim,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = EcoType.stateWord,
            color = palette.paperDim,
        )
    }
}
