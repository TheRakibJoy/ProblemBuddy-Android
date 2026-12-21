package com.rakibjoy.problembuddy.domain.usecase

import com.rakibjoy.problembuddy.domain.model.IngestProgress
import com.rakibjoy.problembuddy.domain.model.IngestProgress.Phase
import com.rakibjoy.problembuddy.domain.model.key
import com.rakibjoy.problembuddy.domain.repository.CodeforcesRepository
import com.rakibjoy.problembuddy.domain.repository.LibraryRepository
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

class IngestHandleUseCase @Inject constructor(
    private val codeforces: CodeforcesRepository,
    private val library: LibraryRepository,
) {
    operator fun invoke(handles: List<String>) = flow {
        for (handle in handles) {
            emit(IngestProgress(handle, null, 0, 0, Phase.FETCHING_SUBMISSIONS))
            val result = codeforces.userStatus(handle, 1, 100_000)
            val submissions = result.getOrNull().orEmpty()
            val problems = submissions.asSequence()
                .filter { it.verdict == "OK" }
                .map { it.problem }
                .filter { it.contestId > 0 && it.problemIndex.isNotBlank() && it.rating != null }
                .distinctBy { it.key }.toList()
            if (problems.isEmpty()) {
                val error = if (result.isFailure) "Could not sync $handle. Try again."
                    else "No rated solves found for $handle. Try a different mentor."
                emit(IngestProgress(handle, null, 0, 0, Phase.FAILED, error))
                return@flow
            }
            // Replacing an existing library prunes missing solves. Confirm the reported
            // last submission really is the last one before committing the replacement.
            val tail = codeforces.userStatus(handle, submissions.size, 2).getOrNull()
            if (tail?.singleOrNull()?.id != submissions.last().id) {
                emit(IngestProgress(handle, null, 0, 0, Phase.FAILED,
                    "Could not verify the full history for $handle. Library unchanged. Try again."))
                return@flow
            }
            emit(IngestProgress(handle, null, 0, problems.size, Phase.WRITING_CORPUS))
            library.syncMentor(handle, problems)
            emit(IngestProgress(handle, null, problems.size, problems.size, Phase.COMPLETED))
        }
    }
}
