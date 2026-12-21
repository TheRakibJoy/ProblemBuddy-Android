package com.rakibjoy.problembuddy.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import com.rakibjoy.problembuddy.core.database.entity.CounterEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CounterDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(counter: CounterEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(counters: List<CounterEntity>)

    @Query("SELECT * FROM counters WHERE tier = :tier")
    fun observeByTier(tier: String): Flow<List<CounterEntity>>

    @Query("SELECT * FROM counters WHERE tier = :tier")
    suspend fun getByTier(tier: String): List<CounterEntity>

    @Query("SELECT COUNT(DISTINCT tagName) FROM counters")
    fun observeDistinctTagCount(): Flow<Int>

    @Query("DELETE FROM counters")
    suspend fun deleteAll()
}
