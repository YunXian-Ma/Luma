package com.luma.core.model

import kotlinx.serialization.json.Json

/**
 * 全局共享的 `kotlinx.serialization` JSON 配置实例。
 *
 * 启用 `ignoreUnknownKeys` 以兼容字段演进，启用 `encodeDefaults` 以保证持久化参数结构完整。
 */
val LumaJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}
