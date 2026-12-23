package com.luma.core.common

/**
 * 与语言无关的错误码枚举。核心层抛出携带该枚举的 [LumaException]，UI 层再将其转为本地化文本；
 * 失败的创作任务会持久化保存 [name]，以便后续无论切换为何种语言都能正确展示失败原因。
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
    CAMERA_LOCKED,
    CAMERA_LAST_APPLIED,
    ALBUM_NOT_FOUND,
    WORKFLOW_INVALID,
    UNKNOWN_TOOL,
    BAD_TOOL_ARGS,
    ASSET_FAILED,
    AI_CONSENT_REQUIRED,
    AI_NOT_CONFIGURED,
    AI_SERVICE_FAILED,
    AI_RESPONSE_INVALID,
    AI_EDIT_UNAVAILABLE,
    ;

    companion object {
        /** 将持久化的 error_message 字符串还原为枚举；对于历史自由文本消息返回 null。 */
        fun fromStored(stored: String?): LumaError? = entries.firstOrNull { it.name == stored }
    }
}

/** 携带标准 [LumaError] 错误码的业务异常。 */
open class LumaException(val error: LumaError, cause: Throwable? = null) : Exception(error.name, cause)

/** 抛出指定错误码的 [LumaException]。 */
fun fail(error: LumaError): Nothing = throw LumaException(error)

/** 校验 [condition] 为真，否则抛出对应 [LumaError]。 */
inline fun ensure(condition: Boolean, error: LumaError) {
    if (!condition) fail(error)
}

/** 获取任意异常对应的 [LumaError]，非 [LumaException] 一律归为 [LumaError.UNKNOWN]。 */
val Throwable.lumaError: LumaError get() = (this as? LumaException)?.error ?: LumaError.UNKNOWN
