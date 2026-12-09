package com.juanvillota.eco.core

import android.content.Context
import com.juanvillota.eco.contract.CountUpdate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Baseline stub replaced by the android-core lane. Kept minimal so every lane
 * can compile while the deterministic core is under construction.
 */
class Ledger(context: Context) {
    private val state = MutableStateFlow(CountUpdate())

    fun start(): CountUpdate = CountUpdate(counting = true).also { state.value = it }
    fun stop(): CountUpdate = state.value.copy(counting = false).also { state.value = it }
    fun observe(denominations: List<Int>, now: Long = System.nanoTime()): CountUpdate = state.value
    fun addManual(denomination: Int): CountUpdate = state.value
    fun undo(): CountUpdate = state.value
    fun reset(): CountUpdate = CountUpdate().also { state.value = it }
    fun snapshot(): CountUpdate = state.value
}
