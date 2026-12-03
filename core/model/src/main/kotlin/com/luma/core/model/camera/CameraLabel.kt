package com.luma.core.model.camera

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** One language's camera name and one-line description, as stored in camera_profile.labels_json. */
data class CameraLabel(val name: String, val description: String?) {
    companion object {
        /** Parses `{"zh":{"name":"…","description":"…"},"en":{…}}`; malformed or nameless entries are skipped. */
        fun parseAll(json: String?): Map<String, CameraLabel> {
            if (json.isNullOrBlank()) return emptyMap()
            val root = runCatching { Json.parseToJsonElement(json) as? JsonObject }.getOrNull() ?: return emptyMap()
            return root.mapNotNull { (language, value) ->
                val entry = value as? JsonObject ?: return@mapNotNull null
                val name = entry["name"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                language to CameraLabel(name, entry["description"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank))
            }.toMap()
        }
    }
}
