package com.app.mrds.core.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray

internal fun JsonObject.field(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull

object CommentsParser {
    fun parse(json: String): CommentsResult {
        var count = 0
        fun replies(array: JsonArray, depth: Int): List<Comment> {
            require(depth <= 64) { "Excessive comment nesting" }
            return array.mapNotNull { item ->
                val obj = item as? JsonObject ?: return@mapNotNull null
                val id = obj.field("coid") ?: return@mapNotNull null
                count++
                Comment(
                    id, obj.field("parent") ?: "0", obj.field("text").orEmpty(),
                    obj.field("date"), obj.field("author"), obj.field("avatar"),
                    obj.field("is_top") == "1", obj.field("is_system") == "1",
                    obj.field("is_official") == "1", obj.field("is_god") == "1",
                    (obj["children"] as? JsonArray)?.let { replies(it, depth + 1) }.orEmpty(),
                )
            }
        }
        val items = replies(Json.parseToJsonElement(json).jsonArray, 0)
        return CommentsResult(count, items.size, items)
    }
}
