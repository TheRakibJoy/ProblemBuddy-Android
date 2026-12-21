package com.rakibjoy.problembuddy.core.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.DeleteTable
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.rakibjoy.problembuddy.core.database.dao.CachedPayloadDao
import com.rakibjoy.problembuddy.core.database.dao.CounterDao
import com.rakibjoy.problembuddy.core.database.dao.HandleDao
import com.rakibjoy.problembuddy.core.database.dao.InteractionDao
import com.rakibjoy.problembuddy.core.database.dao.ProblemDao
import com.rakibjoy.problembuddy.core.database.dao.TrainingJobDao
import com.rakibjoy.problembuddy.core.database.entity.CachedPayloadEntity
import com.rakibjoy.problembuddy.core.database.entity.CounterEntity
import com.rakibjoy.problembuddy.core.database.entity.HandleEntity
import com.rakibjoy.problembuddy.core.database.entity.InteractionEntity
import com.rakibjoy.problembuddy.core.database.entity.ProblemEntity
import com.rakibjoy.problembuddy.core.database.entity.TrainingJobEntity

@Database(
    version = 6,
    exportSchema = true,
    entities = [
        ProblemEntity::class,
        CounterEntity::class,
        HandleEntity::class,
        InteractionEntity::class,
        TrainingJobEntity::class,
        CachedPayloadEntity::class,
        com.rakibjoy.problembuddy.core.database.entity.MentorLink::class,
        com.rakibjoy.problembuddy.core.database.entity.PracticeEntity::class,
    ],
    autoMigrations = [
        AutoMigration(from = 4, to = 5, spec = ProblemBuddyDatabase.ImportInteractions::class),
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4, spec = ProblemBuddyDatabase.DropReviewsMigration::class),
    ],
)
abstract class ProblemBuddyDatabase : RoomDatabase() {
    abstract fun practiceDao(): com.rakibjoy.problembuddy.core.database.dao.PracticeDao
    abstract fun problemDao(): ProblemDao
    abstract fun counterDao(): CounterDao
    abstract fun handleDao(): HandleDao
    abstract fun interactionDao(): InteractionDao
    abstract fun trainingJobDao(): TrainingJobDao
    abstract fun cachedPayloadDao(): CachedPayloadDao

    class ImportInteractions : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) {
            // A re-rated problem could have rows in multiple tiers. Preserve every
            // interaction flag and use the newest problem row for its metadata.
            db.query("""
                SELECT p.contestId, p.problemIndex, p.rating, p.tags,
                       flags.saved, flags.skipped, flags.solved, flags.updatedAt
                FROM problems p JOIN (
                    SELECT MAX(problems.id) AS latestId,
                           MAX(status = 'saved') AS saved,
                           MAX(status IN ('not_interested', 'hidden')) AS skipped,
                           MAX(status = 'solved') AS solved, MAX(createdAt) AS updatedAt
                    FROM problems LEFT JOIN interactions ON problems.id = interactions.problemId
                    GROUP BY contestId, problemIndex HAVING COUNT(interactions.id) > 0
                ) flags ON p.id = flags.latestId
            """).use { cursor ->
                while (cursor.moveToNext()) {
                    val problem = com.rakibjoy.problembuddy.data.cache.ProblemPersisted(
                        cursor.getInt(0), cursor.getString(1),
                        rating = if (cursor.isNull(2)) null else cursor.getInt(2),
                        tags = cursor.getString(3).split(',').filter { it.isNotBlank() }
                    )
                    val payload = kotlinx.serialization.json.Json.encodeToString(
                        com.rakibjoy.problembuddy.data.cache.ProblemPersisted.serializer(), problem)
                    db.execSQL("""INSERT INTO practice
                        (problemKey, problemJson, bookmarked, collection, note, reviewAt, skipped, solved, updatedAt)
                        VALUES (?, ?, ?, '', '', NULL, ?, ?, ?)""",
                        arrayOf("${problem.contestId}-${problem.problemIndex}", payload, cursor.getInt(4),
                            cursor.getInt(5), cursor.getInt(6), cursor.getLong(7)))
                }
            }
            db.execSQL("DELETE FROM interactions")
        }
    }

    object UniqueProblems : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Clean up old duplicates before enforcing identity independent of tier.
            db.execSQL("""DELETE FROM problems WHERE id NOT IN
                (SELECT MAX(id) FROM problems GROUP BY contestId, problemIndex)""")
            db.execSQL("DROP INDEX index_problems_tier_contestId_problemIndex")
            db.execSQL("CREATE UNIQUE INDEX index_problems_contestId_problemIndex ON problems(contestId, problemIndex)")
            val counts = mutableMapOf<Pair<String, String>, Int>()
            db.query("SELECT tier, tags FROM problems").use { rows ->
                while (rows.moveToNext()) {
                    val tier = rows.getString(0)
                    for (tag in rows.getString(1).split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()) {
                        val key = tier to tag
                        counts[key] = (counts[key] ?: 0) + 1
                    }
                }
            }
            db.execSQL("DELETE FROM counters")
            for ((key, count) in counts) {
                db.execSQL("INSERT INTO counters(tier, tagName, count) VALUES(?, ?, ?)",
                    arrayOf(key.first, key.second, count))
            }
        }
    }

    @DeleteTable(tableName = "reviews")
    class DropReviewsMigration : AutoMigrationSpec
}
