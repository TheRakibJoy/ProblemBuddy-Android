package com.rakibjoy.problembuddy

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rakibjoy.problembuddy.core.database.ProblemBuddyDatabase
import com.rakibjoy.problembuddy.core.database.entity.CachedPayloadEntity
import com.rakibjoy.problembuddy.core.network.CodeforcesApi
import com.rakibjoy.problembuddy.core.network.dto.*
import com.rakibjoy.problembuddy.data.repository.*
import com.rakibjoy.problembuddy.domain.model.*
import com.rakibjoy.problembuddy.domain.usecase.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class PracticeRegressionTest {
    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, ProblemBuddyDatabase::class.java).build()
    private val library = LibraryRepositoryImpl(db, Json)
    private var newest = 520
    private var offline = false
    private var verdict = "TESTING"
    private var truncateFullResponse = false
    private val api = object : CodeforcesApi {
        override suspend fun userInfo(handles: String) = CfEnvelope("OK", listOf(UserInfoDto(handles, 1300, 1650)))
        override suspend fun problemset() = CfEnvelope("OK", ProblemSetDto(emptyList()))
        override suspend fun contestList(gym: Boolean) = CfEnvelope("OK", emptyList<ContestDto>())
        override suspend fun userRating(handle: String) = CfEnvelope("OK", emptyList<RatingChangeDto>())
        override suspend fun userStatus(handle: String, from: Int, count: Int): CfEnvelope<List<SubmissionDto>> {
            if (offline) throw IOException("offline")
            val ids = when (handle) {
                "first" -> listOf(5, 4, 3, 2, 1)
                "second" -> listOf(7, 6, 5)
                else -> (newest downTo 1).toList()
            }
            val limit = if (truncateFullResponse && count == 100_000) 1 else count
            return CfEnvelope("OK", ids.drop(from - 1).take(limit).map { id ->
                SubmissionDto(id.toLong(), ProblemDto(id, "A", "Example $id", 1300, listOf("dp")),
                    if (id == 520) verdict else "OK", id.toLong())
            })
        }
    }

    private fun repo() = CodeforcesRepositoryImpl(api, db.cachedPayloadDao(), Json)
    private suspend fun sync() = repo().userStatusWithFallback("student", 1, 100000).getOrThrow()
    @After fun close() = db.close()

    @Test fun historySurvivesColdStartAndUpdatesWithNewAndRejudgedSubmissions() = runBlocking {
        assertEquals(520, sync().value.size)
        verdict = "OK"
        assertEquals("OK", sync().value.first().verdict)
        newest++
        assertEquals(521, sync().value.size)
        offline = true
        val cached = sync()
        assertTrue(cached.stale)
        assertEquals(521, cached.value.size)
        assertEquals(1L, cached.value.last().id)
        repo().clear()
        assertTrue(repo().userStatusWithFallback("student", 1, 100000).isFailure)
    }

    @Test fun truncatedApiResultDoesNotReplaceHistory() = runBlocking {
        assertEquals(520, sync().value.size)
        newest = 4
        val result = sync()
        assertTrue(result.stale)
        assertEquals(520, result.value.size)
    }

    @Test fun legacyPartialHistoryIsAnOfflineFallbackUntilFullRefresh() = runBlocking {
        val payload = """[{"id":520,"verdict":"OK","problem":{"contestId":520,"problemIndex":"A"}}]"""
        db.cachedPayloadDao().upsert(CachedPayloadEntity(cacheKey = "userStatus:student:1:100000",
            payloadJson = payload, fetchedAt = 123L))
        offline = true
        assertEquals(520L, sync().value.single().id)
        offline = false
        verdict = "OK"
        truncateFullResponse = true
        assertTrue(sync().stale)
        truncateFullResponse = false
        assertEquals(520, sync().value.size)
        offline = true
        assertEquals(520, sync().value.size)
    }

    @Test fun incompleteMentorSyncDoesNotPrunePreviouslyImportedSolves() = runBlocking {
        val ingest = IngestHandleUseCase(repo(), library)
        assertEquals(IngestProgress.Phase.COMPLETED, ingest(listOf("first")).last().phase)
        truncateFullResponse = true
        assertEquals(IngestProgress.Phase.FAILED, ingest(listOf("first")).last().phase)
        assertEquals(5, library.problems().size)
        assertEquals(5, library.contributions().first()["first"])
    }

    @Test fun pendingVerdictOnAnOlderPageRefreshesWhenTheNewestIdIsUnchanged() = runBlocking {
        newest = 670
        assertEquals("TESTING", sync().value.single { it.id == 520L }.verdict)
        verdict = "OK"
        val refreshed = sync()
        assertEquals(670, refreshed.value.size)
        assertEquals("OK", refreshed.value.single { it.id == 520L }.verdict)
    }

    @Test fun removingAFullyOverlappingMentorRefreshesAttribution() = runBlocking {
        val ingest = IngestHandleUseCase(repo(), library)
        ingest(listOf("first")).toList()
        library.syncMentor("duplicate", library.problems())
        val initial = CompletableDeferred<Unit>()
        val updated = async {
            library.changes().map { library.problems() }.first { rows ->
                if (rows.all { "duplicate" in it.mentors }) initial.complete(Unit)
                rows.all { it.mentors == listOf("first") }
            }
        }
        withTimeout(5_000) {
            initial.await()
            library.remove("duplicate")
            assertEquals(5, updated.await().size)
        }
    }

    @Test fun libraryMaintainsAttributionAndAccurateCounts() = runBlocking {
        val ingest = IngestHandleUseCase(repo(), library)
        ingest(listOf("first", "first", "second")).toList()
        val problems = library.problems()
        assertEquals(7, problems.size)
        val shared = problems.first { it.contestId == 5 }
        assertEquals("Example 5", shared.title)
        assertEquals(listOf("first", "second"), shared.mentors)
        assertEquals(7, db.counterDao().getByTier("pupil").single().count)
        library.save(PracticeEntry(shared, bookmarked = true, collection = "DP", note = "Review later"))
        library.remove("first")
        assertEquals(3, library.problems().size)
        assertEquals(3, db.counterDao().getByTier("pupil").single().count)
        library.reset()
        assertEquals(0, library.problems().size)
        assertEquals("Review later", library.entries().first().single().note)
        offline = true
        assertEquals(IngestProgress.Phase.FAILED, ingest(listOf("missing")).last().phase)
    }
}
