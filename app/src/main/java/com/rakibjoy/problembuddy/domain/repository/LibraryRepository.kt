package com.rakibjoy.problembuddy.domain.repository

import com.rakibjoy.problembuddy.domain.model.Problem
import com.rakibjoy.problembuddy.domain.model.PracticeEntry
import kotlinx.coroutines.flow.Flow

interface LibraryRepository {
    suspend fun syncMentor(handle: String, problems: List<Problem>)
    suspend fun remove(handle: String)
    suspend fun problems(): List<Problem>
    fun changes(): Flow<Int>
    fun contributions(): Flow<Map<String, Int>>
    fun entries(): Flow<List<PracticeEntry>>
    suspend fun save(entry: PracticeEntry)
    suspend fun reset()
}
