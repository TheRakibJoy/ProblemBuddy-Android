package com.rakibjoy.problembuddy.core.database.dao

import androidx.room.*
import com.rakibjoy.problembuddy.core.database.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface PracticeDao {
    @Query("SELECT * FROM practice ORDER BY updatedAt DESC")
    fun observeEntries(): Flow<List<PracticeEntity>>

    @Upsert suspend fun save(entry: PracticeEntity)

    @Query("SELECT problemKey FROM practice")
    suspend fun practiceKeys(): List<String>

    @Query("UPDATE practice SET problemJson = :payload WHERE problemKey = :key")
    suspend fun updateProblemMetadata(key: String, payload: String)

    @Query("DELETE FROM practice WHERE problemKey = :key")
    suspend fun forget(key: String)

    @Query("SELECT * FROM mentor_links ORDER BY handle")
    suspend fun links(): List<MentorLink>

    @Query("SELECT handle, COUNT(*) AS total FROM mentor_links GROUP BY handle")
    fun contributions(): Flow<List<Contribution>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun link(links: List<MentorLink>)

    @Query("DELETE FROM mentor_links WHERE handle = :handle COLLATE NOCASE")
    suspend fun unlink(handle: String)

    @Query("DELETE FROM mentor_links")
    suspend fun clearLinks()

    @Query("DELETE FROM handles WHERE handle = :handle COLLATE NOCASE")
    suspend fun removeHandle(handle: String)

    // Old libraries have no attribution. Preserve those rows until each old mentor has synced.
    @Query("""
        DELETE FROM problems
        WHERE (name != '' OR NOT EXISTS (SELECT 1 FROM handles WHERE handle NOT IN
            (SELECT handle FROM mentor_links)))
        AND (contestId || '-' || problemIndex) NOT IN (SELECT problemKey FROM mentor_links)
    """)
    suspend fun prune()

    @Query("SELECT * FROM problems")
    suspend fun library(): List<ProblemEntity>

    @Update suspend fun updateProblems(problems: List<ProblemEntity>)

    @Query("SELECT count(*) FROM problems")
    fun libraryChanges(): Flow<Int>
}

data class Contribution(val handle: String, val total: Int)
