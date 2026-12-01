package ai.factoredui.compose.host

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Where a served app reads its spec and sends its actions. Both are relative to the page when the app names no base. */
data class AppEndpoints(val spec: String, val action: String)

fun appEndpointsOf(base: String?): AppEndpoints {
    val trimmed = base?.trim().orEmpty()
    if (trimmed.isEmpty()) return AppEndpoints("spec", "action")
    val root = trimmed.trimEnd('/')
    return AppEndpoints("$root/spec", "$root/action")
}

private fun jsonOfValue(value: Any?): JsonElement = when (value) {
    null -> JsonNull
    is String -> JsonPrimitive(value)
    is Boolean -> JsonPrimitive(value)
    is Number -> JsonPrimitive(value)
    is Map<*, *> -> buildJsonObject { value.forEach { (key, inner) -> put(key.toString(), jsonOfValue(inner)) } }
    is List<*> -> JsonArray(value.map(::jsonOfValue))
    else -> JsonPrimitive(value.toString())
}

/** The body a host POSTs to its action endpoint: `{ "action": name, "params": {...} }`. */
fun actionRequestBody(name: String, params: Map<String, Any?>): String = buildJsonObject {
    put("action", name)
    put("params", jsonOfValue(params))
}.toString()
