package com.rakibjoy.problembuddy.core.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.DeleteTable
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec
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
    version = 5,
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
        override fun onPostMigrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.query("""SELECT contestId, problemIndex, rating, tags, status, createdAt
                FROM interactions JOIN problems ON problems.id = interactions.problemId""").use { cursor ->
                while (cursor.moveToNext()) {
                    val problem = com.rakibjoy.problembuddy.data.cache.ProblemPersisted(
                        cursor.getInt(0), cursor.getString(1),
                        rating = if (cursor.isNull(2)) null else cursor.getInt(2),
                        tags = cursor.getString(3).split(',').filter { it.isNotBlank() }
                    )
                    val payload = kotlinx.serialization.json.Json.encodeToString(
                        com.rakibjoy.problembuddy.data.cache.ProblemPersisted.serializer(), problem)
                    val status = cursor.getString(4)
                    db.execSQL("""INSERT OR REPLACE INTO practice
                        (problemKey, problemJson, bookmarked, collection, note, reviewAt, skipped, solved, updatedAt)
                        VALUES (?, ?, ?, '', '', NULL, ?, ?, ?)""",
                        arrayOf("${problem.contestId}-${problem.problemIndex}", payload, status == "saved",
                            status == "not_interested" || status == "hidden", status == "solved", cursor.getLong(5)))
                }
            }
            db.execSQL("DELETE FROM interactions")
        }
    }

    @DeleteTable(tableName = "reviews")
    class DropReviewsMigration : AutoMigrationSpec
}
