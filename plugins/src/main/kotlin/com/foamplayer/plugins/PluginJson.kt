package com.foamplayer.plugins

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Small, tolerant helpers shared by the manifest and metadata parsers. */
internal object PluginJson {
    fun parseObject(raw: String): JsonObject =
        Json.parseToJsonElement(raw) as JsonObject

    fun string(obj: JsonObject, name: String): String? = primitiveString(obj[name])

    fun primitiveString(element: JsonElement?): String? {
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive.isString) return primitive.content
        return primitive.content.takeIf { it != "null" }
    }

    fun int(obj: JsonObject, name: String): Int? =
        primitiveString(obj[name])?.toIntOrNull()

    fun long(obj: JsonObject, name: String): Long? =
        primitiveString(obj[name])?.toLongOrNull()

    fun float(obj: JsonObject, name: String): Float? =
        primitiveString(obj[name])?.toFloatOrNull()

    fun bool(obj: JsonObject, name: String): Boolean? =
        when (primitiveString(obj[name])?.lowercase()) {
            "true", "1", "yes", "on" -> true
            "false", "0", "no", "off" -> false
            else -> null
        }
}
