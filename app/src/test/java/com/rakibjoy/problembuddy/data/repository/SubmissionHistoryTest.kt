package com.rakibjoy.problembuddy.data.repository

import com.rakibjoy.problembuddy.domain.model.Problem
import com.rakibjoy.problembuddy.domain.model.Submission
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

class SubmissionHistoryTest {
    private val problem = Problem(1, "A", "Sample", 800, emptyList())
    private fun row(id: Int) = Submission(id.toLong(), problem, "OK", id.toLong())

    @Test fun readsBeyondTheFirstHundredThousandWithoutDuplicatingTheBoundary() = runTest {
        val calls = mutableListOf<Pair<Int, Int>>()
        val history = loadCompleteHistory { from, count ->
            calls += from to count
            (from until minOf(from + count, 100_002)).map(::row)
        }
        assertEquals(listOf(1 to 100_000, 100_000 to 100_000, 100_001 to 2), calls)
        assertEquals(100_001, history.size)
        assertEquals(100_001L, history.last().id)
    }

    @Test fun handlesEmptyAndExactBoundaryHistories() = runTest {
        for (size in listOf(0, 1, 2, 3, 4, 5, 9)) {
            val rows = (1..size).map(::row)
            val history = loadCompleteHistory(3) { from, count -> rows.drop(from - 1).take(count) }
            assertEquals(rows, history)
        }
    }

    @Test fun rejectsShiftedOrRepeatedPagesBeforeTheyCanReplaceStoredHistory() = runTest {
        for (next in listOf(listOf(2, 3, 4), listOf(3, 2, 1), emptyList())) {
            val failure = runCatching {
                loadCompleteHistory(3) { from, _ -> (if (from == 1) listOf(1, 2, 3) else next).map(::row) }
            }.exceptionOrNull()
            assertTrue(failure is IOException)
        }
    }
}
