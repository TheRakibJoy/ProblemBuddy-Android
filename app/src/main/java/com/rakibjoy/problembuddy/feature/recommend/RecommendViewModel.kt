package com.rakibjoy.problembuddy.feature.recommend

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rakibjoy.problembuddy.core.datastore.SettingsStore
import com.rakibjoy.problembuddy.core.work.RevisionScheduler
import com.rakibjoy.problembuddy.data.PracticeUpdates
import com.rakibjoy.problembuddy.domain.model.*
import com.rakibjoy.problembuddy.domain.repository.LibraryRepository
import com.rakibjoy.problembuddy.domain.usecase.GetRecommendationsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RecommendViewModel @Inject constructor(
    getRecommendations: GetRecommendationsUseCase,
    private val library: LibraryRepository,
    private val codeforces: com.rakibjoy.problembuddy.domain.repository.CodeforcesRepository,
    private val reminders: RevisionScheduler,
    private val updates: PracticeUpdates,
    private val settings: SettingsStore,
) : ViewModel() {
    private val _state = MutableStateFlow(RecommendState())
    val state = _state.asStateFlow()
    private val _effects = Channel<RecommendEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()
    private val filters = MutableStateFlow(Filters())

    init {
        settings.hideTags.distinctUntilChanged().onEach { v -> _state.update { it.copy(hideTags = v) } }
            .launchIn(viewModelScope)
        settings.recsPerLoad.distinctUntilChanged().onEach { v -> filters.update { it.copy(count = v) } }
            .launchIn(viewModelScope)
        library.entries().onEach { entries ->
            _state.update { it.copy(entries = entries.associateBy { e -> e.problem.key }) }
        }.launchIn(viewModelScope)
        viewModelScope.launch {
            combine(filters, updates.changes) { f, _ -> f }.collectLatest { f ->
                _state.update { it.copy(loading = true, error = null, filters = f) }
                getRecommendations(f).fold(
                    onSuccess = { r ->
                        _state.update { it.copy(loading = false, problems = r.problems, stale = r.stale,
                            upsolve = r.upsolve, fetchedAtMillis = r.fetchedAt, totalMatching = r.total,
                            reasons = r.reasons, tags = r.availableTags, hasCorpus = r.librarySize > 0, solvedKeys = r.solved) }
                        // Fetch unattempted problems separately so a slow problemset never blocks picks.
                        if (!r.stale && r.recentContests.isNotEmpty()) {
                            val extra = codeforces.problemset().getOrNull().orEmpty().filter {
                                it.contestId in r.recentContests && it.key !in r.excluded &&
                                    (it.rating ?: 0) in (r.rating - 300)..(r.rating + 300) && "*broken" !in it.tags
                            }
                            _state.update { current ->
                                val queue = (r.upsolve + extra).distinctBy { it.key }
                                    .filter { current.entries[it.key]?.skipped != true }
                                    .sortedBy { p -> r.recentContests.indexOf(p.contestId).takeIf { it >= 0 } ?: Int.MAX_VALUE }
                                current.copy(upsolve = queue, reasons = extra.associate { it.key to "From a recent contest" } + r.reasons)
                            }
                        }
                    },
                    onFailure = { e -> _state.update { it.copy(loading = false, error = e.message ?: "Sync failed") } }
                )
            }
        }
    }

    private fun save(entry: PracticeEntry) = viewModelScope.launch {
        val old = _state.value.entries[entry.problem.key]
        library.save(entry)
        if (old?.reviewAt != entry.reviewAt) reminders.update(entry)
    }

    fun onIntent(intent: RecommendIntent) {
        when (intent) {
            RecommendIntent.Refresh -> viewModelScope.launch { updates.refresh() }
            RecommendIntent.ToggleSpoilers -> viewModelScope.launch { settings.setHideTags(!_state.value.hideTags) }
            RecommendIntent.OpenFilters -> _state.update { it.copy(filterSheetOpen = true) }
            RecommendIntent.CloseFilters -> _state.update { it.copy(filterSheetOpen = false) }
            is RecommendIntent.ApplyFilters -> {
                filters.value = intent.filters
                _state.update { it.copy(filterSheetOpen = false) }
            }
            is RecommendIntent.Save -> save(intent.entry)
            is RecommendIntent.OpenUrl -> _effects.trySend(RecommendEffect.OpenUrl(intent.problem.url))
            is RecommendIntent.MarkSolved, is RecommendIntent.Skip -> {
                val p = if (intent is RecommendIntent.Skip) intent.problem else (intent as RecommendIntent.MarkSolved).problem
                val before = _state.value.entries[p.key] ?: PracticeEntry(p)
                val skip = intent is RecommendIntent.Skip
                save(if (skip) before.copy(skipped = true) else before.copy(solved = true))
                _effects.trySend(RecommendEffect.Undo(before, if (skip) "Problem skipped" else "Marked solved"))
            }
        }
    }
}
