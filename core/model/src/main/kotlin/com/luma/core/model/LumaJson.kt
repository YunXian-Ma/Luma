package com.luma.core.model

import kotlinx.serialization.json.Json

val LumaJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}
