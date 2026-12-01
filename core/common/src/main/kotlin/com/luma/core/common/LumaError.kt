package com.luma.core.common

/**
 * Language-neutral failure reasons. Core layers throw [LumaException] with one of these; the UI
 * turns them into localized text, and failed works persist [name] so the reason can be shown in
 * whatever language is active later.
 */
enum class LumaError {
    UNKNOWN,
    UNSUPPORTED_WORK,
    NO_SOURCE,
    NO_FRAMES,
    NO_PERSON,
    DECODE_FAILED,
    READ_FAILED,
    EXPORT_FAILED,
    NAME_EMPTY,
    NAME_TOO_LONG,
    PROMPT_TOO_LONG,
    CAMERA_LIMIT,
    CAMERA_LOCKED,
    CAMERA_LAST_APPLIED,
    ALBUM_NOT_FOUND,
    WORKFLOW_INVALID,
    UNKNOWN_TOOL,
    BAD_TOOL_ARGS,
    ASSET_FAILED,
    CAMERA_BUILT_IN,
    INVALID_STICKER_ASSET,
    AI_CONSENT_REQUIRED,
    AI_NOT_CONFIGURED,
    AI_SERVICE_FAILED,
    AI_RESPONSE_INVALID,
    ;

    companion object {
        /** Maps a persisted error_message back to a code; null for legacy free-text messages. */
        fun fromStored(stored: String?): LumaError? = entries.firstOrNull { it.name == stored }
    }
}

class LumaException(val error: LumaError, cause: Throwable? = null) : Exception(error.name, cause)

fun fail(error: LumaError): Nothing = throw LumaException(error)

inline fun ensure(condition: Boolean, error: LumaError) {
    if (!condition) fail(error)
}

/** The code to persist or show for any throwable. */
val Throwable.lumaError: LumaError get() = (this as? LumaException)?.error ?: LumaError.UNKNOWN
