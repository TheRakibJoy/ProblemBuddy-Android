package com.rakibjoy.problembuddy.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import com.rakibjoy.problembuddy.core.database.entity.CachedPayloadEntity

@Dao
interface CachedPayloadDao {
    @Query("SELECT * FROM cached_payloads WHERE cacheKey = :key LIMIT 1")
    suspend fun get(key: String): CachedPayloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedPayloadEntity)

    @Query("DELETE FROM cached_payloads WHERE cacheKey = :key OR instr(cacheKey, :key || '#') = 1")
    suspend fun removeSnapshot(key: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPages(pages: List<CachedPayloadEntity>)

    @androidx.room.Transaction
    suspend fun replaceSnapshot(key: String, pages: List<CachedPayloadEntity>) {
        removeSnapshot(key)
        insertPages(pages)
    }

    @Query("DELETE FROM cached_payloads")
    suspend fun deleteAll()
}
