package com.luma.core.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.luma.core.common.LumaError
import com.luma.core.model.Limits
import com.luma.core.model.camera.BuiltInCameraKey
import com.luma.core.model.camera.CameraProfile
import com.luma.core.model.work.WorkKind
import com.luma.core.model.work.WorkWithAssets

@StringRes
private fun builtInNameRes(key: String): Int? = when (key) {
    BuiltInCameraKey.NATIVE -> R.string.camera_native_name
    BuiltInCameraKey.CUTOUT -> R.string.camera_cutout_name
    BuiltInCameraKey.NINE_GRID -> R.string.camera_nine_grid_name
    BuiltInCameraKey.GIF -> R.string.camera_gif_name
    BuiltInCameraKey.AI_SUMMER_CARTOON -> R.string.camera_ai_summer_cartoon_name
    BuiltInCameraKey.AI_SAKURA_CITY -> R.string.camera_ai_sakura_city_name
    BuiltInCameraKey.AI_TROPICAL_ISLAND -> R.string.camera_ai_tropical_island_name
    BuiltInCameraKey.STICKER_SUMMER_SKY -> R.string.camera_sticker_summer_sky_name
    BuiltInCameraKey.STICKER_SAKURA_CITY -> R.string.camera_sticker_sakura_city_name
    BuiltInCameraKey.STICKER_TROPICAL_ISLAND -> R.string.camera_sticker_tropical_island_name
    else -> null
}

@StringRes
private fun builtInDescRes(key: String): Int? = when (key) {
    BuiltInCameraKey.NATIVE -> R.string.camera_native_desc
    BuiltInCameraKey.CUTOUT -> R.string.camera_cutout_desc
    BuiltInCameraKey.NINE_GRID -> R.string.camera_nine_grid_desc
    BuiltInCameraKey.GIF -> R.string.camera_gif_desc
    BuiltInCameraKey.AI_SUMMER_CARTOON -> R.string.camera_ai_summer_cartoon_desc
    BuiltInCameraKey.AI_SAKURA_CITY -> R.string.camera_ai_sakura_city_desc
    BuiltInCameraKey.AI_TROPICAL_ISLAND -> R.string.camera_ai_tropical_island_desc
    BuiltInCameraKey.STICKER_SUMMER_SKY -> R.string.camera_sticker_summer_sky_desc
    BuiltInCameraKey.STICKER_SAKURA_CITY -> R.string.camera_sticker_sakura_city_desc
    BuiltInCameraKey.STICKER_TROPICAL_ISLAND -> R.string.camera_sticker_tropical_island_desc
    else -> null
}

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

/** Localizes a bundled camera name, falling back to the stored label for unknown profile keys. */
fun CameraProfile.localizedName(context: Context): String = builtInNameRes(key)?.let(context::getString) ?: name

fun CameraProfile.localizedDescription(context: Context): String? = builtInDescRes(key)?.let(context::getString) ?: description

fun WorkKind.localizedName(context: Context): String = context.getString(nameRes())

fun LumaError.localizedText(context: Context): String = when (this) {
    LumaError.UNKNOWN -> context.getString(R.string.error_unknown)
    LumaError.UNSUPPORTED_WORK -> context.getString(R.string.error_unsupported_work)
    LumaError.NO_SOURCE -> context.getString(R.string.error_no_source)
    LumaError.NO_FRAMES -> context.getString(R.string.error_no_frames)
    LumaError.NO_PERSON -> context.getString(R.string.error_no_person)
    LumaError.DECODE_FAILED -> context.getString(R.string.error_decode_failed)
    LumaError.READ_FAILED -> context.getString(R.string.error_read_failed)
    LumaError.EXPORT_FAILED -> context.getString(R.string.error_export_failed)
    LumaError.NAME_EMPTY -> context.getString(R.string.error_name_empty)
    LumaError.NAME_TOO_LONG -> context.getString(R.string.error_name_too_long, Limits.CAMERA_NAME_MAX)
    LumaError.PROMPT_TOO_LONG -> context.getString(R.string.error_prompt_too_long, Limits.PROMPT_MAX)
    LumaError.CAMERA_LOCKED -> context.getString(R.string.error_camera_locked)
    LumaError.CAMERA_LAST_APPLIED -> context.getString(R.string.error_camera_last_applied)
    LumaError.ALBUM_NOT_FOUND -> context.getString(R.string.error_album_not_found)
    LumaError.WORKFLOW_INVALID -> context.getString(R.string.error_workflow_invalid)
    LumaError.UNKNOWN_TOOL -> context.getString(R.string.error_unknown_tool)
    LumaError.BAD_TOOL_ARGS -> context.getString(R.string.error_bad_tool_args)
    LumaError.ASSET_FAILED -> context.getString(R.string.error_asset_failed)
    LumaError.AI_CONSENT_REQUIRED -> context.getString(R.string.error_ai_consent_required)
    LumaError.AI_NOT_CONFIGURED -> context.getString(R.string.error_ai_not_configured)
    LumaError.AI_SERVICE_FAILED -> context.getString(R.string.error_ai_service_failed)
    LumaError.AI_RESPONSE_INVALID -> context.getString(R.string.error_ai_response_invalid)
}

@Composable
fun CameraProfile.localizedName(): String = builtInNameRes(key)?.let { stringResource(it) } ?: name

@Composable
fun CameraProfile.localizedDescription(): String? = builtInDescRes(key)?.let { stringResource(it) } ?: description

@Composable
fun WorkKind.localizedName(): String = stringResource(nameRes())

@Composable
fun LumaError.localizedText(): String = localizedText(LocalContext.current)

/**
 * Work title: built-in cameras are localized, custom cameras keep their snapshot name (even if
 * the camera was deleted later), and studio works fall back to the work kind.
 */
@Composable
fun WorkWithAssets.localizedTitle(cameras: List<CameraProfile>): String {
    val id = work.cameraProfileId ?: return work.kind.localizedName()
    val camera = cameras.firstOrNull { it.id == id }
    return camera?.localizedName() ?: work.cameraNameSnapshot ?: work.kind.localizedName()
}

/** Text for creative_work.error_message: a stored code, or legacy free text shown as-is. */
@Composable
fun storedErrorText(stored: String?): String {
    val code = LumaError.fromStored(stored)
    return when {
        code != null -> code.localizedText()
        !stored.isNullOrBlank() -> stored
        else -> stringResource(R.string.status_failed)
    }
}
