package com.juanvillota.eco.ui.now

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.juanvillota.eco.R
import com.juanvillota.eco.contract.EcoActions
import com.juanvillota.eco.contract.EcoStatus
import com.juanvillota.eco.contract.CountUi
import com.juanvillota.eco.contract.MessageRole
import com.juanvillota.eco.core.AgentToolCatalog
import com.juanvillota.eco.core.ToolTrace
import com.juanvillota.eco.contract.UiState
import com.juanvillota.eco.contract.denominationToWords
import com.juanvillota.eco.ui.EcoColors
import com.juanvillota.eco.ui.EcoMotionTokens
import com.juanvillota.eco.ui.EcoType
import com.juanvillota.eco.ui.NowDimens
import com.juanvillota.eco.ui.formatInteger
import com.juanvillota.eco.ui.formatPesos
import com.juanvillota.eco.ui.formatPercent
import com.juanvillota.eco.ui.formatShortDate
import kotlinx.coroutines.launch

/**
 * The record of what was heard and seen. It is the only scrollable region on
 * the screen; the header, camera band and dock never move with it.
 */
@Composable
internal fun ConversationTimeline(
    state: UiState,
    actions: EcoActions,
    entries: List<TimelineEntry>,
    modifier: Modifier = Modifier,
) {
    val motion = EcoMotionTokens
    val density = LocalDensity.current
    val effectiveScale = state.settings.textScale * density.fontScale
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val empty = entries.isEmpty()
    var atBottom by remember { mutableStateOf(true) }
    var showNewPill by remember { mutableStateOf(false) }
    val lastEco = entries.lastEcoIndex()
    val answerIndex = if (lastEco >= 0) lastEco else entries.lastIndex
    val lastVision = entries.indexOfLast { it.role == MessageRole.VISION }

    LaunchedEffect(listState) {
        snapshotFlow {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = listState.layoutInfo.totalItemsCount
            last to total
        }.collect { (last, total) ->
            atBottom = total == 0 || last >= total - 2
            if (atBottom) showNewPill = false
        }
    }

    LaunchedEffect(entries.size, state.count.counting) {
        withFrameMillis { }
        if (atBottom) {
            val last = listState.layoutInfo.totalItemsCount - 1
            if (last >= 0) listState.animateScrollToItem(last)
        } else if (entries.isNotEmpty()) {
            showNewPill = true
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .semantics { isTraversalGroup = true },
            contentPadding = PaddingValues(
                start = NowDimens.ConversationPaddingH,
                end = NowDimens.ConversationPaddingH,
                top = NowDimens.ConversationPaddingV,
                bottom = NowDimens.ConversationPaddingV + 8.dp,
            ),
            verticalArrangement = if (empty) {
                Arrangement.Center
            } else {
                Arrangement.spacedBy(NowDimens.EntryGap)
            },
        ) {
            if (state.count.counting) {
                item(key = "count-rail") {
                    CountRail(count = state.count, actions = actions)
                }
            }
            if (empty) {
                item(key = "empty") {
                    EmptyConversation(
                        actions = actions,
                        answerText = answerIndex < 0,
                        effectiveScale = effectiveScale,
                    )
                }
            } else {
                itemsIndexed(
                    items = entries,
                    key = { index, entry -> "${entry.id}-$index" },
                ) { index, entry ->
                    val previous = entries.getOrNull(index - 1)
                    val showTimestamp = previous != null &&
                        entry.timestamp - previous.timestamp > 5 * 60 * 1000L
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (!motion.reduce) {
                                    Modifier.animateItem(
                                        fadeInSpec = tween(NowDimens.MessageEnterMs),
                                        placementSpec = tween(220),
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        if (showTimestamp) {
                            Text(
                                text = formatShortDate(entry.timestamp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = EcoColors.paperMute,
                                textAlign = TextAlign.Center,
                            )
                        }
                        when (entry.role) {
                            MessageRole.PERSON -> PersonEntry(entry = entry)
                            MessageRole.ECO -> EcoEntry(
                                entry = entry,
                                tagAnswer = index == answerIndex && !empty,
                                announce = index == answerIndex && !state.settings.interfaceVoice,
                                speaking = state.status == EcoStatus.SPEAKING,
                                traces = state.toolTraces,
                            )
                            MessageRole.VISION -> VisionEntry(
                                entry = entry,
                                announce = index == lastVision && !state.settings.announceDetections,
                            )
                            MessageRole.SYSTEM -> SystemEntry(entry = entry)
                        }
                    }
                }
            }
            if (lastEco < 0 && entries.isNotEmpty()) {
                // Fallback for the contract: there is no ECO entry yet, but a
                // real Text node must still carry `answer_text`.
                item(key = "answer-mirror") {
                    Text(
                        text = entries.last().text,
                        modifier = Modifier
                            .height(1.dp)
                            .alpha(0f)
                            .testTag("answer_text")
                            .semantics(mergeDescendants = true) { },
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
        if (showNewPill) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
                    .heightIn(min = NowDimens.NewMessagesPillHeight)
                    .background(EcoColors.ink800, RoundedCornerShape(999.dp))
                    .border(1.dp, EcoColors.border, RoundedCornerShape(999.dp))
                    .clickable {
                        showNewPill = false
                        scope.launch {
                            val last = listState.layoutInfo.totalItemsCount - 1
                            if (last >= 0) listState.animateScrollToItem(last)
                        }
                    }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.now_new_messages) + " ↓",
                    style = MaterialTheme.typography.labelMedium,
                    color = EcoColors.paperDim,
                )
            }
        }
    }
}

@Composable
private fun EmptyConversation(
    actions: EcoActions,
    answerText: Boolean,
    effectiveScale: Float,
) {
    val palette = EcoColors
    val stacked = effectiveScale > 1.3f
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = NowDimens.EmptyTitleMaxWidth)
                .then(
                    if (answerText) {
                        Modifier
                            .testTag("answer_text")
                            .semantics(mergeDescendants = true) { }
                    } else {
                        Modifier
                    },
                ),
        ) {
            Text(
                text = stringResource(R.string.now_empty_title),
                style = MaterialTheme.typography.displaySmall,
                color = palette.paper,
                textAlign = TextAlign.Center,
            )
        }
        Text(
            text = stringResource(R.string.now_empty_body),
            modifier = Modifier.widthIn(max = NowDimens.EmptyBodyMaxWidth),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.paperDim,
            textAlign = TextAlign.Center,
        )
        if (stacked) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SampleChip(
                    tag = "sample_20000",
                    label = stringResource(R.string.now_sample_20000),
                    description = stringResource(R.string.sample_20000_description),
                    onClick = { actions.onSample("samples/20000.jpg") },
                )
                SampleChip(
                    tag = "sample_10000",
                    label = stringResource(R.string.now_sample_10000),
                    description = stringResource(R.string.sample_10000_description),
                    onClick = { actions.onSample("samples/10000.jpg") },
                )
                SampleChip(
                    tag = "sample_two",
                    label = stringResource(R.string.now_sample_two),
                    description = stringResource(R.string.sample_two_description),
                    onClick = { actions.onSample("samples/dos-billetes.jpg") },
                )
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SampleChip(
                    tag = "sample_20000",
                    label = stringResource(R.string.now_sample_20000),
                    description = stringResource(R.string.sample_20000_description),
                    onClick = { actions.onSample("samples/20000.jpg") },
                )
                SampleChip(
                    tag = "sample_10000",
                    label = stringResource(R.string.now_sample_10000),
                    description = stringResource(R.string.sample_10000_description),
                    onClick = { actions.onSample("samples/10000.jpg") },
                )
                SampleChip(
                    tag = "sample_two",
                    label = stringResource(R.string.now_sample_two),
                    description = stringResource(R.string.sample_two_description),
                    onClick = { actions.onSample("samples/dos-billetes.jpg") },
                )
            }
        }
        Text(
            text = stringResource(R.string.now_empty_hint),
            style = MaterialTheme.typography.bodySmall,
            color = palette.paperMute,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SampleChip(
    tag: String,
    label: String,
    description: String,
    onClick: () -> Unit,
) {
    val palette = EcoColors
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .height(NowDimens.SampleChipHeight)
            .testTag(tag)
            .semantics { contentDescription = description },
        shape = RoundedCornerShape(999.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, palette.border),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
    ) {
        Icon(
            imageVector = EcoGlyphs.Note,
            contentDescription = null,
            tint = palette.paperDim,
            modifier = Modifier.size(NowDimens.SampleGlyph),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = palette.paper,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PersonEntry(entry: TimelineEntry) {
    val palette = EcoColors
    val motion = EcoMotionTokens
    val amber = palette.amber
    val caretAlpha = if (entry.draft && !motion.reduce) {
        val transition = rememberInfiniteTransition(label = "caret")
        val alpha by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(NowDimens.CaretMs, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "caretAlpha",
        )
        alpha
    } else {
        1f
    }
    val text = remember(entry.text, entry.draft, caretAlpha, amber) {
        if (!entry.draft) {
            AnnotatedString(entry.text)
        } else {
            buildAnnotatedString {
                append(entry.text)
                withStyle(SpanStyle(color = amber.copy(alpha = caretAlpha))) {
                    append("▌")
                }
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (entry.draft) 0.70f else 1f),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = NowDimens.PersonMaxWidth),
            shape = RoundedCornerShape(
                topStart = NowDimens.PersonRadius,
                topEnd = NowDimens.PersonRadius,
                bottomEnd = NowDimens.PersonRadiusTail,
                bottomStart = NowDimens.PersonRadius,
            ),
            color = palette.person,
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                palette.personBorder.copy(alpha = 0.40f),
            ),
        ) {
            Text(
                text = text,
                modifier = Modifier.padding(
                    horizontal = NowDimens.PersonPaddingH,
                    vertical = NowDimens.PersonPaddingV,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.paper,
            )
        }
    }
}

@Composable
private fun EcoEntry(
    entry: TimelineEntry,
    tagAnswer: Boolean,
    announce: Boolean,
    speaking: Boolean,
    traces: List<ToolTrace>,
) {
    val palette = EcoColors
    val annotated = ecoTextWithAmounts(entry.text)
    val ruleAlpha = if (speaking) 1f else 0.85f
    var showToolInfo by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (tagAnswer) {
                    Modifier
                        .testTag("answer_text")
                        .semantics(mergeDescendants = true) {
                            if (announce) liveRegion = LiveRegionMode.Polite
                        }
                } else {
                    Modifier
                },
            ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        entry.tool?.let { tool ->
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.ink800.copy(alpha = 0.72f))
                    .border(1.dp, palette.hairline, RoundedCornerShape(999.dp))
                    .clickable { showToolInfo = true }
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    painter = androidx.compose.ui.res.painterResource(com.juanvillota.eco.R.drawable.ic_wrench),
                    contentDescription = null,
                    tint = palette.amber.copy(alpha = 0.85f),
                    modifier = Modifier.size(11.dp),
                )
                Text(
                    text = "tool · $tool",
                    style = EcoType.monoSmall,
                    color = palette.paperMute,
                    maxLines = 1,
                )
            }
            val trace = traces.firstOrNull { it.tool == tool }
            if (showToolInfo) {
                val spec = AgentToolCatalog.byName(tool)
                AlertDialog(
                    onDismissRequest = { showToolInfo = false },
                    title = { Text(spec?.title ?: tool) },
                    text = {
                        Column(
                            modifier = Modifier
                                .heightIn(max = 340.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = AgentToolCatalog.hint(tool).ifBlank {
                                    "Esta tool no está en el catálogo actual."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.amber,
                            )
                            if (spec != null) {
                                Text(
                                    text = spec.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.paperMute,
                                )
                            }
                            Text(
                                text = "Argumentos detectados",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.paper,
                            )
                            if (trace == null || trace.arguments.isEmpty()) {
                                Text(
                                    text = "Sin argumentos.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.paperMute,
                                )
                            } else {
                                trace.arguments.forEach { (key, value) ->
                                    Text(
                                        text = "$key = $value",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        color = palette.amber,
                                    )
                                }
                            }
                            Text(
                                text = "Confianza: " + (
                                    trace?.confidence?.let { "%.2f (%.0f %%)".format(it, it * 100) }
                                        ?: "determinística"
                                    ),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.paperMute,
                            )
                            Text(
                                text = "Función ejecutada: " + (trace?.route ?: tool),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.paperMute,
                            )
                            if (trace != null) {
                                Text(
                                    text = "Última llamada",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.paper,
                                )
                                Text(
                                    text = "Texto: " + trace.input.substringBefore("\nargs:"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.paperMute,
                                )
                                Text(
                                    text = "Salida: " + trace.output,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.paperMute,
                                )
                            } else {
                                Text(
                                    text = "Aún no hay una llamada registrada.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.paperMute,
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showToolInfo = false }) {
                            Text("Cerrar")
                        }
                    },
                )
            }
        }
        Box(
            modifier = Modifier
                .widthIn(max = NowDimens.EcoMaxWidth)
                .clip(RoundedCornerShape(NowDimens.EcoSurfaceRadius))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            palette.amber.copy(alpha = if (speaking) 0.10f else 0.055f),
                            palette.ink900.copy(alpha = 0.72f),
                        ),
                    ),
                )
                .border(
                    width = 1.dp,
                    color = palette.hairline,
                    shape = RoundedCornerShape(NowDimens.EcoSurfaceRadius),
                )
                .drawBehind {
                    drawRect(
                        color = palette.amber.copy(alpha = ruleAlpha),
                        topLeft = Offset(0f, 0f),
                        size = Size(NowDimens.EcoRuleWidth.toPx(), size.height),
                    )
                }
                .padding(
                    start = NowDimens.EcoRuleInset,
                    end = 12.dp,
                    top = 10.dp,
                    bottom = 10.dp,
                ),
        ) {
            Text(
                text = annotated,
                style = MaterialTheme.typography.bodyLarge,
                color = palette.paper,
            )
        }
    }
}

@Composable
private fun ecoTextWithAmounts(text: String): AnnotatedString {
    val amountStyle = EcoType.amountInline
    val amountColor = EcoColors.amber
    return remember(text, amountStyle, amountColor) {
        val ranges = amountRanges(text)
        if (ranges.isEmpty()) {
            AnnotatedString(text)
        } else {
            buildAnnotatedString {
                var cursor = 0
                for (range in ranges) {
                    if (range.first > cursor) append(text.substring(cursor, range.first))
                    withStyle(
                        SpanStyle(
                            color = amountColor,
                            fontFamily = FontFamily.Serif,
                            fontWeight = amountStyle.fontWeight,
                            fontSize = amountStyle.fontSize,
                            fontFeatureSettings = "tnum",
                        ),
                    ) {
                        append(text.substring(range.first, range.last + 1))
                    }
                    cursor = range.last + 1
                }
                if (cursor < text.length) append(text.substring(cursor))
            }
        }
    }
}

@Composable
private fun VisionEntry(entry: TimelineEntry, announce: Boolean) {
    val palette = EcoColors
    val amount = entry.denomination?.let { formatPesos(it.toLong()) } ?: entry.text
    val confidence = entry.confidence ?: 0f
    val isCandidate = entry.confidence == null
    val displayAmount = if (isCandidate) "$amount?" else amount
    val footer = if (isCandidate) {
        stringResource(R.string.now_vision_candidate) + " · " + formatPercent(confidence) + " %"
    } else {
        stringResource(R.string.now_vision_detected)
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = NowDimens.VisionMinHeight)
            .then(
                if (announce) {
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                } else {
                    Modifier
                },
            ),
        shape = RoundedCornerShape(NowDimens.VisionRadius),
        color = palette.mintSurface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            palette.mint.copy(alpha = if (isCandidate) 0.40f else 0.22f),
        ),
    ) {
        Column(modifier = Modifier.padding(NowDimens.VisionPadding)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = displayAmount,
                    style = EcoType.amountVision,
                    color = if (isCandidate) palette.paperDim else palette.mint,
                )
                Spacer(modifier = Modifier.weight(1f))
                if (confidence > 0f) {
                    Text(
                        text = "${formatPercent(confidence)} %",
                        style = EcoType.monoSmall,
                        color = palette.mint.copy(alpha = if (isCandidate) 0.55f else 0.80f),
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ConfidenceBar(
                    confidence = confidence,
                    confirmed = !isCandidate,
                )
                Text(
                    text = footer,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.paperDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ConfidenceBar(confidence: Float, confirmed: Boolean) {
    val palette = EcoColors
    Box(
        modifier = Modifier
            .width(NowDimens.ConfidenceBarWidth)
            .height(NowDimens.ConfidenceBarHeight)
            .background(palette.trackVision, RoundedCornerShape(2.dp)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(confidence.coerceIn(0f, 1f))
                .background(
                    if (confirmed) palette.mint else palette.mint.copy(alpha = 0.55f),
                    RoundedCornerShape(2.dp),
                ),
        )
    }
}

@Composable
private fun SystemEntry(entry: TimelineEntry) {
    Text(
        text = entry.text,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.labelMedium,
        color = EcoColors.paperMute,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun CountRail(
    count: CountUi,
    actions: EcoActions,
) {
    val palette = EcoColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = NowDimens.CountRailHeight)
            .background(palette.person, RoundedCornerShape(NowDimens.CountRailRadius))
            .border(
                1.dp,
                palette.amber.copy(alpha = 0.35f),
                RoundedCornerShape(NowDimens.CountRailRadius),
            )
            .padding(
                horizontal = NowDimens.CountRailPadding,
                vertical = NowDimens.CountRailPadding - 4.dp,
            ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.now_count_rail_title),
                style = MaterialTheme.typography.labelSmall,
                color = palette.paperMute,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = pluralStringResource(R.plurals.count_bills, count.count, count.count),
                style = MaterialTheme.typography.labelMedium,
                color = palette.paperDim,
            )
        }
        Text(
            text = formatPesos(count.total),
            modifier = Modifier
                .testTag("count_total")
                .semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                },
            style = EcoType.countTotal,
            color = palette.amber,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RailButton(
                glyph = EcoGlyphs.Plus,
                description = stringResource(R.string.count_add_description),
                tint = palette.amber,
                onClick = actions::onCountAdd,
            )
            RailButton(
                glyph = EcoGlyphs.Undo,
                description = stringResource(R.string.count_undo),
                tint = palette.paperDim,
                onClick = actions::onCountUndo,
            )
            RailButton(
                glyph = EcoGlyphs.Sigma,
                description = stringResource(R.string.count_total_button),
                tint = palette.paperDim,
                onClick = actions::onCountTotal,
            )
            Spacer(modifier = Modifier.weight(1f))
            RailButton(
                glyph = EcoGlyphs.Check,
                description = stringResource(R.string.count_finish),
                tint = palette.paperDim,
                onClick = actions::onCountStop,
            )
        }
    }
}

@Composable
private fun RailButton(
    glyph: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: Color,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .semantics { contentDescription = description },
    ) {
        Icon(
            imageVector = glyph,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}
