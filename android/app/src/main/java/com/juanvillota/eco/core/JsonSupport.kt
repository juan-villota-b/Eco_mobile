package com.juanvillota.eco.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * JSON helpers shared by the on-disk stores.
 *
 * All stores use plain JSON files written through a temporary file plus an
 * atomic rename. Corruption and IO errors are absorbed so a broken file can
 * never crash the assistant.
 */
internal object JsonSupport {
    val format: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val pretty: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = true
    }

    fun readText(file: File?): String? = try {
        if (file != null && file.isFile) file.readText(Charsets.UTF_8) else null
    } catch (_: Exception) {
        null
    }

    fun writeText(file: File?, content: String): Boolean {
        if (file == null) return false
        var temp: File? = null
        return try {
            val parent = file.absoluteFile.parentFile ?: return false
            if (!parent.exists() && !parent.mkdirs()) return false
            temp = File.createTempFile(".${file.name}.", ".tmp", parent)
            temp.writeText(content, Charsets.UTF_8)
            try {
                Files.move(
                    temp.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            true
        } catch (_: Exception) {
            temp?.delete()
            false
        }
    }

    fun parseObject(text: String?): JsonObject? = try {
        if (text.isNullOrBlank()) null
        else format.parseToJsonElement(text) as? JsonObject
    } catch (_: Exception) {
        null
    }

    fun parseElement(text: String?): JsonElement? = try {
        if (text.isNullOrBlank()) null else format.parseToJsonElement(text)
    } catch (_: Exception) {
        null
    }

    fun encode(element: JsonElement, prettyPrint: Boolean = false): String =
        if (prettyPrint) {
            pretty.encodeToString(JsonElement.serializer(), element)
        } else {
            format.encodeToString(JsonElement.serializer(), element)
        }

    fun objOf(vararg pairs: Pair<String, Any?>): JsonObject = buildJsonObject {
        pairs.forEach { (key, value) -> putAny(key, value) }
    }

    private fun JsonObjectBuilder.putAny(key: String, value: Any?) {
        when (value) {
            null -> put(key, JsonNull)
            is String -> put(key, value)
            is Boolean -> put(key, value)
            is Int -> put(key, value)
            is Long -> put(key, value)
            is Float -> if (value.isFinite()) put(key, value) else put(key, JsonNull)
            is Double -> if (value.isFinite()) put(key, value) else put(key, JsonNull)
            is JsonElement -> put(key, value)
            is Map<*, *> -> put(key, mapToJson(value))
            is Iterable<*> -> put(key, listToJson(value))
            else -> put(key, value.toString())
        }
    }

    private fun mapToJson(value: Map<*, *>): JsonObject = buildJsonObject {
        value.forEach { (key, item) -> putAny(key.toString().take(60), item) }
    }

    private fun listToJson(value: Iterable<*>): JsonArray = buildJsonArray {
        value.forEach { item ->
            when (item) {
                null -> add(JsonNull)
                is JsonElement -> add(item)
                is String -> add(JsonPrimitive(item))
                is Boolean -> add(JsonPrimitive(item))
                is Int -> add(JsonPrimitive(item))
                is Long -> add(JsonPrimitive(item))
                is Float -> add(JsonPrimitive(item))
                is Double -> add(JsonPrimitive(item))
                is Map<*, *> -> add(mapToJson(item))
                is Iterable<*> -> add(listToJson(item))
                else -> add(JsonPrimitive(item.toString().take(500)))
            }
        }
    }

    /** Converts a JSON scalar into plain Kotlin values for in-memory aggregation. */
    fun toAny(element: JsonElement?): Any? = when (element) {
        null, is JsonNull -> null
        is JsonObject -> element.toString()
        is JsonArray -> element.toString()
        is JsonPrimitive -> when {
            element.isString -> element.contentOrNull
            element.contentOrNull == "true" -> true
            element.contentOrNull == "false" -> false
            else -> element.contentOrNull
        }
    }
}

internal fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.long(key: String): Long? =
    string(key)?.toLongOrNull() ?: string(key)?.toDoubleOrNull()?.toLong()

internal fun JsonObject.int(key: String): Int? =
    string(key)?.toIntOrNull() ?: string(key)?.toDoubleOrNull()?.toInt()

internal fun JsonObject.double(key: String): Double? = string(key)?.toDoubleOrNull()

internal fun JsonObject.boolean(key: String): Boolean? = string(key)?.toBooleanStrictOrNull()

internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.array(key: String): JsonArray? = this[key] as? JsonArray
