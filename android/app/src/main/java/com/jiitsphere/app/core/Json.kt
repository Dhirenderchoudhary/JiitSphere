package com.jiitsphere.app.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The portal sends numbers as strings and strings as numbers, so responses are read loosely. */
typealias J = JsonElement

operator fun J?.get(key: String): J = (this as? JsonObject)?.get(key) ?: JsonNull

val J?.isNull: Boolean get() = this == null || this is JsonNull

val J?.str: String?
    get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

val J?.dbl: Double?
    get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.trim()?.toDoubleOrNull()

val J?.int: Int?
    get() = dbl?.takeIf { it.isFinite() }?.toInt()

val J?.bool: Boolean?
    get() {
        val p = (this as? JsonPrimitive)?.takeIf { it !is JsonNull } ?: return null
        return when (p.content.lowercase()) {
            "true", "1", "yes" -> true
            "false", "0", "no" -> false
            else -> null
        }
    }

val J?.arr: List<J> get() = (this as? JsonArray) ?: emptyList()
val J?.obj: Map<String, J> get() = (this as? JsonObject) ?: emptyMap()

private val parser = Json { isLenient = true; ignoreUnknownKeys = true }

fun parseJson(text: String): J = runCatching { parser.parseToJsonElement(text) }.getOrDefault(JsonNull)
