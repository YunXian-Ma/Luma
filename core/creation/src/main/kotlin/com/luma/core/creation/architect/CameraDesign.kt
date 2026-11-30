package com.luma.core.creation.architect

import com.luma.core.workflow.CameraWorkflow

/** The architect's finished design: a named, described [CameraWorkflow] ready to save as a camera_profile. */
data class CameraDesign(val name: String, val description: String, val workflow: CameraWorkflow)
