package com.juanvillota.eco.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.juanvillota.eco.R
import com.juanvillota.eco.contract.EcoActions
import com.juanvillota.eco.contract.EcoStatus
import com.juanvillota.eco.contract.UiState
import com.juanvillota.eco.ui.now.CameraBand
import com.juanvillota.eco.ui.now.ComposerSheet
import com.juanvillota.eco.ui.now.ConversationTimeline
import com.juanvillota.eco.ui.now.IntaglioBackground
import com.juanvillota.eco.ui.now.NowHeader
import com.juanvillota.eco.ui.now.TalkDock
import com.juanvillota.eco.ui.now.TimelineEntry
import com.juanvillota.eco.ui.now.ToolsSheet
import com.juanvillota.eco.ui.now.buildTimeline
import kotlinx.coroutines.delay

private enum class NowSheet { None, Tools, Composer }

/**
 * The "Ahora" screen: one engraved plate with a viewfinder, the conversation
 * record and a struck seal. No required configuration lives here; the advanced
 * screen stays behind the five-tap wordmark.
 */
@Composable
fun NowScreen(
    state: UiState,
    actions: EcoActions,
    modifier: Modifier = Modifier,
) {
    val palette = EcoColors
    val motion = EcoMotionTokens
    val density = LocalDensity.current
    val effectiveScale = state.settings.textScale * density.fontScale
    val listening = state.status == EcoStatus.LISTENING

    var sheet by remember { mutableStateOf(NowSheet.None) }
    var cameraExpanded by rememberSaveable { mutableStateOf(false) }
    var latched by remember { mutableStateOf(false) }
    var cancelArmed by remember { mutableStateOf(false) }
    var localNotice by remember { mutableStateOf<String?>(null) }
    val canceledNotice = stringResource(R.string.now_canceled)
    val maxDurationNotice = stringResource(R.string.now_max_duration)

    val entries: List<TimelineEntry> = remember(
        state.messages,
        state.transcript,
        state.answer,
        state.status,
    ) {
        buildTimeline(state)
    }
    val canExpand = effectiveScale <= 1.8f

    LaunchedEffect(state.status) {
        if (state.status != EcoStatus.LISTENING) {
            latched = false
            cancelArmed = false
        }
    }

    LaunchedEffect(listening, state.handsFree) {
        if (listening && !state.handsFree) {
            delay(60_000)
            if (state.status == EcoStatus.LISTENING) {
                actions.onTalkStop()
                latched = false
                localNotice = maxDurationNotice
            }
        }
    }

    val notice = localNotice ?: state.snackbar
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(4_500)
            if (state.snackbar == notice) actions.onDismissSnackbar() else localNotice = null
        }
    }
    var lastNotice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) {
        if (notice != null) lastNotice = notice
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.ink1000),
    ) {
        IntaglioBackground()
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            NowHeader(state = state, actions = actions)
            Spacer(modifier = Modifier.size(NowDimens.HeaderGap))
            CameraBand(
                state = state,
                actions = actions,
                expanded = cameraExpanded,
                canExpand = canExpand,
                onExpandedChange = { cameraExpanded = it },
            )
            Box(modifier = Modifier.weight(1f)) {
                ConversationTimeline(
                    state = state,
                    actions = actions,
                    entries = entries,
                    modifier = Modifier.fillMaxSize(),
                )
                NoticeOverlay(
                    visible = notice != null,
                    text = lastNotice.orEmpty(),
                    onClose = {
                        if (state.snackbar != null) actions.onDismissSnackbar()
                        localNotice = null
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            start = NowDimens.ScreenPadding,
                            end = NowDimens.ScreenPadding,
                            bottom = NowDimens.NoticeBottomGap,
                        ),
                )
            }
            TalkDock(
                state = state,
                actions = actions,
                latched = latched,
                cancelArmed = cancelArmed,
                onLatchChange = { latched = it },
                onCancelArmedChange = { cancelArmed = it },
                onTalkInteraction = { cameraExpanded = false },
                onCanceled = {
                    latched = false
                    localNotice = canceledNotice
                },
                onOpenComposer = {
                    cameraExpanded = false
                    sheet = NowSheet.Composer
                },
                onOpenTools = {
                    cameraExpanded = false
                    sheet = NowSheet.Tools
                },
            )
        }
    }

    when (sheet) {
        NowSheet.None -> Unit
        NowSheet.Tools -> ToolsSheet(
            state = state,
            actions = actions,
            onDismiss = { sheet = NowSheet.None },
            onOpenComposer = { sheet = NowSheet.Composer },
        )
        NowSheet.Composer -> ComposerSheet(
            actions = actions,
            onDismiss = { sheet = NowSheet.None },
        )
    }
}

@Composable
private fun NoticeOverlay(
    visible: Boolean,
    text: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = EcoMotionTokens
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(motion.millis(NowDimens.NoticeInMs))) +
            slideInVertically(
                animationSpec = tween(motion.millis(NowDimens.NoticeInMs)),
                initialOffsetY = { it / 2 },
            ),
        exit = fadeOut(tween(motion.millis(NowDimens.NoticeOutMs))),
    ) {
        Notice(text = text, onClose = onClose)
    }
}

@Composable
private fun Notice(
    text: String,
    onClose: () -> Unit,
) {
    val palette = EcoColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(palette.ink800, RoundedCornerShape(NowDimens.NoticeRadius))
            .border(1.dp, palette.border, RoundedCornerShape(NowDimens.NoticeRadius))
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = palette.paper,
            maxLines = NowDimens.NoticeMaxLines,
            overflow = TextOverflow.Ellipsis,
        )
        TextButton(
            onClick = onClose,
        ) {
            Text(
                text = stringResource(R.string.now_notice_close),
                style = MaterialTheme.typography.labelMedium,
                color = palette.paperDim,
            )
        }
    }
}

@Preview(name = "Ahora · vacío", showBackground = true, heightDp = 914, widthDp = 411)
@Composable
private fun NowEmptyPreview() {
    EcoTheme(darkTheme = true) {
        NowScreen(state = PreviewEmptyState, actions = PreviewEcoActions)
    }
}

@Preview(name = "Ahora · conversación", showBackground = true, heightDp = 914, widthDp = 411)
@Composable
private fun NowConversationPreview() {
    EcoTheme(darkTheme = true) {
        NowScreen(state = PreviewConversationState, actions = PreviewEcoActions)
    }
}

@Preview(name = "Ahora · conteo", showBackground = true, heightDp = 914, widthDp = 411)
@Composable
private fun NowCountingPreview() {
    EcoTheme(darkTheme = true) {
        NowScreen(state = PreviewCountState, actions = PreviewEcoActions)
    }
}

@Preview(name = "Ahora · tema claro", showBackground = true, heightDp = 914, widthDp = 411)
@Composable
private fun NowLightPreview() {
    EcoTheme(darkTheme = false, textScale = 1.15f) {
        NowScreen(state = PreviewEmptyState, actions = PreviewEcoActions)
    }
}

@Preview(name = "Ahora · escuchando", showBackground = true, heightDp = 914, widthDp = 411)
@Composable
private fun NowListeningPreview() {
    EcoTheme(darkTheme = true) {
        NowScreen(
            state = PreviewConversationState.copy(
                status = EcoStatus.LISTENING,
                asrLevel = 0.62f,
                transcript = "¿cuánto es veinte mil por tres?",
            ),
            actions = PreviewEcoActions,
        )
    }
}
