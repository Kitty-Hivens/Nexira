package dev.hivens.widget.model

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Every widget's name in every composition of the document. */
fun Document.instanceIds(): Set<String> = compositions.values.flatMapTo(HashSet()) { c -> c.widgets().map { it.instanceId } }

/**
 * Every widget's name anywhere in [element], read as plain JSON, so an arrangement of any age gives its names: a
 * preset's document or the graph an older build saved, which nothing decodes any more.
 */
fun instanceIdsIn(element: JsonElement): Set<String> = HashSet<String>().also { collectInstanceIds(element, it) }

private fun collectInstanceIds(element: JsonElement, into: MutableSet<String>) {
    when (element) {
        is JsonObject -> element.forEach { (key, value) ->
            if (key == INSTANCE_ID_KEY && value is JsonPrimitive && value.isString) into += value.content
            else collectInstanceIds(value, into)
        }
        is JsonArray -> element.forEach { collectInstanceIds(it, into) }
        else -> Unit
    }
}

/** The wire name of [WidgetInstance.instanceId]. */
private const val INSTANCE_ID_KEY = "instance_id"
