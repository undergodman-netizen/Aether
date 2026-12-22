package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "pdfs",
    indices = [
        Index(value = ["uri"], unique = true, name = "index_pdfs_uri"),
        Index(value = ["subject"], name = "index_pdfs_subject")
    ]
)
data class PdfEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val uri: String,
    val title: String,
    val subject: String = "Other",
    val timestampAdded: Long = System.currentTimeMillis(),
    val lastPageIndex: Int = 0,
    val lastScrollOffsetFraction: Float = 0f,
    val lastOpenedAt: Long = 0L,
    val isPinned: Boolean = false
)
