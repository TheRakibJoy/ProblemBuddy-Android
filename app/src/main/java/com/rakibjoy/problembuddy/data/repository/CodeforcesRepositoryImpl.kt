package com.rakibjoy.problembuddy.data.repository

import com.rakibjoy.problembuddy.core.database.dao.CachedPayloadDao
import com.rakibjoy.problembuddy.core.database.entity.CachedPayloadEntity
import com.rakibjoy.problembuddy.core.network.CodeforcesApi
import com.rakibjoy.problembuddy.core.network.dto.CfEnvelope
import com.rakibjoy.problembuddy.data.cache.SubmissionPersisted
import com.rakibjoy.problembuddy.data.cache.UserInfoPersisted
import com.rakibjoy.problembuddy.data.cache.toDomain
import com.rakibjoy.problembuddy.data.cache.toPersisted
import com.rakibjoy.problembuddy.data.mapper.toDomain
import com.rakibjoy.problembuddy.data.mapper.toUpcoming
import com.rakibjoy.problembuddy.domain.model.CodeforcesException
import com.rakibjoy.problembuddy.domain.model.Fresh
import com.rakibjoy.problembuddy.domain.model.RatingChange
import com.rakibjoy.problembuddy.domain.model.Submission
import com.rakibjoy.problembuddy.domain.model.UpcomingContest
import com.rakibjoy.problembuddy.domain.model.UserInfo
import com.rakibjoy.problembuddy.domain.repository.CodeforcesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CodeforcesRepositoryImpl @Inject constructor(
    private val api: CodeforcesApi,
    private val cachedPayloadDao: CachedPayloadDao,
    private val json: Json,
) : CodeforcesRepository {

    private val sync = Mutex()
    private val writes = Mutex()
    @Volatile private var generation = 0
    private var history: Pair<String, Fresh<List<Submission>>>? = null

    override suspend fun clear() {
        generation++
        sync.withLock {
            writes.withLock {
                history = null
                cache.clear()
                cachedPayloadDao.deleteAll()
            }
        }
    }

    override suspend fun invalidateHistory() {
        sync.withLock { history = null }
    }

    private data class CacheEntry<T>(val value: T, val expiresAt: Long)

    private val cache = ConcurrentHashMap<String, CacheEntry<*>>()

    private val defaultTtlMs: Long = 5 * 60 * 1000L

    @Suppress("UNCHECKED_CAST")
    private fun <T> getCached(key: String): T? {
        val entry = cache[key] ?: return null
        if (System.currentTimeMillis() > entry.expiresAt) {
            cache.remove(key)
            return null
        }
        return entry.value as T
    }

    private fun <T> putCached(key: String, value: T, ttlMs: Long = defaultTtlMs) {
        cache[key] = CacheEntry(value, System.currentTimeMillis() + ttlMs)
    }

    override suspend fun userInfo(handle: String): Result<UserInfo> =
        fetch("userInfo:$handle") {
            val env = api.userInfo(handle)
            val dto = env.resolveOk().firstOrNull()
                ?: throw CodeforcesException.HandleNotFound()
            dto.toDomain()
        }

    override suspend fun userRating(handle: String): Result<List<RatingChange>> =
        fetch("userRating:$handle") {
            api.userRating(handle).resolveOk().map { it.toDomain() }
        }

    override suspend fun problemset() = fetch("problemset", ttlMs = 6 * 60 * 60_000L) {
        api.problemset().resolveOk().problems.map { it.toDomain() }
    }

    override suspend fun upcomingContests(): Result<List<UpcomingContest>> =
        fetch("upcomingContests", ttlMs = 15 * 60 * 1000L) {
            api.contestList(gym = false).resolveOk().mapNotNull { it.toUpcoming() }
        }

    override suspend fun userStatus(
        handle: String,
        from: Int,
        count: Int,
    ): Result<List<Submission>> =
        fetch("userStatus:$handle:$from:$count") {
            api.userStatus(handle, from, count).resolveOk().map { it.toDomain() }
        }

    override suspend fun completeUserHistory(handle: String): Result<List<Submission>> =
        fetch("userStatus:$handle:full") {
            loadCompleteHistory { from, count ->
                api.userStatus(handle, from, count).resolveOk().map { it.toDomain() }
            }
        }

    override suspend fun userInfoWithFallback(handle: String): Result<Fresh<UserInfo>> {
        val version = generation
        val key = "userInfo:$handle"
        val live = userInfo(handle)
        return live.fold(
            onSuccess = { info ->
                val now = System.currentTimeMillis()
                persistPayload(key, json.encodeToString(UserInfoPersisted.serializer(), info.toPersisted()), now, version)
                Result.success(Fresh(info, stale = false, fetchedAt = now))
            },
            onFailure = { err ->
                val cached = loadCachedUserInfo(key)
                if (cached != null) {
                    Result.success(Fresh(cached.first, stale = true, fetchedAt = cached.second))
                } else {
                    Result.failure(err)
                }
            },
        )
    }

    override suspend fun userStatusWithFallback(
        handle: String,
        from: Int,
        count: Int,
    ): Result<Fresh<List<Submission>>> {
        if (from != 1 || count < 1000) {
            return userStatus(handle, from, count).map { Fresh(it, false, System.currentTimeMillis()) }
        }
        val version = generation
        return withContext(Dispatchers.IO) {
            sync.withLock {
                if (version != generation) throw CancellationException("Data reset")
                val key = "userStatus:$handle:1:$count"
                val memory = history?.takeIf { it.first == key }?.second
                if (memory != null && System.currentTimeMillis() - memory.fetchedAt < 30_000) {
                    return@withLock Result.success(memory)
                }
                val disk = if (memory == null) readSnapshot(key) else null
                val previous = memory ?: disk?.history
                try {
                    // Version 1 could persist only the newest submissions on a cold start.
                    // Keep those rows as an offline fallback, never as a sync checkpoint.
                    val merged = if (disk?.legacy == true) {
                        fetchChanges(handle, emptyList()).also {
                            if (it.size < disk.history.value.size) throw IOException("Incomplete history")
                        }
                    } else fetchChanges(handle, previous?.value.orEmpty())
                    val fresh = Fresh(merged, false, System.currentTimeMillis())
                    if (version != generation) throw CancellationException("Data reset")
                    saveSnapshot(key, fresh)
                    history = key to fresh
                    Result.success(fresh)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (previous != null) Result.success(previous.copy(stale = true))
                    else Result.failure(mapError(e))
                }
            }
        }
    }

    // Keep paging through the oldest pending verdict even if we already saw
    // the newest persisted ID. Contest system tests can span more than one page.
    private suspend fun fetchChanges(handle: String, old: List<Submission>): List<Submission> {
        suspend fun page(from: Int, count: Int) =
            api.userStatus(handle, from, count).resolveOk().map { it.toDomain() }
        if (old.isEmpty()) return completeUserHistory(handle).getOrThrow()
        val checkpoint = old.lastOrNull { it.verdict == null || it.verdict == "TESTING" } ?: old.first()
        val changes = mutableListOf<Submission>()
        repeat(6) { offset ->
            val batch = page(1 + offset * 100, 100)
            changes.addAll(batch)
            if (batch.any { it.id == checkpoint.id }) {
                return (changes + old).distinctBy { it.id }
            }
            if (batch.size < 100) {
                if (changes.isEmpty()) throw IOException("Incomplete submission response")
                if (changes.size < old.size) throw IOException("Missing checkpoint in truncated history")
                return changes.distinctBy { it.id }
            }
        }
        return completeUserHistory(handle).getOrThrow().also {
            if (it.size < old.size) throw IOException("Incomplete history")
        }
    }

    private val serializer = ListSerializer(SubmissionPersisted.serializer())

    // Smaller rows avoid CursorWindow limits on long histories. The header and
    // every page are replaced in one transaction, including on the first sync.
    private suspend fun saveSnapshot(key: String, snapshot: Fresh<List<Submission>>) {
        val pages = snapshot.value.chunked(250).mapIndexed { i, page ->
            CachedPayloadEntity(cacheKey = "$key#$i", payloadJson = json.encodeToString(
                serializer, page.map { it.toPersisted() }), fetchedAt = snapshot.fetchedAt)
        }
        val header = CachedPayloadEntity(cacheKey = key, payloadJson = pages.size.toString(),
            fetchedAt = snapshot.fetchedAt)
        cachedPayloadDao.replaceSnapshot(key, pages + header)
    }

    private data class DiskSnapshot(val history: Fresh<List<Submission>>, val legacy: Boolean)

    private suspend fun readSnapshot(key: String): DiskSnapshot? {
        return try {
            val header = cachedPayloadDao.get(key) ?: return null
            val count = header.payloadJson.toIntOrNull()
            val values = if (count == null) {
                json.decodeFromString(serializer, header.payloadJson) // v1 cache
            } else {
                (0 until count).flatMap { i ->
                    val page = cachedPayloadDao.get("$key#$i") ?: return null
                    json.decodeFromString(serializer, page.payloadJson)
                }
            }
            DiskSnapshot(Fresh(values.map { it.toDomain() }, true, header.fetchedAt), legacy = count == null)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) { null }
    }

    private fun mapError(e: Exception) = when {
        e is CodeforcesException -> e
        e is HttpException && e.code() in listOf(429, 503) -> CodeforcesException.RateLimited()
        else -> CodeforcesException.CodeforcesUnavailable(e.message ?: "Could not load submissions")
    }

    private suspend fun persistPayload(key: String, payloadJson: String, fetchedAt: Long, version: Int) {
        writes.withLock {
            if (generation == version) cachedPayloadDao.upsert(
                CachedPayloadEntity(cacheKey = key, payloadJson = payloadJson, fetchedAt = fetchedAt)
            )
        }
    }

    private suspend fun loadCachedUserInfo(key: String): Pair<UserInfo, Long>? =
        withContext(Dispatchers.IO) {
            val entity = runCatching { cachedPayloadDao.get(key) }.getOrNull() ?: return@withContext null
            runCatching {
                json.decodeFromString(UserInfoPersisted.serializer(), entity.payloadJson).toDomain()
            }.getOrNull()?.let { it to entity.fetchedAt }
        }

    private suspend fun <T> fetch(
        cacheKey: String,
        ttlMs: Long = defaultTtlMs,
        block: suspend () -> T,
    ): Result<T> {
        val version = generation
        getCached<T>(cacheKey)?.let { return Result.success(it) }
        return withContext(Dispatchers.IO) {
            try {
                val value = block()
                if (version == generation && !cacheKey.startsWith("userStatus:")) putCached(cacheKey, value, ttlMs)
                Result.success(value)
            } catch (e: CancellationException) {
                throw e
            } catch (e: CodeforcesException) {
                Result.failure(e)
            } catch (e: HttpException) {
                val mapped = when (e.code()) {
                    429, 503 -> CodeforcesException.RateLimited()
                    else -> CodeforcesException.CodeforcesUnavailable(
                        e.message() ?: "HTTP ${e.code()}"
                    )
                }
                Result.failure(mapped)
            } catch (e: IOException) {
                Result.failure(CodeforcesException.CodeforcesUnavailable(e.message ?: "Network error"))
            } catch (e: Exception) {
                Result.failure(CodeforcesException.CodeforcesUnavailable(e.message ?: "Unknown error"))
            }
        }
    }

    private fun <T> CfEnvelope<T>.resolveOk(): T {
        if (status == "OK") {
            return result ?: throw CodeforcesException.CodeforcesUnavailable("Empty result")
        }
        val comment = comment.orEmpty()
        throw if (comment.contains("not found", ignoreCase = true)) {
            CodeforcesException.HandleNotFound(comment)
        } else {
            CodeforcesException.CodeforcesUnavailable(comment.ifEmpty { "Codeforces FAILED" })
        }
    }
}
