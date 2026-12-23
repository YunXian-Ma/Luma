package com.luma.core.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.luma.core.common.LumaError
import com.luma.core.model.Limits
import com.luma.core.model.camera.CameraCategory
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkWithAssets

/** 将 [WorkKind] 映射为对应的字符串资源 ID。 */
@StringRes
private fun WorkKind.nameRes(): Int = when (this) {
    WorkKind.CAMERA_PHOTO -> R.string.work_kind_photo
    WorkKind.AI_STILL -> R.string.work_kind_ai_still
    WorkKind.AI_MOTION -> R.string.work_kind_ai_motion
    WorkKind.GIF -> R.string.work_kind_gif
    WorkKind.IMAGE_SPLIT -> R.string.work_kind_split
    WorkKind.VIDEO -> R.string.work_kind_video
    WorkKind.VIDEO_FRAMES -> R.string.work_kind_frames
    WorkKind.ACTION_SEQUENCE -> R.string.work_kind_sequence
}

private val Context.language: String get() = resources.configuration.locales[0].language

/** 从相机的 `labels_json` 中读取当前 UI 语言的名称，缺失时回退到存储的基础名称。 */
fun CameraProfile.localizedName(context: Context): String = labelFor(context.language)?.name ?: name

/** 从相机的 `labels_json` 中读取当前 UI 语言的描述，缺失时回退到存储的基础描述。 */
fun CameraProfile.localizedDescription(context: Context): String? = labelFor(context.language)?.description ?: description

/** 获取创作类型 [WorkKind] 的本地化名称。 */
fun WorkKind.localizedName(context: Context): String = context.getString(nameRes())

/** 将 [LumaError] 错误码转换为面向用户的本地化提示文案。 */
@StringRes
private fun LumaError.messageRes(): Int = when (this) {
    LumaError.UNKNOWN -> R.string.error_unknown
    LumaError.UNSUPPORTED_WORK -> R.string.error_unsupported_work
    LumaError.NO_SOURCE -> R.string.error_no_source
    LumaError.NO_FRAMES -> R.string.error_no_frames
    LumaError.NO_PERSON -> R.string.error_no_person
    LumaError.DECODE_FAILED -> R.string.error_decode_failed
    LumaError.READ_FAILED -> R.string.error_read_failed
    LumaError.EXPORT_FAILED -> R.string.error_export_failed
    LumaError.NAME_EMPTY -> R.string.error_name_empty
    LumaError.NAME_TOO_LONG -> R.string.error_name_too_long
    LumaError.PROMPT_TOO_LONG -> R.string.error_prompt_too_long
    LumaError.CAMERA_LOCKED -> R.string.error_camera_locked
    LumaError.CAMERA_LAST_APPLIED -> R.string.error_camera_last_applied
    LumaError.ALBUM_NOT_FOUND -> R.string.error_album_not_found
    LumaError.WORKFLOW_INVALID -> R.string.error_workflow_invalid
    LumaError.UNKNOWN_TOOL -> R.string.error_unknown_tool
    LumaError.BAD_TOOL_ARGS -> R.string.error_bad_tool_args
    LumaError.ASSET_FAILED -> R.string.error_asset_failed
    LumaError.AI_CONSENT_REQUIRED -> R.string.error_ai_consent_required
    LumaError.AI_NOT_CONFIGURED -> R.string.error_ai_not_configured
    LumaError.AI_SERVICE_FAILED -> R.string.error_ai_service_failed
    LumaError.AI_RESPONSE_INVALID -> R.string.error_ai_response_invalid
    LumaError.AI_EDIT_UNAVAILABLE -> R.string.error_ai_edit_unavailable
}

fun LumaError.localizedText(context: Context): String = localizedText(context.resources)

private fun LumaError.localizedText(resources: android.content.res.Resources): String = when (this) {
    LumaError.NAME_TOO_LONG -> resources.getString(messageRes(), Limits.CAMERA_NAME_MAX)
    LumaError.PROMPT_TOO_LONG -> resources.getString(messageRes(), Limits.PROMPT_MAX)
    else -> resources.getString(messageRes())
}

/** Compose 作用域内获取相机的本地化名称。 */
@Composable
fun CameraProfile.localizedName(): String {
    val language = LocalConfiguration.current.locales[0].language
    return labelFor(language)?.name ?: name
}

/** Compose 作用域内获取相机分类的本地化名称。 */
@Composable
fun CameraCategory.localizedName(): String {
    val language = LocalConfiguration.current.locales[0].language
    return labelFor(language)?.name ?: key
}

/** Compose 作用域内获取相机的本地化描述。 */
@Composable
fun CameraProfile.localizedDescription(): String? {
    val language = LocalConfiguration.current.locales[0].language
    return labelFor(language)?.description ?: description
}

/** Compose 作用域内获取创作类型的本地化名称。 */
@Composable
fun WorkKind.localizedName(): String = stringResource(nameRes())

/** Compose 作用域内获取 [LumaError] 的本地化提示文案。 */
@Composable
fun LumaError.localizedText(): String = localizedText(LocalResources.current)

/**
 * 获取作品展示标题：内置相机按当前语言本地化；自定义相机保留拍摄时的名称快照
 * （即使后续相机被删除也能正确显示）；工作室创作则回退为作品类型名称。
 */
@Composable
fun WorkWithAssets.localizedTitle(cameras: List<CameraProfile>): String {
    val id = work.cameraProfileId ?: return work.kind.localizedName()
    val camera = cameras.firstOrNull { it.id == id }
    return camera?.localizedName() ?: work.cameraNameSnapshot ?: work.kind.localizedName()
}

/** 解析 `creative_work.error_message` 的展示文案：优先按 [LumaError] 错误码翻译，历史自由文本则原样展示。 */
@Composable
fun storedErrorText(stored: String?): String {
    val code = LumaError.fromStored(stored)
    return when {
        code != null -> code.localizedText()
        !stored.isNullOrBlank() -> stored
        else -> stringResource(R.string.status_failed)
    }
}
