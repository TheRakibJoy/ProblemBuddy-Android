package com.rakibjoy.problembuddy.core.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rakibjoy.problembuddy.data.repository.LibraryRepositoryImpl
import com.rakibjoy.problembuddy.domain.model.Problem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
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

    @Test fun migrate4To6_mergesRetieredProblemsAndKeepsPersonalDataOnResync() = runBlocking {
        val name = "duplicate-migration"
        helper.createDatabase(name, 4).use { db ->
            db.execSQL("INSERT INTO problems(id,tier,contestId,problemIndex,rating,tags) VALUES(1,'pupil',101,'A',1300,'dp')")
            db.execSQL("INSERT INTO problems(id,tier,contestId,problemIndex,rating,tags) VALUES(2,'specialist',101,'A',1400,'dp,math')")
            db.execSQL("INSERT INTO interactions(problemId,status,createdAt) VALUES(1,'saved',123)")
            db.execSQL("INSERT INTO interactions(problemId,status,createdAt) VALUES(2,'solved',124)")
            db.execSQL("INSERT INTO counters(tier,tagName,count) VALUES('pupil','dp',2)")
        }
        helper.runMigrationsAndValidate(name, 6, true, ProblemBuddyDatabase.UniqueProblems).close()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, ProblemBuddyDatabase::class.java, name).build()
        try {
            val library = LibraryRepositoryImpl(db, Json)
            assertEquals(1400, library.problems().single().rating)
            assertEquals(0, db.counterDao().getByTier("pupil").size)
            assertEquals(listOf(1, 1), db.counterDao().getByTier("specialist").map { it.count })
            val migrated = library.entries().first().single()
            assertEquals(true, migrated.bookmarked)
            assertEquals(true, migrated.solved)
            val saved = migrated.copy(note = "Try again", collection = "DP", reviewAt = 1000L)
            library.save(saved)
            val problem = Problem(101, "A", "Updated title", 1300, listOf("dp"))
            library.syncMentor("mentor", listOf(problem))
            assertEquals(1300, library.problems().single().rating)
            assertEquals(saved.copy(problem = problem), library.entries().first().single())
        } finally {
            db.close()
        }
    }
}
