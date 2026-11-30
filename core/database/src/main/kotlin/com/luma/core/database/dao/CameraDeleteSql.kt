package com.luma.core.database.dao

/**
 * SQL for [CameraProfileDao.deleteCustom]. Kept as named constants so
 * docs/database/verify_migrations.py can run the exact statements against fixture data.
 */
internal object CameraDeleteSql {
    const val UNLINK_WORKS = "UPDATE creative_work SET camera_profile_id = NULL WHERE camera_profile_id = ?"
    const val DETACH_ASSETS = "UPDATE camera_asset SET camera_profile_id = NULL, draft_key = NULL WHERE camera_profile_id = ?"
    const val DELETE_CUSTOM = "DELETE FROM camera_profile WHERE camera_profile_id = ? AND profile_origin = 1"
}
