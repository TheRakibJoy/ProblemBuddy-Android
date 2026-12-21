package com.rakibjoy.problembuddy.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rakibjoy.problembuddy.core.datastore.SettingsStore
import com.rakibjoy.problembuddy.data.PracticeUpdates
import com.rakibjoy.problembuddy.domain.model.*
import com.rakibjoy.problembuddy.domain.repository.*
import com.rakibjoy.problembuddy.domain.usecase.GetRecommendationsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val settings: SettingsStore,
    private val updates: PracticeUpdates,
    private val api: CodeforcesRepository,
    library: LibraryRepository,
    jobs: TrainingJobRepository,
    getRecommendations: GetRecommendationsUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(HomeState())
    val state = _state.asStateFlow()

    init {
        settings.weeklyGoal.distinctUntilChanged().onEach { v -> _state.update { it.copy(weeklyGoal = v) } }
            .launchIn(viewModelScope)
        settings.hideTags.distinctUntilChanged().onEach { v -> _state.update { it.copy(hideTags = v) } }
            .launchIn(viewModelScope)
        jobs.observeLatest().onEach { job -> _state.update { it.copy(job = job) } }.launchIn(viewModelScope)
        viewModelScope.launch {
            val handle = settings.cfHandle.first() ?: return@launch
            _state.update { it.copy(handle = handle) }
            updates.changes.collectLatest {
                _state.update { it.copy(busy = true) }
                val result = getRecommendations(Filters())
                val due = library.entries().first().filter { (it.reviewAt ?: Long.MAX_VALUE) <= System.currentTimeMillis() }
                _state.update { it.copy(result = result.getOrNull() ?: it.result, busy = false, due = due,
                    error = result.exceptionOrNull()?.message) }
                if (settings.cfHandle.first() != handle) return@collectLatest
                val next = api.upcomingContests().getOrNull()?.filter {
                    it.startTimeSeconds > System.currentTimeMillis() / 1000
                }?.minByOrNull { it.startTimeSeconds }
                val last = api.userRating(handle).getOrNull()?.lastOrNull()
                _state.update { it.copy(contest = next, delta = last?.let { c -> c.newRating - c.oldRating }) }
            }
        }
    }

    fun refresh() = viewModelScope.launch { updates.refresh() }
    fun goal(tier: Tier?) = viewModelScope.launch { settings.setGoal(tier) }
}
