package com.juanvillota.eco.ui.now

import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.juanvillota.eco.R
import com.juanvillota.eco.contract.EcoActions
import com.juanvillota.eco.contract.EcoStatus
import com.juanvillota.eco.contract.UiState
import com.juanvillota.eco.ui.EcoColors
import com.juanvillota.eco.ui.EcoMotionTokens
import com.juanvillota.eco.ui.EcoType
import com.juanvillota.eco.ui.NowDimens
import com.juanvillota.eco.ui.statusLabel

/**
 * Header: the wordmark (five taps open the advanced screen), the live status
 * pill and the camera toggle. No required configuration lives here.
 */
@Composable
fun NowHeader(
    state: UiState,
    actions: EcoActions,
    modifier: Modifier = Modifier,
) {
    val palette = EcoColors
    val description = stringResource(R.string.app_name) + ". " +
        stringResource(R.string.now_tools_privacy)
    var taps by remember { mutableIntStateOf(0) }
    var firstTapAt by remember { mutableLongStateOf(0L) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = NowDimens.HeaderMinHeight)
            .padding(horizontal = NowDimens.ScreenPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NowDimens.HeaderGap),
    ) {
        Column(
            modifier = Modifier
                .heightIn(min = NowDimens.WordmarkMinHeight)
                .testTag("now_title")
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            val now = SystemClock.elapsedRealtime()
                            if (now - firstTapAt > NowDimens.TapsWindowMs) {
                                firstTapAt = now
                                taps = 0
                            }
                            taps += 1
                            if (taps >= 5) {
                                taps = 0
                                firstTapAt = 0L
                                actions.onOpenAdvanced()
                            }
                        },
                    )
                }
                .semantics {
                    heading()
                    contentDescription = description
                },
            verticalArrangement = Arrangement.spacedBy(NowDimens.WordmarkGap),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(R.drawable.ic_launcher),
                    contentDescription = null,
                    modifier = Modifier
                        .size(NowDimens.HeaderLogo)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp)),
                )
                Text(
                    text = stringResource(R.string.app_name),
                    style = EcoType.wordmark,
                    color = palette.paper,
                )
            }
            Text(
                text = stringResource(R.string.now_local),
                style = EcoType.localLabel,
                color = palette.paperMute,
            )
        }
        StatusPill(status = state.status)
        Spacer(modifier = Modifier.weight(1f))
        IconButton(
            onClick = actions::onOpenAdvanced,
            modifier = Modifier
                .size(NowDimens.CameraToggleTouch)
                .testTag("settings_button")
                .semantics { contentDescription = "Ajustes" },
        ) {
            Icon(
                imageVector = EcoGlyphs.Sliders,
                contentDescription = null,
                tint = palette.paperDim,
                modifier = Modifier.size(NowDimens.CameraToggleGlyph),
            )
        }
        CameraToggle(
            active = state.cameraActive,
            onToggle = actions::onCameraToggle,
        )
    }
}

@Composable
private fun StatusPill(status: EcoStatus) {
    val palette = EcoColors
    val motion = EcoMotionTokens
    val label = statusLabel(status)
    val (dot, border, text) = when (status) {
        EcoStatus.READY -> Triple(palette.paperMute, palette.border, palette.paperDim)
        EcoStatus.LISTENING -> Triple(palette.amber, palette.amber.copy(alpha = 0.55f), palette.amber)
        EcoStatus.THINKING -> Triple(palette.amber.copy(alpha = 0.60f), palette.border, palette.amber.copy(alpha = 0.80f))
        EcoStatus.SPEAKING -> Triple(palette.amber, palette.amber.copy(alpha = 0.55f), palette.amber)
        EcoStatus.COUNTING -> Triple(palette.amber, palette.amber.copy(alpha = 0.55f), palette.amber)
        EcoStatus.ERROR -> Triple(palette.danger, palette.danger.copy(alpha = 0.55f), palette.danger)
    }
    val pulse = if (status == EcoStatus.LISTENING && !motion.reduce) {
        val transition = rememberInfiniteTransition(label = "statusPulse")
        val alpha by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "statusDotAlpha",
        )
        alpha
    } else {
        1f
    }
    val description = stringResource(R.string.status_label, label)

    Row(
        modifier = Modifier
            .testTag("status_text")
            .heightIn(min = NowDimens.StatusPillHeight)
            .clip(RoundedCornerShape999)
            .border(1.dp, border, RoundedCornerShape999)
            .padding(horizontal = NowDimens.StatusPillPadding)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NowDimens.StatusDotGap),
    ) {
        Box(
            modifier = Modifier
                .size(NowDimens.StatusDot)
                .graphicsLayer { this.alpha = pulse }
                .background(dot, CircleShape),
        )
        Text(
            text = label,
            style = EcoType.stateWord.copy(fontWeight = FontWeight.SemiBold),
            color = text,
            maxLines = 1,
        )
    }
}

private val RoundedCornerShape999 = androidx.compose.foundation.shape.RoundedCornerShape(999.dp)

@Composable
private fun CameraToggle(
    active: Boolean,
    onToggle: () -> Unit,
) {
    val palette = EcoColors
    val stateLabel = stringResource(if (active) R.string.state_on else R.string.state_off)
    val cameraLabel = stringResource(R.string.now_camera)
    Box(
        modifier = Modifier
            .size(NowDimens.CameraToggleTouch)
            .testTag("camera_toggle")
            .toggleable(
                value = active,
                role = Role.Switch,
                onValueChange = { onToggle() },
            )
            .semantics {
                contentDescription = cameraLabel
                stateDescription = stateLabel
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(NowDimens.CameraToggleCircle)
                .clip(CircleShape)
                .background(
                    if (active) palette.amber.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent,
                )
                .border(
                    1.dp,
                    if (active) palette.amber.copy(alpha = 0.70f) else palette.border,
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = EcoGlyphs.Camera,
                contentDescription = null,
                tint = if (active) palette.amber else palette.paperDim,
                modifier = Modifier.size(NowDimens.CameraToggleGlyph),
            )
        }
    }
}
