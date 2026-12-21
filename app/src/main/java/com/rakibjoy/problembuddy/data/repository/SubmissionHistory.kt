package com.rakibjoy.problembuddy.data.repository

import com.rakibjoy.problembuddy.domain.model.Submission
import java.io.IOException

/** Both personal sync and mentor imports must verify the last row before replacing local data. */
internal suspend fun loadCompleteHistory(
    pageSize: Int = 100_000,
    page: suspend (from: Int, count: Int) -> List<Submission>,
): List<Submission> {
    require(pageSize >= 2)
    val rows = page(1, pageSize).toMutableList()
    if (rows.isEmpty()) return emptyList()
    val seen = rows.mapTo(HashSet()) { it.id }
    if (seen.size != rows.size) throw IOException("Duplicate submission in history")
    var fullPage = rows.size == pageSize
    while (true) {
        // Codeforces offsets start at one. Overlap the last row to detect a
        // shifted page, and check that a short response really ended there.
        val next = page(rows.size, if (fullPage) pageSize else 2)
        if (next.firstOrNull()?.id != rows.last().id) throw IOException("Submission history changed during sync")
        if (next.size == 1) return rows
        if (!fullPage) throw IOException("Incomplete submission history")
        for (i in 1 until next.size) {
            if (!seen.add(next[i].id)) throw IOException("Overlapping submission history")
            rows.add(next[i])
        }
        fullPage = next.size == pageSize
    }
}
