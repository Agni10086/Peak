package com.peak.fitness.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PlanDao {

    @Query("SELECT * FROM plan_day WHERE date = :date")
    fun observePlan(date: String): Flow<PlanDayEntity?>

    @Query("SELECT * FROM plan_day WHERE date = :date")
    suspend fun getPlan(date: String): PlanDayEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlan(plan: PlanDayEntity)

    @Query("DELETE FROM plan_day WHERE date = :date")
    suspend fun deletePlan(date: String)

    /**
     * 只改状态，绝不走 REPLACE。
     * REPLACE 等于 DELETE + INSERT，会触发 exercise 的外键级联，把当天动作和打卡一起删掉。
     */
    @Query("UPDATE plan_day SET status = :status WHERE date = :date")
    suspend fun updateStatus(date: String, status: String)

    @Query("SELECT * FROM exercise WHERE planDate = :date ORDER BY orderIndex ASC")
    fun observeExercises(date: String): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercise WHERE planDate = :date ORDER BY orderIndex ASC")
    suspend fun getExercises(date: String): List<ExerciseEntity>

    @Insert
    suspend fun insertExercises(items: List<ExerciseEntity>): List<Long>

    @Query("DELETE FROM exercise WHERE planDate = :date")
    suspend fun deleteExercises(date: String)

    @Update
    suspend fun updateExercise(item: ExerciseEntity)

    @Query("UPDATE exercise SET orderIndex = :index WHERE id = :id")
    suspend fun updateOrderIndex(id: Long, index: Int)

    @Query("SELECT * FROM plan_day ORDER BY date DESC LIMIT :limit")
    fun observeRecentPlans(limit: Int): Flow<List<PlanDayEntity>>

    @Query("SELECT * FROM plan_day ORDER BY date DESC LIMIT :limit")
    suspend fun getRecentPlans(limit: Int): List<PlanDayEntity>

    /** 整日覆盖保存：先删旧动作与旧计划，再写新的，保证不会出现半截数据。 */
    @Transaction
    suspend fun replacePlan(plan: PlanDayEntity, exercises: List<ExerciseEntity>) {
        deleteExercises(plan.date)
        deletePlan(plan.date)
        upsertPlan(plan)
        if (exercises.isNotEmpty()) insertExercises(exercises)
    }

    @Transaction
    suspend fun reorder(date: String, orderedIds: List<Long>) {
        orderedIds.forEachIndexed { index, id -> updateOrderIndex(id, index) }
    }

    /** 备份用：整库导出。 */
    @Query("SELECT * FROM plan_day ORDER BY date ASC")
    suspend fun getAllPlans(): List<PlanDayEntity>

    @Query("SELECT * FROM exercise ORDER BY planDate ASC, orderIndex ASC")
    suspend fun getAllExercises(): List<ExerciseEntity>

    @Query("DELETE FROM plan_day")
    suspend fun clearPlans()

    @Query("DELETE FROM exercise")
    suspend fun clearExercises()
}

@Dao
interface ProfileDao {

    @Query("SELECT * FROM profile WHERE id = 1")
    suspend fun get(): ProfileEntity?

    @Query("SELECT * FROM profile WHERE id = 1")
    fun observe(): Flow<ProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ProfileEntity)
}

@Dao
interface MetaDao {

    @Query("SELECT value FROM app_meta WHERE `key` = :key")
    suspend fun get(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: AppMetaEntity)

    @Query("DELETE FROM app_meta WHERE `key` = :key")
    suspend fun remove(key: String)
}