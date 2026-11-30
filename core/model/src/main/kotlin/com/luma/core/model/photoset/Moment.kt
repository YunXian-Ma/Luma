package com.luma.core.model.photoset

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class Moment(val setId: Long, val sourceTime: Long, val coverPath: String?)

fun groupMoments(moments: List<Moment>, zone: ZoneId): Map<LocalDate, List<Moment>> =
    moments.sortedWith(compareByDescending<Moment> { it.sourceTime }.thenByDescending { it.setId })
        .groupBy { Instant.ofEpochMilli(it.sourceTime).atZone(zone).toLocalDate() }
