package com.juanvillota.eco.ui.now

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.juanvillota.eco.R
import com.juanvillota.eco.contract.EcoActions
import com.juanvillota.eco.contract.EcoStatus
import com.juanvillota.eco.contract.UiState
import com.juanvillota.eco.ui.EcoColors
import com.juanvillota.eco.ui.EcoMotionTokens
import com.juanvillota.eco.ui.EcoType
import com.juanvillota.eco.ui.NowDimens
import kotlinx.coroutines.delay

/**
 * The dock: a 48 dp context strip (status, transcript, timer, hands-free) and
 * a 116 dp row where the seal is always exactly centred between four quiet
 * glyph controls.
 */
@Composable
fun TalkDock(
    state: UiState,
    actions: EcoActions,
    latched: Boolean,
    cancelArmed: Boolean,
    onLatchChange: (Boolean) -> Unit,
    onCancelArmedChange: (Boolean) -> Unit,
    onCanceled: () -> Unit,
    onOpenComposer: () -> Unit,
    onOpenTools: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = EcoColors
    val listening = state.status == EcoStatus.LISTENING

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.ink900)
            .navigationBarsPadding()
            .semantics { isTraversalGroup = true },
    ) {
        HorizontalDivider(thickness = 1.dp, color = palette.hairline)
        Spacer(modifier = Modifier.size(NowDimens.DockTopGap))
        DockStrip(
            state = state,
            actions = actions,
            latched = latched,
            cancelArmed = cancelArmed,
            listening = listening,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = NowDimens.DockOrbRowHeight),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = NowDimens.DockHorizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(NowDimens.SideGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SideButton(
                    glyph = EcoGlyphs.Keyboard,
                    description = stringResource(R.string.now_tools_compose),
                    tag = "composer_toggle",
                    enabled = true,
                    onClick = onOpenComposer,
                )
                SideButton(
                    glyph = EcoGlyphs.Sliders,
                    description = stringResource(R.string.now_tools),
                    tag = "tools_toggle",
                    enabled = true,
                    onClick = onOpenTools,
                )
            }
            TalkOrb(
                state = state,
                actions = actions,
                latched = latched,
                onLatchChange = onLatchChange,
                onCancelArmedChange = onCancelArmedChange,
                onCanceled = onCanceled,
            )
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = NowDimens.DockHorizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(NowDimens.SideGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val repeatEnabled = state.answer.isNotBlank() ||
                    state.status == EcoStatus.SPEAKING
                SideButton(
                    glyph = EcoGlyphs.Repeat,
                    description = stringResource(R.string.now_repeat_description),
                    tag = "repeat_button",
                    enabled = repeatEnabled,
                    onClick = actions::onRepeat,
                )
                SideButton(
                    glyph = EcoGlyphs.Stop,
                    description = stringResource(R.string.now_stop_description),
                    tag = "stop_button",
                    enabled = listening || state.status == EcoStatus.SPEAKING,
                    onClick = actions::onStop,
                )
            }
        }
        Spacer(modifier = Modifier.size(NowDimens.DockBottomGap))
    }
}

@Composable
private fun SideButton(
    glyph: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tag: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = EcoColors
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(NowDimens.SideTouch)
            .testTag(tag)
            .semantics { contentDescription = description },
    ) {
        Icon(
            imageVector = glyph,
            contentDescription = null,
            tint = if (enabled) palette.paperDim else palette.paper.copy(alpha = 0.45f),
            modifier = Modifier.size(NowDimens.SideGlyph),
        )
    }
}

@Composable
private fun DockStrip(
    state: UiState,
    actions: EcoActions,
    latched: Boolean,
    cancelArmed: Boolean,
    listening: Boolean,
) {
    val palette = EcoColors
    val density = LocalDensity.current
    val effectiveScale = state.settings.textScale * density.fontScale
    val shortHint = effectiveScale > 1.8f
    var thinkingSlow by remember(state.status) { mutableStateOf(false) }
    LaunchedEffect(state.status) {
        if (state.status == EcoStatus.THINKING) {
            delay(4000)
            thinkingSlow = true
        }
    }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(listening) {
        elapsedSeconds = 0
        while (listening) {
            delay(1000)
            elapsedSeconds += 1
        }
    }

    val transcript = state.transcript.trim()
    val modelMissing = !state.llm.state.isReady
    val line = when {
        !state.permissions.microphone -> stringResource(R.string.now_err_mic)
        state.status == EcoStatus.ERROR -> stringResource(R.string.now_err_listen)
        cancelArmed -> stringResource(R.string.now_slide_cancel)
        listening && transcript.isNotBlank() -> transcript
        listening && latched -> stringResource(R.string.now_latched)
        listening -> stringResource(R.string.now_hold_active)
        state.status == EcoStatus.THINKING -> if (thinkingSlow) {
            stringResource(R.string.now_thinking_slow)
        } else {
            stringResource(R.string.now_thinking_active)
        }
        state.status == EcoStatus.SPEAKING -> stringResource(R.string.status_speaking)
        modelMissing -> stringResource(R.string.now_model_missing)
        state.statusDetail.isNotBlank() &&
            state.statusDetail != stringResource(R.string.status_ready) -> state.statusDetail
        shortHint -> stringResource(R.string.now_hint_hold_short)
        else -> stringResource(R.string.now_hint_hold)
    }
    val lineColor = when {
        !state.permissions.microphone -> palette.paperDim
        state.status == EcoStatus.ERROR -> palette.danger
        cancelArmed -> palette.amber
        listening -> palette.paper
        modelMissing -> palette.amber
        else -> palette.paperDim
    }
    val lineStyle = if (listening && transcript.isNotBlank()) {
        androidx.compose.material3.MaterialTheme.typography.bodyMedium
    } else {
        EcoType.bodyTight.copy(fontWeight = if (latched || cancelArmed) FontWeight.Medium else FontWeight.Normal)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = NowDimens.DockStripHeight)
            .padding(start = NowDimens.DockHorizontalPadding, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.status == EcoStatus.THINKING && !thinkingSlow) {
            ThinkingDots(color = palette.amber)
            Spacer(modifier = Modifier.width(2.dp))
        }
        Text(
            text = line,
            modifier = Modifier.weight(1f),
            style = lineStyle,
            color = lineColor,
            maxLines = if (listening) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (listening) {
            Text(
                text = formatElapsed(elapsedSeconds),
                style = EcoType.mono.copy(
                    fontSize = EcoType.stateWord.fontSize,
                    lineHeight = EcoType.stateWord.lineHeight,
                ),
                color = palette.paperDim,
                maxLines = 1,
            )
        }
        HandsFreeChip(
            enabled = state.handsFree,
            listening = listening,
            onToggle = actions::onHandsFreeToggle,
        )
    }
}

@Composable
private fun ThinkingDots(color: Color) {
    val motion = EcoMotionTokens
    val phase = if (!motion.reduce) {
        val transition = rememberInfiniteTransition(label = "thinkingDots")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "thinkingDotsPhase",
        )
        value
    } else {
        0f
    }
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(3) { index ->
            val distance = ((phase - index * 0.22f) % 1f).let { if (it < 0f) it + 1f else it }
            val alpha = if (motion.reduce) 0.5f else (1f - distance) * 0.8f + 0.2f
            Box(
                modifier = Modifier
                    .size(3.dp)
                    .alpha(alpha)
                    .background(color, CircleShape),
            )
        }
    }
}

@Composable
private fun HandsFreeChip(
    enabled: Boolean,
    listening: Boolean,
    onToggle: () -> Unit,
) {
    val palette = EcoColors
    val stateLabel = stringResource(if (enabled) R.string.state_on else R.string.state_off)
    val label = if (enabled) {
        stringResource(R.string.now_hands_free_on)
    } else {
        stringResource(R.string.now_hands_free)
    }
    val description = stringResource(R.string.now_hands_free) + ". " +
        stringResource(R.string.now_hands_free_description)
    val showLabel = !listening
    Box(
        modifier = Modifier
            .heightIn(min = NowDimens.DockStripHeight)
            .toggleable(
                value = enabled,
                role = Role.Switch,
                onValueChange = { onToggle() },
            )
            .semantics {
                contentDescription = description
                stateDescription = stateLabel
            }
            .testTag("hands_free_toggle"),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = NowDimens.HandsFreeChipHeight)
                .clip(RoundedCornerShape(999.dp))
                .then(
                    if (enabled) {
                        Modifier.background(palette.amber.copy(alpha = 0.12f))
                    } else {
                        Modifier
                    },
                )
                .border(
                    1.dp,
                    if (enabled) palette.amber.copy(alpha = 0.70f) else palette.border,
                    RoundedCornerShape(999.dp),
                )
                .padding(horizontal = if (showLabel) 10.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = EcoGlyphs.Hand,
                contentDescription = null,
                tint = if (enabled) palette.amber else palette.paperDim,
                modifier = Modifier.size(NowDimens.HandsFreeGlyph),
            )
            if (showLabel) {
                Text(
                    text = label,
                    style = EcoType.stateWord.copy(fontWeight = FontWeight.SemiBold),
                    color = if (enabled) palette.amber else palette.paperDim,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun formatElapsed(seconds: Int): String {
    val minutes = seconds / 60
    val rest = (seconds % 60).toString().padStart(2, '0')
    return "$minutes:$rest"
}
