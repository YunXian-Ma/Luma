package com.luma.core.model.photoset

/** A camera capture always creates a set; [workId] is set when a creation was started too. */
data class CaptureResult(val setId: Long, val workId: Long?)
