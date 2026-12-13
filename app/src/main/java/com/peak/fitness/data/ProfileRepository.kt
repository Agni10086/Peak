package com.peak.fitness.data

import com.peak.fitness.data.local.PeakDatabase
import com.peak.fitness.data.local.ProfileEntity
import kotlinx.coroutines.flow.Flow

class ProfileRepository(private val db: PeakDatabase) {

    private val profileDao = db.profileDao()
    private val metaDao = db.metaDao()

    fun observe(): Flow<ProfileEntity?> = profileDao.observe()

    suspend fun get(): ProfileEntity = profileDao.get() ?: default().also { profileDao.upsert(it) }

    suspend fun save(profile: ProfileEntity) {
        profileDao.upsert(profile.copy(id = 1, updatedAt = System.currentTimeMillis()))
    }

    /** 首次启动写入默认档案（PRD 开发计划 P1）。 */
    suspend fun ensureSeeded() {
        if (profileDao.get() == null) profileDao.upsert(default())
        if (metaDao.get(KEY_SCHEMA_VERSION) == null) {
            metaDao.put(
                com.peak.fitness.data.local.AppMetaEntity(KEY_SCHEMA_VERSION, PeakDatabase.SCHEMA_VERSION.toString())
            )
        }
    }

    suspend fun schemaVersion(): Int =
        metaDao.get(KEY_SCHEMA_VERSION)?.toIntOrNull() ?: PeakDatabase.SCHEMA_VERSION

    suspend fun lastSeenReleaseTag(): String? = metaDao.get(KEY_LAST_SEEN_RELEASE)

    suspend fun setLastSeenReleaseTag(tag: String) {
        metaDao.put(com.peak.fitness.data.local.AppMetaEntity(KEY_LAST_SEEN_RELEASE, tag))
    }

    fun default(): ProfileEntity = ProfileEntity(
        heightCm = 175,
        weightKg = 70f,
        goal = com.peak.fitness.domain.Goal.MUSCLE_GAIN,
        experience = com.peak.fitness.domain.Experience.BEGINNER,
        equipment = com.peak.fitness.domain.Equipment.GYM,
        weeklyDays = 3,
        sessionMinutes = 45
    )

    companion object {
        const val KEY_SCHEMA_VERSION = "schemaVersion"
        const val KEY_LAST_SEEN_RELEASE = "lastSeenReleaseTag"
    }
}