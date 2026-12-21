package com.rakibjoy.problembuddy.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "mentor_links", primaryKeys = ["handle", "problemKey"])
data class MentorLink(val handle: String, val problemKey: String)

// A saved problem also survives removing its mentor, or a library reset.
@Entity(tableName = "practice")
data class PracticeEntity(
    @PrimaryKey val problemKey: String,
    val problemJson: String,
    val bookmarked: Boolean,
    val collection: String,
    val note: String,
    val reviewAt: Long?,
    val skipped: Boolean,
    val solved: Boolean,
    val updatedAt: Long,
)
