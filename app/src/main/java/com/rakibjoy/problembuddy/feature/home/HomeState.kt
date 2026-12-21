package com.rakibjoy.problembuddy.feature.home

import com.rakibjoy.problembuddy.domain.model.*

data class HomeState(
    val handle: String? = null,
    val result: RecommendationsResult? = null,
    val busy: Boolean = true,
    val error: String? = null,
    val weeklyGoal: Int = 10,
    val hideTags: Boolean = false,
    val contest: UpcomingContest? = null,
    val delta: Int? = null,
    val due: List<PracticeEntry> = emptyList(),
    val job: TrainingJob? = null,
)
