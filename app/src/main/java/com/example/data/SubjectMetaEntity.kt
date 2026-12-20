package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "subject_meta")
data class SubjectMetaEntity(
    @PrimaryKey val subject: String,
    val isWeakSubject: Boolean = false
)
