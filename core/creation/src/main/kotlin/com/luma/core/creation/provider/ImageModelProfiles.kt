package com.luma.core.creation.provider

import com.luma.core.model.LumaJson
import kotlinx.serialization.Serializable

/** 列表和选中位置作为同一份快照持久化，删除当前服务后由用户明确选择下一项。 */
@Serializable
data class ImageModelProfiles(
    val entries: List<ModelEndpointSettings> = emptyList(),
    val selectedIndex: Int? = null,
) {
    val active: ModelEndpointSettings?
        get() = selectedIndex?.let(entries::getOrNull)

    fun save(index: Int?, settings: ModelEndpointSettings): ImageModelProfiles {
        val next = settings.normalized()
        if (index == null) {
            return ImageModelProfiles(entries + next, selectedIndex ?: entries.size)
        }
        return copy(entries = entries.toMutableList().apply { set(index, next) })
    }

    fun remove(index: Int): ImageModelProfiles {
        val selected = when {
            selectedIndex == null || selectedIndex == index -> null
            selectedIndex > index -> selectedIndex - 1
            else -> selectedIndex
        }
        return ImageModelProfiles(entries.filterIndexed { position, _ -> position != index }, selected)
    }

    fun encode(): String = LumaJson.encodeToString(serializer(), this)

    companion object {
        fun decode(json: String): ImageModelProfiles = LumaJson.decodeFromString(serializer(), json)
    }
}
