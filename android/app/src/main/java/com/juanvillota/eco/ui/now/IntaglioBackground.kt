package com.juanvillota.eco.ui.now

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.juanvillota.eco.ui.EcoColors
import kotlin.math.max
import kotlin.random.Random

/**
 * The "intaglio plate": one static background behind everything. Gradient,
 * guilloche arcs and seeded grain are computed in `drawWithCache`, so nothing
 * here runs per frame.
 */
@Composable
fun IntaglioBackground(modifier: Modifier = Modifier) {
    val palette = EcoColors
    val grain = remember(palette.isDark) { makeGrain(palette.isDark) }
    val grainShader = remember(grain) {
        ImageShader(grain, TileMode.Repeated, TileMode.Repeated)
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .clearAndSetSemantics { }
            .drawWithCache {
                val dark = palette.isDark
                val base = Brush.verticalGradient(
                    0.0f to if (dark) Color(0xFF0B0E0C) else palette.ink1000,
                    0.4f to if (dark) Color(0xFF090B09) else palette.ink800,
                    1.0f to palette.ink1000,
                )
                val guilloche = palette.amber.copy(alpha = if (dark) 0.03f else 0.05f)
                val hairline = 1.dp.toPx()
                val grainBrush = object : ShaderBrush() {
                    override fun createShader(size: Size): Shader = grainShader
                }
                val vignette = Brush.radialGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.18f),
                    ),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = max(size.width, size.height) * 0.75f,
                )
                onDrawBehind {
                    drawRect(base)
                    val cx = size.width / 2f
                    val lowerCy = size.height * 1.04f
                    for (i in 0..5) {
                        drawCircle(
                            color = guilloche,
                            radius = size.width * (0.45f + 0.16f * i),
                            center = Offset(cx, lowerCy),
                            style = Stroke(width = hairline),
                        )
                    }
                    val upperCy = -size.height * 0.04f
                    drawCircle(guilloche, size.width * 0.90f, Offset(cx, upperCy), style = Stroke(hairline))
                    drawCircle(guilloche, size.width * 1.10f, Offset(cx, upperCy), style = Stroke(hairline))
                    drawRect(grainBrush)
                    drawRect(vignette)
                }
            },
    )
}

/** 96 x 96 white/black noise with alpha 0..10, seeded so it never shimmers. */
private fun makeGrain(dark: Boolean): ImageBitmap {
    val dimension = 96
    val bitmap = Bitmap.createBitmap(dimension, dimension, Bitmap.Config.ARGB_8888)
    val random = Random(0xEC0)
    val ink = if (dark) 255 else 0
    for (y in 0 until dimension) {
        for (x in 0 until dimension) {
            val alpha = random.nextInt(0, 11)
            bitmap.setPixel(
                x,
                y,
                android.graphics.Color.argb(alpha, ink, ink, ink),
            )
        }
    }
    return bitmap.asImageBitmap()
}
