package com.juanvillota.eco.ui.now

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.juanvillota.eco.R
import com.juanvillota.eco.contract.EcoActions
import com.juanvillota.eco.contract.EcoStatus
import com.juanvillota.eco.contract.UiState
import com.juanvillota.eco.ui.EcoColors
import com.juanvillota.eco.ui.EcoMotionTokens
import com.juanvillota.eco.ui.NowDimens
import com.juanvillota.eco.ui.statusLabel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The struck seal: the only filled object on the screen. Hold = capture,
 * release = send, a short tap latches, a slide up cancels. TalkBack gets the
 * same behaviour through click/long-click and three custom actions, so holding
 * is never the only path.
 */
@Composable
fun TalkOrb(
    state: UiState,
    actions: EcoActions,
    latched: Boolean,
    onLatchChange: (Boolean) -> Unit,
    onCancelArmedChange: (Boolean) -> Unit,
    onTalkInteraction: () -> Unit,
    onCanceled: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = EcoColors
    val motion = EcoMotionTokens
    val density = androidx.compose.ui.platform.LocalDensity.current
    val view = LocalView.current
    val listening = state.status == EcoStatus.LISTENING
    val thinking = state.status == EcoStatus.THINKING
    val speaking = state.status == EcoStatus.SPEAKING
    val error = state.status == EcoStatus.ERROR
    val noMic = !state.permissions.microphone

    val listeningState = rememberUpdatedState(listening)
    val latchedState = rememberUpdatedState(latched)
    val actionsState = rememberUpdatedState(actions)
    val interactionState = rememberUpdatedState(onTalkInteraction)
    val latchState = rememberUpdatedState(onLatchChange)
    val armedState = rememberUpdatedState(onCancelArmedChange)
    val canceledState = rememberUpdatedState(onCanceled)

    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) motion.pressScale else 1f,
        animationSpec = tween(NowDimens.PressMs),
        label = "sealPressScale",
    )

    val talkLabel = stringResource(R.string.now_a11y_talk)
    val listenLabel = stringResource(R.string.now_a11y_listen)
    val finishLabel = stringResource(R.string.now_a11y_finish)
    val cancelLabel = stringResource(R.string.now_a11y_cancel)
    val stateWord = if (noMic) {
        stringResource(R.string.now_state_no_mic)
    } else {
        statusLabel(state.status)
    }

    fun haptic(constant: Int) {
        view.performHapticFeedback(constant)
    }

    Box(
        modifier = modifier
            .size(NowDimens.SealHalo)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.Center,
    ) {
        Halo(Modifier.fillMaxSize())

        StateRing(
            modifier = Modifier.fillMaxSize(),
            listening = listening,
            thinking = thinking,
            speaking = speaking,
            error = error,
            level = state.asrLevel,
            latched = latched,
            pressed = pressed,
        )

        Disc(
            state = state,
            pressed = pressed,
            listening = listening,
            thinking = thinking,
            speaking = speaking,
            error = error,
            noMic = noMic,
        )

        Box(
            modifier = Modifier
                .size(NowDimens.SealTouch)
                .testTag("talk_button")
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        interactionState.value()
                        val startedAt = SystemClock.uptimeMillis()
                        val alreadyListening = listeningState.value || latchedState.value
                        pressed = true
                        if (!alreadyListening) {
                            actionsState.value.onTalkStart()
                            haptic(
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    HapticFeedbackConstants.CONFIRM
                                } else {
                                    HapticFeedbackConstants.LONG_PRESS
                                },
                            )
                        }
                        var hintArmed = false
                        var cancelArmed = false
                        val armPx = NowDimens.CancelArmThreshold.toPx()
                        val cancelPx = NowDimens.CancelDragThreshold.toPx()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val dragUp = down.position.y - change.position.y
                            if (!hintArmed && dragUp >= armPx) {
                                hintArmed = true
                                armedState.value(true)
                            } else if (hintArmed && dragUp < armPx) {
                                hintArmed = false
                                armedState.value(false)
                            }
                            if (!cancelArmed && dragUp >= cancelPx) {
                                cancelArmed = true
                                haptic(HapticFeedbackConstants.CLOCK_TICK)
                            } else if (cancelArmed && dragUp < cancelPx) {
                                cancelArmed = false
                            }
                            change.consume()
                        }
                        pressed = false
                        armedState.value(false)
                        val heldMs = SystemClock.uptimeMillis() - startedAt
                        when {
                            cancelArmed -> {
                                actionsState.value.onTalkCancel()
                                latchState.value(false)
                                canceledState.value()
                                haptic(
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        HapticFeedbackConstants.REJECT
                                    } else {
                                        HapticFeedbackConstants.LONG_PRESS
                                    },
                                )
                            }
                            alreadyListening -> {
                                actionsState.value.onTalkStop()
                                latchState.value(false)
                            }
                            heldMs < NowDimens.TapLatchMs -> {
                                // Sub-260 ms tap latches: capture continues and
                                // the next tap finalizes.
                                latchState.value(true)
                            }
                            else -> {
                                actionsState.value.onTalkStop()
                                latchState.value(false)
                            }
                        }
                    }
                }
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = talkLabel
                    stateDescription = stateWord
                    onClick(label = listenLabel) {
                        if (listeningState.value || latchedState.value) {
                            actionsState.value.onTalkStop()
                            latchState.value(false)
                        } else {
                            interactionState.value()
                            actionsState.value.onTalkStart()
                            latchState.value(true)
                        }
                        true
                    }
                    onLongClick(label = listenLabel) {
                        interactionState.value()
                        if (!listeningState.value) actionsState.value.onTalkStart()
                        latchState.value(true)
                        true
                    }
                    customActions = listOf(
                        CustomAccessibilityAction(listenLabel) {
                            interactionState.value()
                            if (!listeningState.value) actionsState.value.onTalkStart()
                            latchState.value(true)
                            true
                        },
                        CustomAccessibilityAction(finishLabel) {
                            actionsState.value.onTalkStop()
                            latchState.value(false)
                            true
                        },
                        CustomAccessibilityAction(cancelLabel) {
                            actionsState.value.onTalkCancel()
                            latchState.value(false)
                            canceledState.value()
                            true
                        },
                    )
                },
        )
    }
}

/** Static engraved rosette: ring 3 plus 36 radial ticks. */
@Composable
private fun Halo(modifier: Modifier = Modifier) {
    val palette = EcoColors
    Canvas(modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = NowDimens.SealGuillocheRadius.toPx()
        drawCircle(
            color = palette.amber.copy(alpha = 0.18f),
            radius = radius,
            center = center,
            style = Stroke(width = 1.dp.toPx()),
        )
        val tickColor = palette.amber.copy(alpha = 0.08f)
        val tickLength = NowDimens.SealTickLength.toPx()
        val count = NowDimens.SealTickCount
        for (i in 0 until count) {
            val angle = (2.0 * PI * i / count).toFloat()
            val start = Offset(
                center.x + (radius - tickLength) * cos(angle),
                center.y + (radius - tickLength) * sin(angle),
            )
            val end = Offset(
                center.x + radius * cos(angle),
                center.y + radius * sin(angle),
            )
            drawLine(tickColor, start, end, strokeWidth = 1.dp.toPx())
        }
    }
}

/** The ring that tells the state without color alone: contour, orbit or beads. */
@Composable
private fun StateRing(
    modifier: Modifier,
    listening: Boolean,
    thinking: Boolean,
    speaking: Boolean,
    error: Boolean,
    level: Float,
    latched: Boolean,
    pressed: Boolean,
) {
    val palette = EcoColors
    val motion = EcoMotionTokens
    val density = androidx.compose.ui.platform.LocalDensity.current
    val radiusPx = with(density) { NowDimens.SealRingRadius.toPx() }

    val rawLevel = level.coerceIn(0f, 1f)
    val gated = ((rawLevel - 0.08f) / 0.92f).coerceIn(0f, 1f)
    val smoothed = remember { Animatable(0f) }
    LaunchedEffect(gated, motion.reduce) {
        if (motion.reduce) smoothed.snapTo(gated) else smoothed.animateTo(gated, tween(NowDimens.LevelSmoothMs))
    }

    val contourPhase = if (listening && !motion.reduce) {
        val transition = rememberInfiniteTransition(label = "contour")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(6000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "contourPhase",
        )
        phase
    } else {
        0f
    }
    val latchScale = if (latched && !motion.reduce) {
        val transition = rememberInfiniteTransition(label = "latch")
        val factor by transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.02f,
            animationSpec = infiniteRepeatable(
                animation = tween(NowDimens.LatchMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "latchScale",
        )
        factor
    } else {
        1f
    }
    val orbitPhase = if (thinking && !motion.reduce) {
        val transition = rememberInfiniteTransition(label = "orbit")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(NowDimens.OrbitMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "orbitPhase",
        )
        phase
    } else {
        -PI.toFloat() / 2f
    }
    val speakingPhase = if (speaking && !motion.reduce) {
        val transition = rememberInfiniteTransition(label = "speaking")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(NowDimens.SpeakingRingMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "speakingPhase",
        )
        phase
    } else {
        0f
    }

    Canvas(modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        when {
            error -> {
                drawArc(
                    color = palette.danger,
                    startAngle = 45f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = Offset(center.x - radiusPx, center.y - radiusPx),
                    size = androidx.compose.ui.geometry.Size(radiusPx * 2, radiusPx * 2),
                    style = Stroke(width = NowDimens.SealRingStroke.toPx(), cap = StrokeCap.Round),
                )
            }
            listening -> {
                val amplitude = smoothed.value
                val t = contourPhase / ((2.0 * PI).toFloat()) * 6f
                val breath = 0.06f * sin((2.0 * PI * 0.6 * t).toFloat())
                val level = amplitude
                val path = Path()
                val points = 72
                for (i in 0..points) {
                    val theta = (2.0 * PI * i / points).toFloat()
                    val modulation = if (level > 0.01f) {
                        level * (0.06f * sin(3f * theta + 2.1f * t) +
                            0.035f * sin(5f * theta - 1.3f * t))
                    } else {
                        breath
                    }
                    val radius = radiusPx * latchScale * (1f + modulation)
                    val x = center.x + radius * cos(theta)
                    val y = center.y + radius * sin(theta)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(
                    path = path,
                    color = palette.amber.copy(alpha = 0.12f),
                    style = Stroke(width = NowDimens.SealRingGlow.toPx()),
                )
                drawPath(
                    path = path,
                    color = palette.amber.copy(alpha = 0.90f),
                    style = Stroke(width = NowDimens.SealRingStroke.toPx(), cap = StrokeCap.Round),
                )
            }
            thinking -> {
                drawCircle(
                    color = palette.amber.copy(alpha = 0.30f),
                    radius = radiusPx,
                    center = center,
                    style = Stroke(width = NowDimens.SealRingStroke.toPx()),
                )
                drawArc(
                    color = palette.amber.copy(alpha = 0.45f),
                    startAngle = Math.toDegrees(orbitPhase.toDouble()).toFloat(),
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(center.x - radiusPx, center.y - radiusPx),
                    size = androidx.compose.ui.geometry.Size(radiusPx * 2, radiusPx * 2),
                    style = Stroke(width = NowDimens.SealRingStroke.toPx(), cap = StrokeCap.Round),
                )
                val bead = Offset(
                    center.x + radiusPx * cos(orbitPhase),
                    center.y + radiusPx * sin(orbitPhase),
                )
                drawCircle(palette.amber, 3.dp.toPx(), bead)
            }
            speaking -> {
                if (motion.reduce) {
                    drawCircle(
                        palette.amber.copy(alpha = 0.30f),
                        48.dp.toPx(),
                        center,
                        style = Stroke(NowDimens.SealRingStroke.toPx()),
                    )
                    drawCircle(
                        palette.amber.copy(alpha = 0.15f),
                        54.dp.toPx(),
                        center,
                        style = Stroke(NowDimens.SealRingStroke.toPx()),
                    )
                } else {
                    for (i in 0..2) {
                        val p = ((speakingPhase + i / 3f) % 1f)
                        val radius = 46.dp.toPx() + (58.dp.toPx() - 46.dp.toPx()) * p
                        drawCircle(
                            color = palette.amber.copy(alpha = 0.50f * (1f - p)),
                            radius = radius,
                            center = center,
                            style = Stroke(width = NowDimens.SealRingStroke.toPx()),
                        )
                    }
                }
            }
            else -> {
                val idleRadius = radiusPx * latchScale
                drawCircle(
                    color = palette.amber.copy(alpha = if (pressed) 0.90f else 0.55f),
                    radius = idleRadius,
                    center = center,
                    style = Stroke(width = NowDimens.SealRingStroke.toPx()),
                )
            }
        }
    }
}

private enum class OrbGlyph { Mic, Bars, Thinking, Speaking }

@Composable
private fun Disc(
    state: UiState,
    pressed: Boolean,
    listening: Boolean,
    thinking: Boolean,
    speaking: Boolean,
    error: Boolean,
    noMic: Boolean,
) {
    val palette = EcoColors
    val motion = EcoMotionTokens
    val hairlineWidth by animateDpAsState(
        targetValue = if (pressed) 2.dp else 1.dp,
        animationSpec = tween(if (motion.reduce) 0 else 160),
        label = "sealHairline",
    )
    val glyph = when {
        thinking -> OrbGlyph.Thinking
        speaking -> OrbGlyph.Speaking
        listening || pressed -> OrbGlyph.Bars
        else -> OrbGlyph.Mic
    }
    val dim = when {
        error -> 0.60f
        thinking || speaking -> 0.30f
        noMic -> 0.60f
        else -> 0f
    }
    Box(
        modifier = Modifier
            .size(NowDimens.SealDisc)
            .clip(CircleShape)
            .drawBehind {
                val radius = size.minDimension / 2f
                val brush = Brush.radialGradient(
                    0f to Color(0xFFFFD27A),
                    0.60f to palette.amber,
                    1f to Color(0xFFD99A2E),
                    center = Offset(size.width * 0.30f, size.height * 0.24f),
                    radius = size.minDimension * 0.85f,
                )
                drawCircle(brush = brush, radius = radius)
                if (dim > 0f) {
                    drawCircle(palette.ink1000.copy(alpha = dim), radius = radius)
                }
                if (error) {
                    drawCircle(palette.danger.copy(alpha = 0.18f), radius = radius)
                }
                drawCircle(
                    color = palette.onAmber.copy(alpha = 0.18f),
                    radius = radius - NowDimens.SealInnerHairlineInset.toPx(),
                    style = Stroke(width = hairlineWidth.toPx()),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(
            targetState = glyph,
            animationSpec = tween(if (motion.reduce) 0 else NowDimens.PressMs),
            label = "sealGlyph",
        ) { target ->
            when (target) {
                OrbGlyph.Mic -> Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = EcoGlyphs.Mic,
                        contentDescription = null,
                        tint = if (noMic) palette.onAmber.copy(alpha = 0.55f) else palette.onAmber,
                        modifier = Modifier.size(NowDimens.SealGlyph),
                    )
                    if (noMic) {
                        Canvas(modifier = Modifier.size(NowDimens.SealGlyph)) {
                            drawLine(
                                color = palette.onAmber.copy(alpha = 0.70f),
                                start = Offset(size.width * 0.18f, size.height * 0.82f),
                                end = Offset(size.width * 0.82f, size.height * 0.18f),
                                strokeWidth = 1.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                }
                OrbGlyph.Bars -> Icon(
                    imageVector = EcoGlyphs.VuMeter,
                    contentDescription = null,
                    tint = palette.onAmber,
                    modifier = Modifier.size(NowDimens.SealGlyph),
                )
                OrbGlyph.Thinking -> ThinkingGlyph()
                OrbGlyph.Speaking -> SpeakingGlyph()
            }
        }
    }
}

@Composable
private fun ThinkingGlyph() {
    val palette = EcoColors
    val motion = EcoMotionTokens
    val phase = if (!motion.reduce) {
        val transition = rememberInfiniteTransition(label = "thinkingGlyph")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(NowDimens.OrbitMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "thinkingPhase",
        )
        value
    } else {
        -PI.toFloat() / 2f
    }
    Canvas(modifier = Modifier.size(NowDimens.SealGlyph)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val orbit = size.minDimension * 0.32f
        for (i in 0..2) {
            val angle = phase + i * (2.0 * PI / 3.0).toFloat()
            drawCircle(
                color = palette.onAmber.copy(alpha = 1f - i * 0.22f),
                radius = size.minDimension * 0.075f,
                center = Offset(
                    center.x + orbit * cos(angle),
                    center.y + orbit * sin(angle),
                ),
            )
        }
    }
}

@Composable
private fun SpeakingGlyph() {
    val palette = EcoColors
    Canvas(modifier = Modifier.size(NowDimens.SealGlyph)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        for (i in 0..2) {
            val radius = size.minDimension * (0.18f + 0.14f * i)
            drawArc(
                color = palette.onAmber.copy(alpha = 0.95f - i * 0.25f),
                startAngle = -50f,
                sweepAngle = 100f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}
