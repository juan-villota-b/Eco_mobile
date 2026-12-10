package com.juanvillota.eco.ui.now

import androidx.compose.ui.geometry.Size
import com.juanvillota.eco.contract.NormBox
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pure mapping tests for the FILL_CENTER overlay used by the camera band. */
class VisionOverlayTest {

    private val epsilon = 0.01f

    @Test
    fun mapsNormalizedBoxWithCenterCrop() {
        val rect = NormBox(0.3f, 0.45f, 0.7f, 0.55f)
            .toViewRect(Size(379f, 168f), frameW = 480, frameH = 640)

        assertEquals(113.7f, rect.left, epsilon)
        assertEquals(265.3f, rect.right, epsilon)
        assertEquals(58.73f, rect.top, epsilon)
        assertEquals(109.27f, rect.bottom, epsilon)
    }

    @Test
    fun fallsBackToPortraitAnalysisFrame() {
        val rect = NormBox(0f, 0f, 1f, 1f)
            .toViewRect(Size(480f, 640f), frameW = 0, frameH = 0)

        assertEquals(0f, rect.left, epsilon)
        assertEquals(0f, rect.top, epsilon)
        assertEquals(480f, rect.right, epsilon)
        assertEquals(640f, rect.bottom, epsilon)
    }

    @Test
    fun mapsLandscapeFrameByWidth() {
        val rect = NormBox(0.25f, 0.25f, 0.75f, 0.75f)
            .toViewRect(Size(640f, 360f), frameW = 640, frameH = 480)

        assertEquals(160f, rect.left, epsilon)
        assertEquals(480f, rect.right, epsilon)
        assertEquals(60f, rect.top, epsilon)
        assertEquals(300f, rect.bottom, epsilon)
    }
}
