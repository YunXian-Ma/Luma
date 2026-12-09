package com.luma.core.model.photoset

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 时间线中的单个“瞬间”摘要，对应一个 PhotoSet 及其基准时间与封面路径。
 */
data class Moment(
    /** 所属 PhotoSet 主键 ID。 */
    val setId: Long,
    /** 排序与分组使用的基准时间戳（UTC 纪元毫秒）。 */
    val sourceTime: Long,
    /** 封面媒体在应用私有存储中的相对路径，可能为 null。 */
    val coverPath: String?,
)

/**
 * 将瞬间列表按 [zone] 时区下的本地日期分组，并按时间倒序（同时间按 setId 倒序）排列。
 */
fun groupMoments(moments: List<Moment>, zone: ZoneId): Map<LocalDate, List<Moment>> =
    moments.sortedWith(compareByDescending<Moment> { it.sourceTime }.thenByDescending { it.setId })
        .groupBy { Instant.ofEpochMilli(it.sourceTime).atZone(zone).toLocalDate() }
