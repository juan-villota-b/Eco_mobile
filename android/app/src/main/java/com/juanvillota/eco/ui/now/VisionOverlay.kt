package com.juanvillota.eco.ui.now

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.juanvillota.eco.contract.MoneyDetection
import com.juanvillota.eco.contract.NormBox
import com.juanvillota.eco.ui.EcoColors
import com.juanvillota.eco.ui.EcoMotionTokens
import com.juanvillota.eco.ui.EcoPalette
import com.juanvillota.eco.ui.EcoType
import com.juanvillota.eco.ui.NowDimens
import com.juanvillota.eco.ui.formatPercent
import com.juanvillota.eco.ui.formatPesos
import kotlin.math.max

/**
 * FILL_CENTER mapping of a normalized box (0..1, origin top-left, already in
 * the rotated analysis frame) onto the overlay view.
 *
 * The analyzer rotates frames to the display orientation, so the only missing
 * piece is the center crop: no extra rotation belongs here.
 */
internal fun NormBox.toViewRect(view: Size, frameW: Int, frameH: Int): Rect {
    val fw = if (frameW > 0) frameW.toFloat() else 480f
    val fh = if (frameH > 0) frameH.toFloat() else 640f
    val s = max(view.width / fw, view.height / fh)
    val dx = (view.width - fw * s) / 2f
    val dy = (view.height - fh * s) / 2f
    return Rect(
        left * fw * s + dx,
        top * fh * s + dy,
        right * fw * s + dx,
        bottom * fh * s + dy,
    )
}

/** The 2:1 note guide. Decorative: the readout repeats every detection. */
@Composable
fun GuideFrame(modifier: Modifier = Modifier) {
    val palette = EcoColors
    Canvas(modifier.fillMaxSize().clearAndSetSemantics { }) {
        val guideWidth = size.width * NowDimens.GuideWidthFraction
        val guideHeight = guideWidth / 2f
        val left = (size.width - guideWidth) / 2f
        val top = (size.height - guideHeight) / 2f
        val radius = NowDimens.GuideRadius.toPx()
        val guide = Rect(left, top, left + guideWidth, top + guideHeight)
        drawRoundRect(
            color = palette.paper.copy(alpha = 0.12f),
            topLeft = guide.topLeft,
            size = guide.size,
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(width = NowDimens.GuideStroke.toPx()),
        )
        val tickLength = NowDimens.GuideTickLength.toPx()
        val tickStroke = NowDimens.GuideTickStroke.toPx()
        val tickColor = palette.paper.copy(alpha = 0.20f)
        val corners = listOf(
            guide.topLeft to (1f to 1f),
            guide.topRight to (-1f to 1f),
            guide.bottomLeft to (1f to -1f),
            guide.bottomRight to (-1f to -1f),
        )
        for ((corner, direction) in corners) {
            val (sx, sy) = direction
            drawLine(
                color = tickColor,
                start = corner,
                end = Offset(corner.x + tickLength * sx, corner.y),
                strokeWidth = tickStroke,
            )
            drawLine(
                color = tickColor,
                start = corner,
                end = Offset(corner.x, corner.y + tickLength * sy),
                strokeWidth = tickStroke,
            )
        }
    }
}

/**
 * Confirmed detection boxes (2 dp mint + 10 % outer glow) and candidate boxes
 * (45 % mint), each with a label chip. Purely decorative for accessibility:
 * the band exposes one summary and this Canvas exposes nothing.
 */
@Composable
fun VisionOverlay(
    detections: List<MoneyDetection>,
    candidates: List<MoneyDetection>,
    frameWidth: Int,
    frameHeight: Int,
    modifier: Modifier = Modifier,
) {
    val palette = EcoColors
    val type = EcoType
    val motion = EcoMotionTokens
    val measurer = rememberTextMeasurer()

    val identity = detections.joinToString("|") { "${it.denomination}@${it.box.left}" } +
        "#" + candidates.joinToString("|") { "${it.denomination}@${it.box.left}" }
    val reveal = remember { Animatable(1f) }
    LaunchedEffect(identity) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(if (motion.reduce) 0 else NowDimens.VisionDrawMs))
    }

    val amountStyle = TextStyle(
        fontSize = type.amountVision.fontSize * 0.82f,
        lineHeight = type.amountVision.lineHeight,
        fontWeight = type.amountVision.fontWeight,
        fontFamily = type.amountVision.fontFamily,
        fontFeatureSettings = type.amountVision.fontFeatureSettings,
        color = palette.paper,
    )
    val candidateAmountStyle = amountStyle.copy(color = palette.paperDim)
    val confidenceStyle = type.monoSmall.copy(color = palette.mint)
    val candidateConfidenceStyle = type.monoSmall.copy(color = palette.paperMute)

    Canvas(modifier.fillMaxSize().clearAndSetSemantics { }) {
        val view = size
        val alpha = reveal.value
        val placedChips = ArrayList<Rect>(4)
        var labels = 0

        val confirmed = detections.sortedByDescending { it.box.area }
        for (detection in confirmed) {
            val rect = detection.box.toViewRect(view, frameWidth, frameHeight)
            drawConfirmedBox(rect, palette, alpha)
            if (labels < 4) {
                val amount = formatPesos(detection.denomination.toLong())
                val confidence = formatPercent(detection.confidence).toString()
                val chip = layoutChip(
                    rect = rect,
                    amount = amount,
                    confidence = confidence,
                    amountStyle = amountStyle,
                    confidenceStyle = confidenceStyle,
                    measurer = measurer,
                    placed = placedChips,
                )
                drawChip(
                    chip = chip,
                    amount = amount,
                    confidence = confidence,
                    amountStyle = amountStyle,
                    confidenceStyle = confidenceStyle,
                    measurer = measurer,
                    palette = palette,
                    borderAlpha = 0.45f,
                    alpha = alpha,
                )
                placedChips += chip.rect
                labels += 1
            }
        }

        for (candidate in candidates) {
            val rect = candidate.box.toViewRect(view, frameWidth, frameHeight)
            drawCandidateBox(rect, palette)
            if (labels < 4) {
                val amount = formatPesos(candidate.denomination.toLong()) + "?"
                val confidence = formatPercent(candidate.confidence).toString()
                val chip = layoutChip(
                    rect = rect,
                    amount = amount,
                    confidence = confidence,
                    amountStyle = candidateAmountStyle,
                    confidenceStyle = candidateConfidenceStyle,
                    measurer = measurer,
                    placed = placedChips,
                )
                drawChip(
                    chip = chip,
                    amount = amount,
                    confidence = confidence,
                    amountStyle = candidateAmountStyle,
                    confidenceStyle = candidateConfidenceStyle,
                    measurer = measurer,
                    palette = palette,
                    borderAlpha = 0.25f,
                    alpha = 1f,
                )
                placedChips += chip.rect
                labels += 1
            }
        }
    }
}

private class ChipLayout(
    val rect: Rect,
    val amountTopLeft: Offset,
    val confidenceTopLeft: Offset,
)

private fun DrawScope.drawConfirmedBox(rect: Rect, palette: EcoPalette, alpha: Float) {
    val radius = CornerRadius(NowDimens.BoxRadius.toPx())
    drawRoundRect(
        color = palette.mint.copy(alpha = 0.10f * alpha),
        topLeft = rect.topLeft,
        size = rect.size,
        cornerRadius = radius,
        style = Stroke(width = NowDimens.BoxGlowStroke.toPx()),
    )
    drawRoundRect(
        color = palette.mint.copy(alpha = alpha),
        topLeft = rect.topLeft,
        size = rect.size,
        cornerRadius = radius,
        style = Stroke(width = NowDimens.BoxStroke.toPx()),
    )
}

private fun DrawScope.drawCandidateBox(rect: Rect, palette: EcoPalette) {
    drawRoundRect(
        color = palette.mint.copy(alpha = 0.45f),
        topLeft = rect.topLeft,
        size = rect.size,
        cornerRadius = CornerRadius(NowDimens.BoxRadius.toPx()),
        style = Stroke(width = NowDimens.CandidateStroke.toPx()),
    )
}

private fun DrawScope.layoutChip(
    rect: Rect,
    amount: String,
    confidence: String,
    amountStyle: TextStyle,
    confidenceStyle: TextStyle,
    measurer: TextMeasurer,
    placed: List<Rect>,
): ChipLayout {
    val amountLayout = measurer.measure(AnnotatedString(amount), amountStyle, maxLines = 1)
    val confidenceLayout = measurer.measure(AnnotatedString("$confidence %"), confidenceStyle, maxLines = 1)
    val padding = 8.dp.toPx()
    val gap = 6.dp.toPx()
    val chipHeight = NowDimens.LabelChipHeight.toPx()
    val chipWidth = padding * 2 + amountLayout.size.width + gap + confidenceLayout.size.width
    val gapAbove = NowDimens.LabelChipGap.toPx()
    var top = rect.top - chipHeight - gapAbove
    if (rect.top < 28.dp.toPx()) top = rect.top + gapAbove
    val left = rect.left.coerceIn(0f, (size.width - chipWidth).coerceAtLeast(0f))
    var chip = Rect(left, top, left + chipWidth, top + chipHeight)
    var guard = 0
    while (placed.any { it.overlaps(chip) } && guard < 8) {
        top += 22.dp.toPx()
        chip = Rect(left, top, left + chipWidth, top + chipHeight)
        guard += 1
    }
    return ChipLayout(
        rect = chip,
        amountTopLeft = Offset(left + padding, top + (chipHeight - amountLayout.size.height) / 2f),
        confidenceTopLeft = Offset(
            left + padding + amountLayout.size.width + gap,
            top + (chipHeight - confidenceLayout.size.height) / 2f,
        ),
    )
}

private fun DrawScope.drawChip(
    chip: ChipLayout,
    amount: String,
    confidence: String,
    amountStyle: TextStyle,
    confidenceStyle: TextStyle,
    measurer: TextMeasurer,
    palette: EcoPalette,
    borderAlpha: Float,
    alpha: Float,
) {
    val radius = CornerRadius(NowDimens.LabelChipRadius.toPx())
    drawRoundRect(
        color = palette.chipScrim.copy(alpha = 0.92f * alpha),
        topLeft = chip.rect.topLeft,
        size = chip.rect.size,
        cornerRadius = radius,
    )
    drawRoundRect(
        color = palette.mint.copy(alpha = borderAlpha * alpha),
        topLeft = chip.rect.topLeft,
        size = chip.rect.size,
        cornerRadius = radius,
        style = Stroke(width = 1.dp.toPx()),
    )
    drawText(
        textLayoutResult = measurer.measure(
            AnnotatedString(amount),
            amountStyle.withAlpha(alpha),
            maxLines = 1,
        ),
        topLeft = chip.amountTopLeft,
    )
    drawText(
        textLayoutResult = measurer.measure(
            AnnotatedString("$confidence %"),
            confidenceStyle.withAlpha(alpha),
            maxLines = 1,
        ),
        topLeft = chip.confidenceTopLeft,
    )
}

private fun TextStyle.withAlpha(alpha: Float): TextStyle =
    if (alpha >= 1f) this else copy(color = (color.takeIf { it != Color.Unspecified } ?: Color.White).copy(alpha = alpha))
