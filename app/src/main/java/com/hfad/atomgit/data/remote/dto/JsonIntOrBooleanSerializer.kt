package com.hfad.atomgit.data.remote.dto

import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer
import kotlinx.serialization.json.booleanOrNull

/** 兼容整数标记和布尔标记，true 和 false 分别转换为 1 和 0。 */
object JsonIntOrBooleanSerializer : JsonTransformingSerializer<Int>(Int.serializer()) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        when ((element as? JsonPrimitive)?.booleanOrNull) {
            true -> JsonPrimitive(1)
            false -> JsonPrimitive(0)
            null -> element
        }
}
