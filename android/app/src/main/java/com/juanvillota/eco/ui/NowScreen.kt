package com.juanvillota.eco.ui

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview as CameraPreviewUseCase
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.juanvillota.eco.R
import com.juanvillota.eco.contract.CountUi
import com.juanvillota.eco.contract.EcoActions
import com.juanvillota.eco.contract.EcoStatus
import com.juanvillota.eco.contract.MoneyDetection
import com.juanvillota.eco.contract.PermissionsUi
import com.juanvillota.eco.contract.UiState
import com.juanvillota.eco.contract.VisionUi
import com.juanvillota.eco.contract.denominationToWords
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.suspendCancellableCoroutine

/** Maximum taps lifespan: five taps must happen within this window. */
private const val TapsWindowMs = 2_500L

/**
 * The "Ahora" screen: a single column built around the giant talk button.
 * All state comes from [UiState]; all effects go through [EcoActions].
 */
@Composable
fun NowScreen(
    state: UiState,
    actions: EcoActions,
    modifier: Modifier = Modifier,
) {
    val visionVisible = state.cameraActive ||
        state.vision.detections.isNotEmpty() ||
        state.vision.candidates.isNotEmpty() ||
        state.vision.message.isNotBlank()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            state.snackbar?.let { message ->
                Snackbar(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    action = {
                        TextButton(onClick = actions::onDismissSnackbar) {
                            Text(
                                text = stringResource(R.string.snackbar_close),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    },
                ) {
                    Text(text = message, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        bottomBar = { NowActionBar(state = state, actions = actions) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(
                    start = EcoDimens.ScreenPadding,
                    end = EcoDimens.ScreenPadding,
                    top = EcoDimens.ItemGap,
                    bottom = EcoDimens.SectionGap,
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            NowHeader(state = state, actions = actions)
            AnswerPanel(state = state)
            if (state.transcript.isNotBlank()) {
                TranscriptBlock(transcript = state.transcript)
            }
            if (state.count.counting) {
                CountPanel(count = state.count, actions = actions)
            }
            ModeControls(state = state, actions = actions)
            if (state.cameraActive) {
                CameraSection(state = state, actions = actions)
            }
            if (visionVisible) {
                VisionSection(vision = state.vision)
            }
            CommandInput(actions = actions)
            SamplesSection(actions = actions)
            PermissionsSection(
                permissions = state.permissions,
                cameraActive = state.cameraActive,
                actions = actions,
            )
        }
    }
}

@Composable
private fun NowHeader(
    state: UiState,
    actions: EcoActions,
) {
    var taps by remember { mutableIntStateOf(0) }
    var firstTapAt by remember { mutableLongStateOf(0L) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.app_name),
            modifier = Modifier
                .testTag("now_title")
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        val now = SystemClock.elapsedRealtime()
                        if (now - firstTapAt > TapsWindowMs) {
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
                .semantics { heading() },
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        StatusChip(status = state.status)
        if (state.statusDetail.isNotBlank()) {
            Text(
                text = state.statusDetail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatusChip(status: EcoStatus) {
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (status) {
        EcoStatus.READY -> scheme.secondaryContainer to scheme.onSecondaryContainer
        EcoStatus.LISTENING -> scheme.primary to scheme.onPrimary
        EcoStatus.THINKING -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        EcoStatus.SPEAKING -> scheme.secondary to scheme.onSecondary
        EcoStatus.COUNTING -> scheme.primaryContainer to scheme.onPrimaryContainer
        EcoStatus.ERROR -> scheme.errorContainer to scheme.onErrorContainer
    }
    val label = statusLabel(status)
    val description = stringResource(R.string.status_label, label)
    Surface(
        modifier = Modifier
            .testTag("status_text")
            .semantics(mergeDescendants = true) {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
        },
        shape = CircleShape,
        color = container,
        contentColor = content,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun AnswerPanel(state: UiState) {
    val hasAnswer = state.answer.isNotBlank()
    val text = if (hasAnswer) state.answer else stringResource(R.string.now_welcome)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("answer_text")
            .semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
            },
        shape = RoundedCornerShape(EcoDimens.CardCorner),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(20.dp),
            style = if (hasAnswer) {
                MaterialTheme.typography.displaySmall
            } else {
                MaterialTheme.typography.bodyLarge
            },
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun TranscriptBlock(transcript: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.now_transcript_label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = transcript,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ModeControls(
    state: UiState,
    actions: EcoActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(EcoDimens.ItemGap)) {
        EcoToggleRow(
            title = stringResource(R.string.now_hands_free),
            checked = state.handsFree,
            onCheckedChange = actions::onHandsFreeToggle,
            body = stringResource(R.string.now_hands_free_description),
            minHeight = EcoDimens.MinTouchTarget,
            testTag = "hands_free_toggle",
        )
        CameraButton(active = state.cameraActive, actions = actions)
    }
}

@Composable
private fun CameraButton(
    active: Boolean,
    actions: EcoActions,
) {
    val label = stringResource(R.string.now_camera)
    val stateLabel = stringResource(if (active) R.string.state_on else R.string.state_off)
    val description = label + ". " + stateLabel
    val content: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = label, style = MaterialTheme.typography.labelLarge)
            Text(
                text = stateLabel,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
    if (active) {
        Button(
            onClick = actions::onCameraToggle,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = EcoDimens.MinTouchTarget)
                .testTag("camera_toggle")
                .semantics { contentDescription = description },
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
        ) {
            content()
        }
    } else {
        OutlinedButton(
            onClick = actions::onCameraToggle,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = EcoDimens.MinTouchTarget)
                .testTag("camera_toggle")
                .semantics { contentDescription = description },
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
        ) {
            content()
        }
    }
}

@Composable
private fun CountPanel(
    count: CountUi,
    actions: EcoActions,
) {
    val addDescription = stringResource(R.string.count_add_description)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(EcoDimens.CardCorner),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(EcoDimens.ItemGap),
        ) {
            Text(
                text = stringResource(R.string.count_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.count_total_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatPesos(count.total),
                modifier = Modifier
                    .testTag("count_total")
                    .semantics(mergeDescendants = true) {
                        liveRegion = LiveRegionMode.Polite
                    },
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = pluralStringResource(
                    R.plurals.count_bills,
                    count.count,
                    count.count,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (count.byDenomination.isNotEmpty()) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Text(
                    text = stringResource(R.string.count_breakdown_title),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                count.byDenomination.entries
                    .sortedByDescending { entry -> entry.key }
                    .forEach { (denomination, quantity) ->
                        Text(
                            text = stringResource(
                                R.string.count_breakdown_item,
                                formatPesos(denomination.toLong()),
                                quantity,
                                formatPesos(denomination.toLong() * quantity),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(EcoDimens.ItemGap),
            ) {
                Button(
                    onClick = actions::onCountAdd,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = EcoDimens.MinTouchTarget)
                        .semantics {
                            contentDescription = addDescription
                        },
                ) {
                    Text(stringResource(R.string.count_add), style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = actions::onCountUndo,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = EcoDimens.MinTouchTarget),
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Text(stringResource(R.string.count_undo), style = MaterialTheme.typography.labelLarge)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(EcoDimens.ItemGap),
            ) {
                OutlinedButton(
                    onClick = actions::onCountReset,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = EcoDimens.MinTouchTarget),
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Text(stringResource(R.string.count_reset), style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = actions::onCountTotal,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = EcoDimens.MinTouchTarget),
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Text(stringResource(R.string.count_total_button), style = MaterialTheme.typography.labelLarge)
                }
            }
            Button(
                onClick = actions::onCountStop,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = EcoDimens.MinTouchTarget),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                ),
            ) {
                Text(stringResource(R.string.count_finish), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun VisionSection(vision: VisionUi) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EcoSectionTitle(stringResource(R.string.vision_title))
        if (vision.message.isNotBlank()) {
            Text(
                text = vision.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (vision.detections.isNotEmpty() || vision.candidates.isNotEmpty()) {
            Text(
                text = stringResource(
                    R.string.vision_timing,
                    formatMs(vision.inferenceMs),
                    formatMs(vision.medianInferenceMs),
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        vision.detections.forEach { detection ->
            DetectionRow(detection = detection, confirmed = true, inferenceMs = vision.inferenceMs)
        }
        vision.candidates.forEach { detection ->
            DetectionRow(detection = detection, confirmed = false, inferenceMs = vision.inferenceMs)
        }
        if (vision.detections.isEmpty() && vision.candidates.isEmpty()) {
            Text(
                text = if (vision.modelReady) {
                    stringResource(R.string.vision_empty)
                } else {
                    stringResource(R.string.vision_not_ready)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DetectionRow(
    detection: MoneyDetection,
    confirmed: Boolean,
    inferenceMs: Float,
) {
    val words = denominationToWords(detection.denomination)
    val percent = formatPercent(detection.confidence)
    val description = if (confirmed) {
        stringResource(
            R.string.vision_detection_description,
            words,
            percent,
            formatMs(inferenceMs),
        )
    } else {
        stringResource(R.string.vision_candidate_description, words, percent)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = description }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = formatPesos(detection.denomination.toLong()),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = words,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!confirmed) {
                Text(
                    text = stringResource(R.string.vision_candidate),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
        }
        Text(
            text = stringResource(R.string.vision_percent, percent),
            style = MaterialTheme.typography.titleMedium,
            color = if (confirmed) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.tertiary
            },
        )
    }
}

@Composable
private fun CameraSection(
    state: UiState,
    actions: EcoActions,
) {
    if (!state.permissions.camera) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(EcoDimens.CardCorner),
            color = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.camera_permission_title),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = stringResource(R.string.camera_permission_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = actions::onRequestCamera,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = EcoDimens.MinTouchTarget),
                ) {
                    Text(
                        text = stringResource(R.string.camera_permission_button),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    } else {
        CameraPreview(
            fps = if (state.settings.lowPower) 2 else state.settings.cameraFps,
            onFrame = actions::onCameraFrame,
            onError = actions::onCameraError,
        )
    }
}

/**
 * CameraX preview plus analysis. Frame decoding and rotation happen on the
 * analyzer executor; [onFrame] is throttled to at most [fps] frames per second.
 */
@Composable
private fun CameraPreview(
    fps: Int,
    onFrame: (Bitmap) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val analyzer = remember(fps, onFrame) {
        CameraFrameAnalyzer(fps = fps, onFrame = onFrame)
    }
    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(executor) {
        onDispose { executor.shutdown() }
    }
    val cameraDescription = stringResource(R.string.camera_preview_description)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(EcoDimens.CameraPreviewHeight),
        shape = RoundedCornerShape(EcoDimens.CardCorner),
        color = Color.Black,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier
                .fillMaxSize()
                .semantics {
                    contentDescription = cameraDescription
                },
        )
    }

    LaunchedEffect(lifecycleOwner, fps, analyzer) {
        val provider = try {
            suspendCancellableCoroutine<ProcessCameraProvider> { continuation ->
                val future = ProcessCameraProvider.getInstance(context)
                future.addListener(
                    {
                        try {
                            continuation.resume(future.get())
                        } catch (throwable: Throwable) {
                            continuation.cancel(throwable)
                        }
                    },
                    androidx.core.content.ContextCompat.getMainExecutor(context),
                )
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            onError(context.getString(R.string.camera_open_error))
            return@LaunchedEffect
        }

        try {
            val preview = CameraPreviewUseCase.Builder().build()
            preview.setSurfaceProvider(previewView.surfaceProvider)
            val resolutionSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(
                        Size(640, 480),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                    ),
                )
                .build()
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setResolutionSelector(resolutionSelector)
                .build()
            analysis.setAnalyzer(executor, analyzer)
            provider.unbindAll()
            provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                analysis,
            )
            awaitCancellation()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            onError(context.getString(R.string.camera_start_error))
        } finally {
            provider.unbindAll()
        }
    }
}

/** Converts camera frames to bitmaps at a bounded rate, off the main thread. */
private class CameraFrameAnalyzer(
    private val fps: Int,
    private val onFrame: (Bitmap) -> Unit,
) : ImageAnalysis.Analyzer {
    private var lastSentAtNanos = 0L

    override fun analyze(image: ImageProxy) {
        try {
            val intervalNanos = 1_000_000_000L / fps.coerceIn(1, 8)
            val now = SystemClock.elapsedRealtimeNanos()
            if (now - lastSentAtNanos < intervalNanos) return
            lastSentAtNanos = now

            val original = image.toBitmap()
            val degrees = image.imageInfo.rotationDegrees
            val frame = if (degrees == 0) {
                original
            } else {
                val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
                val rotated = Bitmap.createBitmap(
                    original,
                    0,
                    0,
                    original.width,
                    original.height,
                    matrix,
                    true,
                )
                if (rotated !== original) original.recycle()
                rotated
            }
            onFrame(frame)
        } catch (throwable: Throwable) {
            // A single bad frame must not stop the analysis pipeline.
        } finally {
            image.close()
        }
    }
}

@Composable
private fun CommandInput(actions: EcoActions) {
    var text by rememberSaveable { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val sendDescription = stringResource(R.string.now_send_description)
    val send: () -> Unit = {
        val command = text.trim()
        if (command.isNotEmpty()) {
            actions.onTextCommand(command)
            text = ""
            keyboard?.hide()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = EcoDimens.MinTouchTarget)
                .testTag("command_input"),
            label = {
                Text(
                    text = stringResource(R.string.now_command_label),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            placeholder = {
                Text(
                    text = stringResource(R.string.now_command_placeholder),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            textStyle = MaterialTheme.typography.bodyLarge,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            shape = RoundedCornerShape(EcoDimens.CardCorner),
        )
        Button(
            onClick = send,
            enabled = text.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = EcoDimens.MinTouchTarget)
                .testTag("send_button")
                .semantics {
                    contentDescription = sendDescription
                },
        ) {
            Text(
                text = stringResource(R.string.now_send),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun SamplesSection(actions: EcoActions) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EcoSectionTitle(stringResource(R.string.now_samples_title))
        Text(
            text = stringResource(R.string.now_samples_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SampleButton(
            label = stringResource(R.string.sample_20000),
            description = stringResource(R.string.sample_20000_description),
            testTag = "sample_20000",
            onClick = { actions.onSample("samples/20000.jpg") },
        )
        SampleButton(
            label = stringResource(R.string.sample_10000),
            description = stringResource(R.string.sample_10000_description),
            testTag = "sample_10000",
            onClick = { actions.onSample("samples/10000.jpg") },
        )
        SampleButton(
            label = stringResource(R.string.sample_two),
            description = stringResource(R.string.sample_two_description),
            testTag = "sample_two",
            onClick = { actions.onSample("samples/dos-billetes.jpg") },
        )
    }
}

@Composable
private fun SampleButton(
    label: String,
    description: String,
    testTag: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = EcoDimens.MinTouchTarget)
            .testTag(testTag)
            .semantics { contentDescription = description },
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun PermissionsSection(
    permissions: PermissionsUi,
    cameraActive: Boolean,
    actions: EcoActions,
) {
    val missingMicrophone = !permissions.microphone
    val missingCamera = !permissions.camera && !cameraActive
    val missingNotifications = !permissions.notifications
    if (!missingMicrophone && !missingCamera && !missingNotifications) return

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(EcoDimens.CardCorner),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.permissions_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.permissions_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (missingMicrophone) {
                PermissionExplanation(
                    title = stringResource(R.string.permission_microphone_title),
                    body = stringResource(R.string.permission_microphone_body),
                    buttonLabel = stringResource(R.string.permission_microphone_button),
                    onRequest = actions::onRequestMicrophone,
                    minButtonHeight = EcoDimens.MinTouchTarget,
                )
            }
            if (missingCamera) {
                PermissionExplanation(
                    title = stringResource(R.string.permission_camera_title),
                    body = stringResource(R.string.permission_camera_body),
                    buttonLabel = stringResource(R.string.permission_camera_button),
                    onRequest = actions::onRequestCamera,
                    minButtonHeight = EcoDimens.MinTouchTarget,
                )
            }
            if (missingNotifications) {
                PermissionExplanation(
                    title = stringResource(R.string.permission_notifications_title),
                    body = stringResource(R.string.permission_notifications_body),
                    buttonLabel = stringResource(R.string.permission_notifications_button),
                    onRequest = actions::onRequestNotifications,
                    minButtonHeight = EcoDimens.MinTouchTarget,
                )
            }
        }
    }
}

@Composable
private fun NowActionBar(
    state: UiState,
    actions: EcoActions,
) {
    val talkDescription = stringResource(R.string.now_talk_description)
    Surface(
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 3.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = EcoDimens.ScreenPadding, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = actions::onTalk,
                modifier = Modifier
                    .size(EcoDimens.TalkButton)
                    .testTag("talk_button")
                    .semantics { contentDescription = talkDescription },
                shape = CircleShape,
                contentPadding = PaddingValues(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.now_talk),
                    style = MaterialTheme.typography.headlineLarge,
                    textAlign = TextAlign.Center,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(EcoDimens.ItemGap),
            ) {
                OutlinedButton(
                    onClick = actions::onRepeat,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = EcoDimens.MinTouchTarget)
                        .testTag("repeat_button"),
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Text(
                        text = stringResource(R.string.now_repeat),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                OutlinedButton(
                    onClick = actions::onStop,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = EcoDimens.MinTouchTarget)
                        .testTag("stop_button"),
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Text(
                        text = stringResource(R.string.now_stop),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Preview(name = "Ahora · 20.000 detectado", showBackground = true, heightDp = 1100)
@Composable
private fun NowDetectedPreview() {
    EcoTheme(darkTheme = true) {
        NowScreen(state = PreviewNowState, actions = PreviewEcoActions)
    }
}

@Preview(name = "Ahora · conteo activo", showBackground = true, heightDp = 1100)
@Composable
private fun NowCountingPreview() {
    EcoTheme(darkTheme = true) {
        NowScreen(state = PreviewCountState, actions = PreviewEcoActions)
    }
}

@Preview(name = "Ahora · tema claro", showBackground = true, heightDp = 1100)
@Composable
private fun NowLightPreview() {
    EcoTheme(darkTheme = false, textScale = 1.15f) {
        NowScreen(state = PreviewNowState, actions = PreviewEcoActions)
    }
}
