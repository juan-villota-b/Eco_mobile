package com.juanvillota.eco.ui.now

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Outline
import android.os.SystemClock
import android.util.Size
import android.view.View
import android.view.ViewOutlineProvider
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.juanvillota.eco.R
import com.juanvillota.eco.contract.EcoActions
import com.juanvillota.eco.contract.MoneyDetection
import com.juanvillota.eco.contract.UiState
import com.juanvillota.eco.contract.denominationToWords
import com.juanvillota.eco.ui.EcoColors
import com.juanvillota.eco.ui.EcoMotionTokens
import com.juanvillota.eco.ui.EcoType
import com.juanvillota.eco.ui.NowDimens
import com.juanvillota.eco.ui.formatMs
import com.juanvillota.eco.ui.formatPercent
import com.juanvillota.eco.ui.formatPesos
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * The camera band: a 2:1 viewfinder over live CameraX frames with the sensor
 * record underneath. It owns the camera binding (moved out of NowScreen), the
 * torch, the expand state and the accessible detection summary.
 */
@Composable
fun CameraBand(
    state: UiState,
    actions: EcoActions,
    expanded: Boolean,
    canExpand: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = EcoColors
    val motion = EcoMotionTokens
    val live = state.cameraActive && state.permissions.camera
    val height by animateDpAsState(
        targetValue = when {
            !live -> NowDimens.CameraOffHeight
            expanded && canExpand -> NowDimens.PreviewHeightExpanded + NowDimens.ReadoutHeight
            else -> NowDimens.PreviewHeight + NowDimens.ReadoutHeight
        },
        animationSpec = tween(
            durationMillis = motion.millis(NowDimens.ExpandMs),
            easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f),
        ),
        label = "cameraBandHeight",
    )

    val shape = RoundedCornerShape(NowDimens.BandRadius)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = NowDimens.ScreenPadding)
            .height(height)
            .clip(shape)
            .semantics { isTraversalGroup = true }
            .background(palette.ink900, shape)
            .border(NowDimens.BandBorder, palette.border, shape),
    ) {
        when {
            live -> LiveBand(
                state = state,
                actions = actions,
                expanded = expanded && canExpand,
                canExpand = canExpand,
                onExpandedChange = onExpandedChange,
            )
            !state.permissions.camera -> CameraPermissionRow(actions = actions)
            else -> CameraOffRow(actions = actions)
        }
    }
}

@Composable
private fun CameraOffRow(actions: EcoActions) {
    val palette = EcoColors
    val description = stringResource(R.string.now_camera_off) + ". " +
        stringResource(R.string.now_camera_off_hint)
    Row(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = actions::onCameraToggle)
            .semantics { contentDescription = description }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = EcoGlyphs.CameraOff,
            contentDescription = null,
            tint = palette.paperDim,
            modifier = Modifier.size(NowDimens.CameraOffGlyph),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.now_camera_off),
                style = EcoType.bodyTight,
                color = palette.paperDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.now_camera_off_hint),
                style = EcoType.monoSmall.copy(fontFamily = FontFamily.SansSerif),
                color = palette.paperMute,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(onClick = actions::onCameraToggle) {
            Text(
                text = stringResource(R.string.now_camera_activate),
                style = EcoType.stateWord.copy(fontWeight = FontWeight.SemiBold),
                color = palette.amber,
            )
        }
    }
}

@Composable
private fun CameraPermissionRow(actions: EcoActions) {
    val palette = EcoColors
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = EcoGlyphs.CameraOff,
            contentDescription = null,
            tint = palette.paperDim,
            modifier = Modifier.size(NowDimens.CameraOffGlyph),
        )
        Text(
            text = stringResource(R.string.now_camera_permission_hint),
            modifier = Modifier.weight(1f),
            style = EcoType.bodyTight,
            color = palette.paperDim,
        )
        TextButton(onClick = actions::onRequestCamera) {
            Text(
                text = stringResource(R.string.camera_permission_button),
                style = EcoType.stateWord.copy(fontWeight = FontWeight.SemiBold),
                color = palette.amber,
            )
        }
    }
}

@Composable
private fun LiveBand(
    state: UiState,
    actions: EcoActions,
    expanded: Boolean,
    canExpand: Boolean,
    onExpandedChange: (Boolean) -> Unit,
) {
    val palette = EcoColors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            clipChildren = true
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val radius = view.resources.displayMetrics.density * NowDimens.BandRadius.value
                    outline.setRoundRect(0, 0, view.width, view.height, radius)
                }
            }
        }
    }
    val fps = if (state.settings.lowPower) 2 else state.settings.cameraFps
    val frameCallback = rememberUpdatedState(actions::onCameraFrame)
    val errorCallback = rememberUpdatedState(actions::onCameraError)
    val analyzer = remember(fps) {
        CameraFrameAnalyzer(fps = fps) { bitmap -> frameCallback.value(bitmap) }
    }
    val executor = remember { Executors.newSingleThreadExecutor() }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torch by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(executor) {
        onDispose {
            runCatching { camera?.cameraControl?.enableTorch(false) }
            executor.shutdown()
        }
    }

    LaunchedEffect(lifecycleOwner, analyzer) {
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
            errorCallback.value(context.getString(R.string.camera_open_error))
            return@LaunchedEffect
        }

        try {
            val preview = androidx.camera.core.Preview.Builder().build()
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
            camera = provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                analysis,
            )
            awaitCancellation()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            errorCallback.value(context.getString(R.string.camera_start_error))
        } finally {
            runCatching { camera?.cameraControl?.enableTorch(false) }
            camera = null
            provider.unbindAll()
        }
    }

    LaunchedEffect(torch, camera) {
        runCatching { camera?.cameraControl?.enableTorch(torch) }
    }

    val detection = state.vision.detections.maxByOrNull { it.confidence }
    val candidate = state.vision.candidates.maxByOrNull { it.confidence }
    val summary = cameraSummary(state)

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .semantics { contentDescription = summary },
        ) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(NowDimens.BandRadius))
                    .clearAndSetSemantics { },
            )
            GuideFrame()
            VisionOverlay(
                detections = state.vision.detections,
                candidates = state.vision.candidates,
                frameWidth = state.vision.frameWidth,
                frameHeight = state.vision.frameHeight,
            )
            if (!state.vision.modelReady && state.vision.detections.isEmpty()) {
                Text(
                    text = stringResource(R.string.now_vision_unavailable),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(
                            palette.chipScrim.copy(alpha = 0.92f),
                            RoundedCornerShape(NowDimens.LabelChipRadius),
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    style = EcoType.stateWord,
                    color = palette.paperDim,
                )
            }
        }
        CameraReadout(
            state = state,
            detection = detection,
            candidate = candidate,
            expanded = expanded,
            canExpand = canExpand,
            onExpandedChange = onExpandedChange,
            torch = torch,
            onTorchToggle = { torch = !torch },
        )
    }
}

@Composable
private fun CameraReadout(
    state: UiState,
    detection: MoneyDetection?,
    candidate: MoneyDetection?,
    expanded: Boolean,
    canExpand: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    torch: Boolean,
    onTorchToggle: () -> Unit,
) {
    val palette = EcoColors
    val motion = EcoMotionTokens
    val density = LocalDensity.current
    val effectiveScale = state.settings.textScale * density.fontScale
    val showTelemetry = effectiveScale <= 1.3f
    val showStateWord = effectiveScale <= 1.6f

    val amount = detection ?: candidate
    val confirmed = detection != null
    val amountColor = when {
        confirmed -> palette.mint
        amount != null -> palette.paper
        else -> palette.paperMute
    }
    val stateWord = when {
        confirmed -> stringResource(R.string.now_vision_detected_short)
        amount != null -> stringResource(R.string.now_vision_candidate)
        !state.vision.modelReady -> stringResource(R.string.now_vision_unavailable)
        else -> ""
    }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(motion.millis(NowDimens.ExpandMs)),
        label = "chevron",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = NowDimens.ReadoutHeight)
            .drawBehind {
                drawLine(
                    color = palette.hairline,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(
                    if (confirmed) palette.mint else palette.border,
                    CircleShape,
                ),
        )
        if (amount != null) {
            Text(
                text = formatPesos(amount.denomination.toLong()),
                style = EcoType.amountReadout,
                color = amountColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${formatPercent(amount.confidence)} %",
                style = EcoType.monoSmall,
                color = palette.mint.copy(alpha = 0.80f),
                maxLines = 1,
            )
        } else {
            Text(
                text = stringResource(R.string.now_aim),
                style = EcoType.bodyTight,
                color = palette.paperMute,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showStateWord && stateWord.isNotBlank()) {
            Text(
                text = stateWord,
                style = EcoType.stateWord,
                color = palette.paperDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        if (showTelemetry && state.vision.inferenceMs > 0f) {
            Text(
                text = stringResource(
                    R.string.now_vision_telemetry,
                    formatMs(state.vision.inferenceMs),
                ),
                style = EcoType.monoSmall,
                color = palette.paperMute,
                maxLines = 1,
            )
        }
        IconButton(
            onClick = onTorchToggle,
            modifier = Modifier.size(NowDimens.BandControlTouch),
        ) {
            Icon(
                imageVector = EcoGlyphs.Torch,
                contentDescription = stringResource(R.string.now_camera_torch),
                tint = if (torch) palette.amber else palette.paperDim,
                modifier = Modifier.size(22.dp),
            )
        }
        if (canExpand) {
            IconButton(
                onClick = { onExpandedChange(!expanded) },
                modifier = Modifier.size(NowDimens.BandControlTouch),
            ) {
                Icon(
                    imageVector = EcoGlyphs.ChevronDown,
                    contentDescription = stringResource(
                        if (expanded) R.string.now_camera_collapse else R.string.now_camera_expand,
                    ),
                    tint = palette.paperDim,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer { rotationZ = chevronRotation },
                )
            }
        }
    }
}

@Composable
private fun cameraSummary(state: UiState): String {
    val camera = stringResource(R.string.now_camera)
    val summary = when {
        !state.vision.modelReady -> stringResource(R.string.now_vision_unavailable)
        state.vision.detections.isEmpty() -> stringResource(R.string.now_vision_camera_none)
        else -> {
            val items = state.vision.detections.map { item ->
                stringResource(
                    R.string.vision_detection_description,
                    denominationToWords(item.denomination),
                    formatPercent(item.confidence),
                    formatMs(state.vision.inferenceMs),
                )
            }
            stringResource(
                R.string.now_vision_camera_summary,
                items.joinToString(separator = " "),
            )
        }
    }
    return "$camera. $summary"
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
        } catch (_: Throwable) {
            // A single bad frame must not stop the analysis pipeline.
        } finally {
            image.close()
        }
    }
}
