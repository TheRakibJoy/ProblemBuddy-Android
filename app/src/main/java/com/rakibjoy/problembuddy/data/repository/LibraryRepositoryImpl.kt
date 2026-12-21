package com.rakibjoy.problembuddy.data.repository

import androidx.room.withTransaction
import com.rakibjoy.problembuddy.core.database.ProblemBuddyDatabase
import com.rakibjoy.problembuddy.core.database.entity.*
import com.rakibjoy.problembuddy.data.cache.*
import com.rakibjoy.problembuddy.data.mapper.*
import com.rakibjoy.problembuddy.domain.model.*
import com.rakibjoy.problembuddy.domain.repository.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepositoryImpl @Inject constructor(
    private val db: ProblemBuddyDatabase,
    private val json: Json,
) : LibraryRepository {
    private val dao = db.practiceDao()

    // A mentor can be removed without deleting any problems when all were shared.
    override fun changes() = combine(dao.libraryChanges(), dao.contributions()) { count, _ -> count }
    override fun contributions() = dao.contributions().map { rows -> rows.associate { it.handle to it.total } }

    override suspend fun problems() = db.withTransaction {
        val sources = dao.links().groupBy({ it.problemKey }, { it.handle })
        dao.library().map { row ->
            val p = row.toDomain()
            p.copy(mentors = sources[p.key].orEmpty())
        }
    }

    override suspend fun syncMentor(handle: String, problems: List<Problem>) = db.withTransaction {
        require(problems.isNotEmpty())
        val old = dao.library().associateBy { it.toDomain().key }
        val byKey = problems.associateBy { it.key }
        val rows = byKey.values.map { p ->
            p.toEntity(Tier.forMaxRating(requireNotNull(p.rating))).copy(id = old[p.key]?.id ?: 0)
        }
        dao.removeHandle(handle)
        db.handleDao().insert(HandleEntity(handle))
        dao.unlink(handle)
        dao.updateProblems(rows.filter { it.id != 0L })
        db.problemDao().insertAll(rows.filter { it.id == 0L })
        dao.link(byKey.keys.map { MentorLink(handle, it) })
        for (key in dao.practiceKeys()) {
            val current = byKey[key] ?: continue
            dao.updateProblemMetadata(key, json.encodeToString(ProblemPersisted.serializer(), current.toPersisted()))
        }
        rebuildCounts()
    }

    override suspend fun remove(handle: String) = db.withTransaction {
        dao.unlink(handle)
        dao.removeHandle(handle)
        db.trainingJobDao().deleteByHandle(handle)
        rebuildCounts()
    }

    private suspend fun rebuildCounts() {
        dao.prune()
        val totals = mutableMapOf<Pair<String, String>, Int>()
        for (row in dao.library()) {
            for (tag in row.toDomain().tags.distinct()) {
                val key = row.tier to tag
                totals[key] = (totals[key] ?: 0) + 1
            }
        }
        db.counterDao().deleteAll()
        db.counterDao().upsertAll(totals.map { (key, n) ->
            CounterEntity(tagName = key.second, tier = key.first, count = n)
        })
    }

    override suspend fun reset() = db.withTransaction {
        dao.clearLinks()
        db.handleDao().deleteAll()
        db.problemDao().deleteAll()
        db.interactionDao().deleteAll()
        db.trainingJobDao().deleteAll()
        db.counterDao().deleteAll()
    }

    override fun entries() = dao.observeEntries().map { list ->
        list.map { row ->
            PracticeEntry(
                json.decodeFromString(ProblemPersisted.serializer(), row.problemJson).toDomain(),
                row.bookmarked, row.collection, row.note, row.reviewAt, row.skipped, row.solved
            )
        }
    }.flowOn(Dispatchers.Default)

    override suspend fun save(entry: PracticeEntry) = db.withTransaction {
        val p = entry.problem
        if (!entry.saved && !entry.skipped && !entry.solved) dao.forget(p.key)
        else dao.save(PracticeEntity(
            p.key, json.encodeToString(ProblemPersisted.serializer(), p.toPersisted()),
            entry.bookmarked, entry.collection, entry.note, entry.reviewAt,
            entry.skipped, entry.solved, System.currentTimeMillis()
        ))
    }
}
