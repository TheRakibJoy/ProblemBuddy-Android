package com.rakibjoy.problembuddy.domain.model

data class RecommendationsResult(
    val problems: List<Problem>,
    val stale: Boolean,
    val fetchedAt: Long,
    val total: Int,
    val librarySize: Int,
    val rating: Int,
    val topics: List<Topic>,
    val upsolve: List<Problem>,
    val plan: List<Pick>,
    val solved: Set<String>,
    val availableTags: List<String>,
    val goal: Tier?,
    val recentContests: List<Int>,
    val excluded: Set<String>,
    val reasons: Map<String, String>,
    val weekly: Int,
    val streak: Int,
    val todaySolved: Boolean,
    val info: UserInfo,
    val acceptedCount: Int,
) {
    val nextPick get() = plan.firstOrNull { !it.complete && !it.pending }
}
