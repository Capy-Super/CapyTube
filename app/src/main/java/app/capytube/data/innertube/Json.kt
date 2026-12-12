package app.capytube.data.innertube

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/*
 * Lets YouTube's deeply nested answers be read as json["a"][0]["b"].text. A missing step gives
 * null instead of an exception, because any of them may disappear on any day.
 */
operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.let { it[key] }
operator fun JsonElement?.get(index: Int): JsonElement? = (this as? JsonArray)?.getOrNull(index)

val JsonElement?.text: String? get() = (this as? JsonPrimitive)?.contentOrNull
val JsonElement?.list: List<JsonElement> get() = (this as? JsonArray).orEmpty()

/** YouTube writes text whole, in pieces, or (newer layouts) as "content". */
val JsonElement?.label: String?
    get() = this["simpleText"].text ?: this["content"].text
        ?: this["runs"].list.joinToString("") { it["text"].text.orEmpty() }.ifEmpty { null }

/** Every value stored under [key], at any depth. Only for looking up ids, never for showing items. */
fun JsonElement?.findAll(key: String): Sequence<JsonElement> = sequence {
    when (val node = this@findAll) {
        is JsonObject -> for ((k, v) in node) {
            if (k == key) yield(v)
            yieldAll(v.findAll(key))
        }
        is JsonArray -> for (v in node) yieldAll(v.findAll(key))
        else -> Unit
    }
}
