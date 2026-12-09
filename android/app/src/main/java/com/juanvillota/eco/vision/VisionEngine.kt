package com.juanvillota.eco.vision

import android.content.Context
import android.graphics.Bitmap
import com.juanvillota.eco.contract.VisionPort
import com.juanvillota.eco.contract.VisionResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Baseline stub replaced by the android-ml lane. Preserve the public API used
 * by AppContainer and the ViewModel.
 */
class VisionEngine(private val context: Context) : VisionPort {
    private val state = MutableStateFlow(VisionResult.NOT_READY)
    val results: StateFlow<VisionResult> = state

    override val ready: Boolean get() = false

    suspend fun initialize(): Boolean = false

    override suspend fun ensureReady(): Boolean = false

    override fun lastResult(): VisionResult = state.value

    override suspend fun inspect(): VisionResult = state.value

    suspend fun detectJpeg(bytes: ByteArray): VisionResult = VisionResult.NOT_READY

    suspend fun detect(bitmap: Bitmap): VisionResult = VisionResult.NOT_READY

    suspend fun analyzeAsset(assetName: String): VisionResult? = null

    fun setThreshold(value: Float) = Unit

    fun setCandidateThreshold(value: Float) = Unit

    fun close() = Unit
}
