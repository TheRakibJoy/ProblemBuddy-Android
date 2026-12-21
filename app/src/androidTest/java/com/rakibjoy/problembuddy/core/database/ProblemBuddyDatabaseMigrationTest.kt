package com.rakibjoy.problembuddy.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProblemBuddyDatabaseMigrationTest {
    private val TEST_DB = "migration-test"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ProblemBuddyDatabase::class.java,
    )

    @Test
    fun migrate1To2_preservesExistingRows() {
        helper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL(
                "INSERT INTO problems(tier, contestId, problemIndex, rating, tags) " +
                    "VALUES('expert', 1, 'A', 1500, 'dp,graphs')",
            )
        }

        val migrated = helper.runMigrationsAndValidate(TEST_DB, 2, true)

        migrated.query("SELECT contestId, problemIndex, tags FROM problems").use { cursor ->
            cursor.moveToFirst()
            assertEquals(1, cursor.getInt(0))
            assertEquals("A", cursor.getString(1))
            assertEquals("dp,graphs", cursor.getString(2))
        }

        migrated.query("SELECT COUNT(*) FROM cached_payloads").use { cursor ->
            cursor.moveToFirst()
            assertEquals(0, cursor.getInt(0))
        }
    }

    @Test fun migrate4To5_keepsTitlesReadyForSyncAndMigratesSkippedProblems() {
        val name = "library-migration"
        helper.createDatabase(name, 4).use { db ->
            db.execSQL("INSERT INTO problems(id,tier,contestId,problemIndex,rating,tags) VALUES(9,'expert',101,'A',1600,'dp')")
            db.execSQL("INSERT INTO interactions(problemId,status,createdAt) VALUES(9,'not_interested',123)")
        }
        helper.runMigrationsAndValidate(name, 5, true).use { db ->
            db.query("SELECT name FROM problems WHERE id=9").use {
                it.moveToFirst()
                assertEquals("", it.getString(0))
            }
            db.query("SELECT problemKey, skipped FROM practice").use {
                it.moveToFirst()
                assertEquals("101-A", it.getString(0))
                assertEquals(1, it.getInt(1))
            }
        }
    }
}
