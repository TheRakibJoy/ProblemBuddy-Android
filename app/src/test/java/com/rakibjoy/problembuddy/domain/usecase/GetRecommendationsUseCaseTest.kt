package com.rakibjoy.problembuddy.domain.usecase

import com.rakibjoy.problembuddy.core.datastore.SettingsStore
import com.rakibjoy.problembuddy.domain.model.Filters
import com.rakibjoy.problembuddy.domain.model.Fresh
import com.rakibjoy.problembuddy.domain.model.PracticeEntry
import com.rakibjoy.problembuddy.domain.model.Problem
import com.rakibjoy.problembuddy.domain.model.Submission
import com.rakibjoy.problembuddy.domain.model.UserInfo
import com.rakibjoy.problembuddy.domain.model.key
import com.rakibjoy.problembuddy.domain.repository.CodeforcesRepository
import com.rakibjoy.problembuddy.domain.repository.LibraryRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDate

class GetRecommendationsUseCaseTest {

    private lateinit var codeforces: CodeforcesRepository
    private lateinit var library: LibraryRepository
    private lateinit var settingsStore: SettingsStore
    private lateinit var useCase: GetRecommendationsUseCase

    private val handle = "tester"

    // 8 specialist problems. Ratings in [1400, 1600). Some already solved; one with
    // "ds" tag to be excluded; one marked "hidden" via interaction.
    // IDs 1-8 map to their index in the list + 1.
    private val problems = listOf(
        Problem(contestId = 100, problemIndex = "A", name = "", rating = 1400, tags = listOf("dp", "graphs")),
        Problem(contestId = 100, problemIndex = "B", name = "", rating = 1500, tags = listOf("dp", "math")),
        Problem(contestId = 101, problemIndex = "A", name = "", rating = 1500, tags = listOf("graphs")),
        Problem(contestId = 101, problemIndex = "B", name = "", rating = 1450, tags = listOf("dp", "ds")), // excluded tag
        Problem(contestId = 102, problemIndex = "A", name = "", rating = 1500, tags = listOf("dp")), // solved
        Problem(contestId = 102, problemIndex = "B", name = "", rating = 1550, tags = listOf("graphs", "math")), // solved
        Problem(contestId = 103, problemIndex = "A", name = "", rating = 1500, tags = listOf("dp", "graphs")), // hidden
        Problem(contestId = 104, problemIndex = "A", name = "", rating = 1420, tags = listOf("graphs", "math")),
    )

    @BeforeEach
    fun setUp() {
        codeforces = mockk()
        library = mockk()
        settingsStore = mockk(relaxUnitFun = true)
        every { settingsStore.goal } returns flowOf(null)
        every { settingsStore.dailyProblemDate } returns flowOf(null)
        every { library.entries() } returns flowOf(emptyList())
        useCase = GetRecommendationsUseCase(codeforces, library, settingsStore)
    }

    @Test
    fun currentRatingAndExplicitRangesCanCrossPeakTier() = runTest {
        every { settingsStore.cfHandle } returns flowOf(handle)
        every { settingsStore.difficultyOffset } returns flowOf(0)
        coEvery { codeforces.userInfoWithFallback(handle) } returns Result.success(
            Fresh(UserInfo(handle, 1300, 1650, null, null), false, 0L))
        coEvery { codeforces.userStatusWithFallback(handle, 1, 100_000) } returns Result.success(
            Fresh(listOf(sub(1, "A", 1300, listOf("dp")), sub(2, "A", 1300, listOf("dp"))), false, 0L))
        val pool = (1..8).map { Problem(it, "A", "Example $it", if (it == 8) 1700 else 1300, listOf("dp")) }
        coEvery { library.problems() } returns pool
        val result = useCase(Filters()).getOrThrow()
        assertEquals(setOf(3, 4, 5, 6, 7), result.problems.map { it.contestId }.toSet())
        assertEquals(listOf(pool.last()), useCase(Filters(minRating = 1600)).getOrThrow().problems)
        every { settingsStore.difficultyOffset } returns flowOf(300)
        assertEquals(listOf(pool.last()), useCase(Filters()).getOrThrow().problems)
    }

    private fun sub(contestId: Int, idx: String, rating: Int?, tags: List<String>, verdict: String = "OK"): Submission =
        Submission(
            id = (contestId * 1000L + idx.hashCode()),
            problem = Problem(
                contestId = contestId,
                problemIndex = idx,
                name = "",
                rating = rating,
                tags = tags,
            ),
            verdict = verdict,
            creationTimeSeconds = 0L,
        )

    @Test
    fun returnsFilteredRecommendations() = runTest {
        every { settingsStore.cfHandle } returns flowOf(handle)
        every { settingsStore.difficultyOffset } returns flowOf(0)
        coEvery { codeforces.userInfoWithFallback(handle) } returns Result.success(
            Fresh(
                value = UserInfo(handle = handle, rating = 1500, maxRating = 1500, rank = null, maxRank = null),
                stale = false,
                fetchedAt = 0L,
            ),
        )
        // User solved (102,A) and (102,B). Math and ds solves keep those tags from
        // being flagged weak, leaving "dp" and "graphs" as the weakest.
        coEvery { codeforces.userStatusWithFallback(handle, 1, 100_000) } returns Result.success(
            Fresh(
                value = listOf(
                    sub(102, "A", 1500, listOf("dp")),
                    sub(102, "B", 1550, listOf("graphs", "math")),
                    // Some math solves to make "math" not the weakest.
                    sub(200, "A", 1500, listOf("math")),
                    sub(201, "A", 1500, listOf("math")),
                    sub(202, "A", 1500, listOf("math")),
                    sub(203, "A", 1500, listOf("math")),
                    sub(204, "A", 1500, listOf("math")),
                    sub(205, "A", 1500, listOf("math")),
                    sub(206, "A", 1500, listOf("math")),
                    sub(207, "A", 1500, listOf("math")),
                    sub(208, "A", 1500, listOf("math")),
                    sub(209, "A", 1500, listOf("math")),
                    // Some ds solves
                    sub(300, "A", 1500, listOf("ds")),
                    sub(301, "A", 1500, listOf("ds")),
                    sub(302, "A", 1500, listOf("ds")),
                    sub(303, "A", 1500, listOf("ds")),
                    sub(304, "A", 1500, listOf("ds")),
                    sub(305, "A", 1500, listOf("ds")),
                    sub(306, "A", 1500, listOf("ds")),
                    sub(307, "A", 1500, listOf("ds")),
                    sub(308, "A", 1500, listOf("ds")),
                    sub(309, "A", 1500, listOf("ds")),
                ),
                stale = false,
                fetchedAt = 0L,
            ),
        )
        coEvery { library.problems() } returns problems
        every { library.entries() } returns flowOf(listOf(PracticeEntry(problems[6], skipped = true)))

        val result = useCase(
            Filters(count = 3, weakOnly = true, excludeTags = setOf("ds")),
        )

        assertTrue(result.isSuccess, "expected success, got $result")
        val returned = result.getOrThrow().problems
        assertEquals(3, returned.size)
        // Not solved
        val solvedKeys = setOf(102 to "A", 102 to "B")
        assertTrue(returned.none { (it.contestId to it.problemIndex) in solvedKeys })
        // No "ds" tag
        assertTrue(returned.none { "ds" in it.tags })
        // Not the hidden one (103,A)
        assertTrue(returned.none { it.contestId == 103 && it.problemIndex == "A" })
        // weakOnly with weak tags including "dp" or "graphs" — every result has at least one
        assertTrue(returned.all { p -> p.tags.any { it == "dp" || it == "graphs" } })
    }

    @Test
    fun retainedPicksWaitForVerdictsAndBrokenProblemsStayOutOfEveryQueue() = runTest {
        every { settingsStore.cfHandle } returns flowOf(handle)
        every { settingsStore.difficultyOffset } returns flowOf(0)
        every { settingsStore.dailyProblemDate } returns flowOf("$handle/${LocalDate.now()}/1500/null")
        every { settingsStore.dailyProblemJson } returns flowOf("Warm-up=100-A|Focus 1=100-B|Retry=101-A")
        coEvery { codeforces.userInfoWithFallback(handle) } returns Result.success(
            Fresh(UserInfo(handle, 1500, 1500, null, null), false, 0L))
        val pending = sub(100, "A", 1400, listOf("dp"), "TESTING")
        val broken = sub(101, "A", 1500, listOf("*broken"), "WRONG_ANSWER").copy(participantType = "CONTESTANT")
        val missed = problems[3].copy(tags = listOf("*broken"))
        coEvery { library.problems() } returns listOf(problems[0], problems[1], problems[2], missed)
        coEvery { codeforces.userStatusWithFallback(handle, 1, 100_000) } returns Result.success(
            Fresh(listOf(pending, broken), false, 0L))
        val testing = useCase(Filters()).getOrThrow()
        assertTrue(testing.plan.first().pending)
        assertEquals("100-B", testing.nextPick?.problem?.key)
        assertEquals(listOf("100-B"), testing.problems.map { it.key })
        assertTrue(testing.upsolve.isEmpty())
        assertTrue(testing.plan.none { it.problem.contestId == 101 })
        coEvery { codeforces.userStatusWithFallback(handle, 1, 100_000) } returns Result.success(
            Fresh(listOf(pending.copy(verdict = "OK"), broken), false, 0L))
        val judged = useCase(Filters()).getOrThrow()
        assertTrue(judged.plan.first().complete)
        assertEquals(1, judged.acceptedCount)
        assertEquals("100-B", judged.nextPick?.problem?.key)
    }

    @Test
    fun localMarksExcludePicksWithoutInflatingCodeforcesTotals() = runTest {
        every { settingsStore.cfHandle } returns flowOf(handle)
        every { settingsStore.difficultyOffset } returns flowOf(0)
        every { library.entries() } returns flowOf(listOf(PracticeEntry(problems.first(), solved = true)))
        coEvery { library.problems() } returns problems.take(1)
        coEvery { codeforces.userInfoWithFallback(handle) } returns Result.success(
            Fresh(UserInfo(handle, 1500, 1500, null, null), false, 0L))
        coEvery { codeforces.userStatusWithFallback(handle, 1, 100_000) } returns Result.success(
            Fresh(emptyList<Submission>(), false, 0L))
        val result = useCase(Filters()).getOrThrow()
        assertTrue(result.problems.isEmpty())
        assertEquals(0, result.acceptedCount)
        assertEquals(0, result.weekly)
        assertEquals(setOf("100-A"), result.solved)
        assertTrue(result.topics.all { it.covered == 0 })
    }

    @Test
    fun noHandle_returnsFailure() = runTest {
        every { settingsStore.cfHandle } returns flowOf(null)

        val result = useCase(Filters())

        assertTrue(result.isFailure)
        val err = result.exceptionOrNull()
        assertNotNull(err)
        assertTrue(err is IllegalStateException)
    }

    @Test
    fun userInfoFailure_propagates() = runTest {
        every { settingsStore.cfHandle } returns flowOf(handle)
        val boom = RuntimeException("cf down")
        coEvery { codeforces.userInfoWithFallback(handle) } returns Result.failure(boom)

        val result = useCase(Filters())

        assertTrue(result.isFailure)
        assertEquals(boom, result.exceptionOrNull())
    }
}
