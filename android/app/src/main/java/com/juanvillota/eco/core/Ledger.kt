package com.juanvillota.eco.core

import android.content.Context
import com.juanvillota.eco.contract.CountUpdate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.io.File

/**
 * Counts one banknote per presentation and avoids duplicate camera frames.
 *
 * A bill is counted once when it enters the frame. Repeated frames of the same
 * bill are ignored; a different bill counts immediately, and the same bill can
 * be counted again after it leaves the frame for [ABSENCE_GAP] seconds or when
 * the user asks explicitly through [addManual].
 *
 * The ledger is plain JSON on disk so a blind user keeps the total across
 * reloads without any cloud account.
 */
class Ledger(path: File?) {
    constructor(context: Context) : this(File(context.filesDir, "eco/ledger.json"))

    private data class Entry(val denomination: Int, val at: Long)

    private val lock = Any()
    private val entries = ArrayList<Entry>()
    private var counting = false
    private var present: List<Int>? = null
    private var ambiguous = false
    private var lastSeen = 0.0
    private var lastAdd = 0.0

    private val path: File? = path

    init {
        load()
    }

    fun start(): CountUpdate = synchronized(lock) {
        entries.clear()
        counting = true
        present = null
        ambiguous = false
        lastSeen = 0.0
        lastAdd = 0.0
        save()
        build(null)
    }

    fun stop(): CountUpdate = synchronized(lock) {
        counting = false
        present = null
        ambiguous = false
        save()
        build(null)
    }

    /**
     * Registers a new presentation. Repeated frames of the same bill are
     * ignored. [now] is a monotonic timestamp in seconds; tests inject it.
     */
    fun observe(denominations: List<Int>, now: Double = monotonicSeconds()): CountUpdate =
        synchronized(lock) {
            if (!counting) return@synchronized build(null)
            val values = denominations.map { it }.sorted()
            if (values.isEmpty()) {
                if (present != null && now - lastSeen >= ABSENCE_GAP) {
                    present = null
                    ambiguous = false
                }
                return@synchronized build(null)
            }

            lastSeen = now
            if (values.size != 1) {
                present = values
                ambiguous = true
                return@synchronized build(null)
            }

            val value = values[0]
            if (!SpanishNumbers.isDenomination(value)) return@synchronized build(null)

            var newPresentation = present == null
            val changed = present != null && present != values
            if (ambiguous) newPresentation = false
            if (!newPresentation && !changed) return@synchronized build(null)
            if (now - lastAdd < MIN_REPEAT_GAP) {
                present = values
                return@synchronized build(null)
            }

            present = values
            ambiguous = false
            append(value)
            lastAdd = now
            build(value)
        }

    /**
     * Counts the bill in front of the camera even when it is the same value,
     * for the explicit "count this one" action.
     */
    fun addManual(denomination: Int): CountUpdate = synchronized(lock) {
        if (!counting || !SpanishNumbers.isDenomination(denomination)) {
            return@synchronized build(null)
        }
        val now = monotonicSeconds()
        append(denomination)
        present = listOf(denomination)
        ambiguous = false
        lastSeen = now
        lastAdd = now
        build(denomination)
    }

    fun undo(): CountUpdate = synchronized(lock) {
        if (entries.isNotEmpty()) entries.removeAt(entries.lastIndex)
        save()
        build(null)
    }

    fun reset(): CountUpdate = synchronized(lock) {
        entries.clear()
        present = null
        ambiguous = false
        save()
        build(null)
    }

    fun snapshot(): CountUpdate = synchronized(lock) { build(null) }

    private fun append(denomination: Int) {
        entries += Entry(denomination, System.currentTimeMillis())
        if (entries.size > MAX_ENTRIES) {
            val trimmed = entries.takeLast(MAX_ENTRIES)
            entries.clear()
            entries.addAll(trimmed)
        }
        save()
    }

    private fun build(added: Int?): CountUpdate {
        val byDenomination = LinkedHashMap<Int, Int>()
        var total = 0L
        for (entry in entries) {
            byDenomination[entry.denomination] = (byDenomination[entry.denomination] ?: 0) + 1
            total += entry.denomination.toLong()
        }
        return CountUpdate(
            added = added,
            total = total,
            count = entries.size,
            byDenomination = byDenomination,
            counting = counting,
        )
    }

    private fun load() {
        val payload = JsonSupport.parseObject(JsonSupport.readText(path)) ?: return
        val rawEntries = payload.array("entries") as? JsonArray ?: return
        val loaded = ArrayList<Entry>()
        for (element in rawEntries) {
            val item = element as? JsonObject ?: continue
            val denomination = item.int("denomination") ?: continue
            if (!SpanishNumbers.isDenomination(denomination)) continue
            loaded += Entry(denomination, item.long("at") ?: 0L)
        }
        entries.clear()
        entries.addAll(loaded.takeLast(MAX_ENTRIES))
    }

    private fun save() {
        if (path == null) return
        val payload = JsonSupport.objOf(
            "entries" to entries.map { JsonSupport.objOf("denomination" to it.denomination, "at" to it.at) },
            "updated_at" to System.currentTimeMillis(),
        )
        JsonSupport.writeText(path, JsonSupport.encode(payload))
    }

    companion object {
        const val ABSENCE_GAP: Double = 0.6
        const val MIN_REPEAT_GAP: Double = 0.6
        const val MAX_ENTRIES: Int = 2_000

        private fun monotonicSeconds(): Double = System.nanoTime() / 1_000_000_000.0
    }
}
