package com.juanvillota.eco.ui.now

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * The engraved icon language of "Ahora": 17 bespoke glyphs on a 24 x 24 grid,
 * 1.8 dp stroke with round caps. No Material icon set is used on this screen;
 * `material-icons-extended` is intentionally not a dependency.
 */
object EcoGlyphs {
    val Mic: ImageVector = glyph("eco_mic") {
        moveTo(12f, 3.2f)
        curveTo(13.8f, 3.2f, 15.2f, 4.6f, 15.2f, 6.4f)
        lineTo(15.2f, 11.2f)
        curveTo(15.2f, 13f, 13.8f, 14.4f, 12f, 14.4f)
        curveTo(10.2f, 14.4f, 8.8f, 13f, 8.8f, 11.2f)
        lineTo(8.8f, 6.4f)
        curveTo(8.8f, 4.6f, 10.2f, 3.2f, 12f, 3.2f)
        close()
        moveTo(6.2f, 11.2f)
        lineTo(6.2f, 11.6f)
        curveTo(6.2f, 14.8f, 8.8f, 17.4f, 12f, 17.4f)
        curveTo(15.2f, 17.4f, 17.8f, 14.8f, 17.8f, 11.6f)
        lineTo(17.8f, 11.2f)
        moveTo(12f, 17.4f)
        lineTo(12f, 20.6f)
        moveTo(8.6f, 20.6f)
        lineTo(15.4f, 20.6f)
    }

    /** Five bars, used while the microphone is live. */
    val VuMeter: ImageVector = glyph("eco_vumeter") {
        moveTo(4.5f, 12.2f)
        lineTo(4.5f, 18f)
        moveTo(8.25f, 8.4f)
        lineTo(8.25f, 18f)
        moveTo(12f, 4.6f)
        lineTo(12f, 18f)
        moveTo(15.75f, 8.4f)
        lineTo(15.75f, 18f)
        moveTo(19.5f, 12.2f)
        lineTo(19.5f, 18f)
    }

    val Keyboard: ImageVector = glyph("eco_keyboard") {
        moveTo(4.5f, 6.5f)
        lineTo(19.5f, 6.5f)
        lineTo(19.5f, 17.5f)
        lineTo(4.5f, 17.5f)
        close()
        moveTo(6.8f, 10.5f)
        lineTo(8.2f, 10.5f)
        moveTo(10.3f, 10.5f)
        lineTo(11.7f, 10.5f)
        moveTo(13.8f, 10.5f)
        lineTo(15.2f, 10.5f)
        moveTo(17.3f, 10.5f)
        lineTo(17.9f, 10.5f)
        moveTo(8.2f, 14.2f)
        lineTo(15.8f, 14.2f)
    }

    val Sliders: ImageVector = glyph("eco_sliders") {
        moveTo(4f, 7f)
        lineTo(20f, 7f)
        circle(15.4f, 7f, 2.1f)
        moveTo(4f, 12f)
        lineTo(20f, 12f)
        circle(8.6f, 12f, 2.1f)
        moveTo(4f, 17f)
        lineTo(20f, 17f)
        circle(14.2f, 17f, 2.1f)
    }

    val Repeat: ImageVector = glyph("eco_repeat") {
        moveTo(4.5f, 9.5f)
        curveTo(4.5f, 6.6f, 6.8f, 4.3f, 9.7f, 4.3f)
        lineTo(16f, 4.3f)
        moveTo(13.4f, 1.7f)
        lineTo(16f, 4.3f)
        lineTo(13.4f, 6.9f)
        moveTo(19.5f, 14.5f)
        curveTo(19.5f, 17.4f, 17.2f, 19.7f, 14.3f, 19.7f)
        lineTo(8f, 19.7f)
        moveTo(10.6f, 17.1f)
        lineTo(8f, 19.7f)
        lineTo(10.6f, 22.3f)
    }

    val Stop: ImageVector = glyph("eco_stop") {
        moveTo(6f, 6f)
        lineTo(18f, 6f)
        lineTo(18f, 18f)
        lineTo(6f, 18f)
        close()
    }

    val Camera: ImageVector = glyph("eco_camera") {
        moveTo(5.4f, 7f)
        lineTo(18.6f, 7f)
        lineTo(18.6f, 19.3f)
        lineTo(5.4f, 19.3f)
        close()
        moveTo(9.2f, 7f)
        lineTo(10.4f, 4.4f)
        lineTo(13.6f, 4.4f)
        lineTo(14.8f, 7f)
        circle(12f, 13.1f, 3.9f)
    }

    val CameraOff: ImageVector = glyph("eco_camera_off") {
        moveTo(5.4f, 7f)
        lineTo(18.6f, 7f)
        lineTo(18.6f, 19.3f)
        lineTo(5.4f, 19.3f)
        close()
        moveTo(9.2f, 7f)
        lineTo(10.4f, 4.4f)
        lineTo(13.6f, 4.4f)
        lineTo(14.8f, 7f)
        circle(12f, 13.1f, 3.9f)
        moveTo(4f, 4f)
        lineTo(20f, 20f)
    }

    val Torch: ImageVector = glyph("eco_torch") {
        circle(12f, 12f, 3.2f)
        moveTo(12f, 2.5f)
        lineTo(12f, 4.5f)
        moveTo(12f, 19.5f)
        lineTo(12f, 21.5f)
        moveTo(2.5f, 12f)
        lineTo(4.5f, 12f)
        moveTo(19.5f, 12f)
        lineTo(21.5f, 12f)
        moveTo(5.3f, 5.3f)
        lineTo(6.7f, 6.7f)
        moveTo(17.3f, 17.3f)
        lineTo(18.7f, 18.7f)
        moveTo(18.7f, 5.3f)
        lineTo(17.3f, 6.7f)
        moveTo(6.7f, 17.3f)
        lineTo(5.3f, 18.7f)
    }

    val ChevronDown: ImageVector = glyph("eco_chevron_down") {
        moveTo(6f, 9f)
        lineTo(12f, 15f)
        lineTo(18f, 9f)
    }

    val Send: ImageVector = glyph("eco_send") {
        moveTo(20.5f, 3.5f)
        lineTo(3.5f, 10.4f)
        lineTo(10.8f, 13.2f)
        lineTo(13.6f, 20.5f)
        close()
    }

    val Hand: ImageVector = glyph("eco_hand") {
        moveTo(7.6f, 12.2f)
        lineTo(7.6f, 7.4f)
        moveTo(10.6f, 11.4f)
        lineTo(10.6f, 5.2f)
        moveTo(13.6f, 11.4f)
        lineTo(13.6f, 6.4f)
        moveTo(16.6f, 12.4f)
        lineTo(16.6f, 8.4f)
        moveTo(16.6f, 12.6f)
        curveTo(16.6f, 16.8f, 14f, 20.2f, 10.6f, 20.2f)
        curveTo(7.2f, 20.2f, 5.6f, 17.4f, 5.6f, 14.6f)
        lineTo(5.6f, 12.4f)
        curveTo(5.6f, 11.2f, 7.2f, 11.2f, 7.2f, 12.4f)
        lineTo(7.2f, 14.2f)
    }

    val Note: ImageVector = glyph("eco_note") {
        moveTo(4.4f, 6.6f)
        lineTo(19.6f, 6.6f)
        lineTo(19.6f, 17.4f)
        lineTo(4.4f, 17.4f)
        close()
        circle(12f, 12f, 2.9f)
        moveTo(7.2f, 9.6f)
        lineTo(7.2f, 14.4f)
        moveTo(16.8f, 9.6f)
        lineTo(16.8f, 14.4f)
    }

    val Plus: ImageVector = glyph("eco_plus") {
        moveTo(12f, 4.5f)
        lineTo(12f, 19.5f)
        moveTo(4.5f, 12f)
        lineTo(19.5f, 12f)
    }

    val Undo: ImageVector = glyph("eco_undo") {
        moveTo(8.5f, 6.5f)
        lineTo(4.5f, 10.5f)
        lineTo(8.5f, 14.5f)
        moveTo(4.5f, 10.5f)
        lineTo(14f, 10.5f)
        curveTo(17.3f, 10.5f, 20f, 13.2f, 20f, 16.5f)
        lineTo(20f, 19f)
    }

    val Sigma: ImageVector = glyph("eco_sigma") {
        moveTo(18f, 5f)
        lineTo(7f, 5f)
        lineTo(13f, 12f)
        lineTo(7f, 19f)
        lineTo(18f, 19f)
    }

    val Check: ImageVector = glyph("eco_check") {
        moveTo(5f, 12.5f)
        lineTo(10f, 17.5f)
        lineTo(19f, 7f)
    }
}

private fun glyph(
    name: String,
    path: PathBuilder.() -> Unit,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        strokeLineMiter = 4f,
        pathFillType = PathFillType.NonZero,
        pathBuilder = path,
    )
}.build()

private fun PathBuilder.circle(cx: Float, cy: Float, radius: Float) {
    moveTo(cx + radius, cy)
    arcTo(radius, radius, 0f, true, true, cx - radius, cy)
    arcTo(radius, radius, 0f, true, true, cx + radius, cy)
    close()
}
