package com.miscalebridge.app.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface WeighInDao {
    /** Newest first — matches what the History tab expects to render. */
    @Query("SELECT * FROM weigh_ins ORDER BY timestamp_epoch_sec DESC")
    fun observeAll(): Flow<List<WeighInEntity>>

    @Query("SELECT * FROM weigh_ins ORDER BY timestamp_epoch_sec DESC")
    suspend fun getAll(): List<WeighInEntity>

    /** Overwrites the stored row's Health Connect mark; a scale reading goes through [upsertKeepingMark]. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WeighInEntity)

    @Transaction
    suspend fun upsertKeepingMark(entity: WeighInEntity) =
        upsert(entity.keepingMarkOf(findByKey(entity.profileId, entity.timestampEpochSec)))

    @Query("UPDATE weigh_ins SET written_record_count = :count WHERE profile_id = :profileId AND timestamp_epoch_sec = :timestampEpochSec")
    suspend fun setWrittenRecordCount(profileId: Int, timestampEpochSec: Long, count: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<WeighInEntity>)

    @Query("SELECT * FROM weigh_ins WHERE profile_id = :profileId AND timestamp_epoch_sec = :timestampEpochSec LIMIT 1")
    suspend fun findByKey(profileId: Int, timestampEpochSec: Long): WeighInEntity?

    @Query("SELECT * FROM weigh_ins WHERE timestamp_epoch_sec = :timestampEpochSec")
    suspend fun findByTime(timestampEpochSec: Long): List<WeighInEntity>

    @Query("DELETE FROM weigh_ins WHERE profile_id = :profileId AND timestamp_epoch_sec = :timestampEpochSec")
    suspend fun delete(profileId: Int, timestampEpochSec: Long)

    @Query("DELETE FROM weigh_ins")
    suspend fun clear()
}
