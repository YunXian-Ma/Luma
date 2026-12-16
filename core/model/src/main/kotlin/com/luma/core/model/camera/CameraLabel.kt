package com.luma.core.model.camera

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * 相机在单一语言下的名称与单行简介，存储于 `camera_profile.labels_json`。
 */
data class CameraLabel(
    /** 相机本地化名称。 */
    val name: String,
    /** 可选的一句话功能描述。 */
    val description: String?,
) {
    companion object {
        /**
         * 解析形如 `{"zh":{"name":"…","description":"…"},"en":{…}}` 的多语言 JSON；
         * 格式异常或缺少有效 `name` 的语言条目会被自动跳过。
         */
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
