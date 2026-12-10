package com.juanvillota.eco.nlu

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale
import kotlin.math.exp
import kotlin.math.sqrt

data class IntentDecision(
    val tool: String?,
    val confidence: Float,
    val margin: Float,
    val chat: Boolean,
    val needsClarification: Boolean,
    val top: List<Pair<String, Float>>,
)

/**
 * Pure-Kotlin text intent router. The model is trained offline with
 * scikit-learn (TF-IDF word + char n-grams, logistic regression) and exported
 * to `assets/intent_model.json`. No LLM, no transformer, no network.
 */
class IntentRouter(private val context: Context) {

    private data class Model(
        val classes: Array<String>,
        val vocab: HashMap<String, Int>,
        val idf: FloatArray,
        val coef: Array<FloatArray>,
        val intercept: FloatArray,
    )

    @Volatile
    private var model: Model? = null

    val ready: Boolean get() = model != null

    /** Loads and parses the model. Call from an IO coroutine. */
    fun load() {
        if (model != null) return
        val text = context.assets.open(MODEL_ASSET).bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        val classesJson = root.getJSONArray("classes")
        val classes = Array(classesJson.length()) { classesJson.getString(it) }
        val vocabJson = root.getJSONObject("vocab")
        val vocab = HashMap<String, Int>(vocabJson.length() * 2)
        for (key in vocabJson.keys()) vocab[key] = vocabJson.getInt(key)
        val idf = root.getJSONArray("idf").toFloatArray()
        val coefJson = root.getJSONArray("coef")
        val coef = Array(classes.size) { row ->
            coefJson.getJSONArray(row).toFloatArray()
        }
        val intercept = root.getJSONArray("intercept").toFloatArray()
        model = Model(classes, vocab, idf, coef, intercept)
        Log.i(TAG, "router loaded: ${classes.size} classes, ${vocab.size} features")
    }

    fun route(text: String): IntentDecision? {
        val m = model ?: return null
        val counts = HashMap<String, Int>(64)
        for (feature in TextFeatures.features(text)) {
            counts[feature] = (counts[feature] ?: 0) + 1
        }
        if (counts.isEmpty()) {
            return IntentDecision(null, 0f, 0f, false, true, emptyList())
        }
        val present = ArrayList<Int>(counts.size)
        val values = ArrayList<Float>(counts.size)
        var normSq = 0f
        for ((feature, count) in counts) {
            val index = m.vocab[feature] ?: continue
            val value = count.toFloat() * m.idf[index]
            present.add(index)
            values.add(value)
            normSq += value * value
        }
        if (present.isEmpty() || normSq <= 0f) {
            return IntentDecision(null, 0f, 0f, false, true, emptyList())
        }
        val norm = sqrt(normSq)
        val logits = FloatArray(m.classes.size)
        for (c in m.classes.indices) {
            var sum = m.intercept[c]
            val row = m.coef[c]
            for (i in present.indices) {
                sum += row[present[i]] * (values[i] / norm)
            }
            logits[c] = sum
        }
        val probs = softmax(logits)
        val order = m.classes.indices.sortedByDescending { probs[it] }
        val top = order.take(3).map { m.classes[it] to probs[it] }
        val best = top.first()
        val second = top.getOrElse(1) { "" to 0f }
        val label = best.first
        val confidence = best.second
        val margin = confidence - second.second
        val isChat = label == "chat"
        val tool = if (label == "chat" || label == "unknown") null else label
        val critical = tool != null && tool in CRITICAL
        val threshold = if (critical) 0.45f else 0.30f
        val needsClarification = tool == null ||
            confidence < threshold ||
            margin < 0.06f
        Log.i(
            TAG,
            "route text=${text.take(80)} label=$label p=${"%.2f".format(confidence)} " +
                "margin=${"%.2f".format(margin)} tool=$tool clarify=$needsClarification",
        )
        return IntentDecision(
            tool = tool,
            confidence = confidence,
            margin = margin,
            chat = isChat && !needsClarification,
            needsClarification = needsClarification,
            top = top,
        )
    }

    private fun softmax(logits: FloatArray): FloatArray {
        var max = Float.NEGATIVE_INFINITY
        for (v in logits) if (v > max) max = v
        var sum = 0.0f
        val out = FloatArray(logits.size)
        for (i in logits.indices) {
            val e = exp((logits[i] - max).toDouble()).toFloat()
            out[i] = e
            sum += e
        }
        if (sum <= 0f) return out
        for (i in out.indices) out[i] /= sum
        return out
    }

    private fun org.json.JSONArray.toFloatArray(): FloatArray {
        val out = FloatArray(length())
        for (i in 0 until length()) out[i] = getDouble(i).toFloat()
        return out
    }

    private companion object {
        const val TAG = "EcoRouter"
        const val MODEL_ASSET = "intent_model.json"
        val CRITICAL = setOf(
            "wallet_open", "wallet_summary", "wallet_reset",
            "expense_add", "expense_total", "expense_list",
            "reminder", "reminder_clock", "reminder_list", "reminder_cancel",
            "count_start", "count_add", "count_stop", "count_total",
            "math", "percent", "change", "inspect_money",
        )
    }
}

internal object TextFeatures {
    fun normalize(raw: String): String {
        var s = raw.lowercase(Locale.ROOT).trim()
        s = Normalizer.normalize(s, Normalizer.Form.NFD)
        s = s.replace(Regex("\\p{M}+"), "")
        s = s.replace(Regex("[^a-z0-9% ]+"), " ")
        s = s.replace(Regex("\\s+"), " ").trim()
        return s
    }

    fun features(raw: String): List<String> {
        val text = normalize(raw)
        if (text.isEmpty()) return emptyList()
        val out = ArrayList<String>(text.length * 3)
        for (word in text.split(' ')) {
            if (word.isNotEmpty()) out.add("w:$word")
        }
        for (n in 3..5) {
            var i = 0
            while (i + n <= text.length) {
                out.add(text.substring(i, i + n))
                i++
            }
        }
        return out
    }
}
