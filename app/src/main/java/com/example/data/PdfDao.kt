package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PdfDao {
    @Query("SELECT * FROM pdfs ORDER BY timestampAdded DESC")
    fun getAllPdfs(): Flow<List<PdfEntity>>

    @Query("SELECT * FROM pdfs WHERE subject = :subject ORDER BY timestampAdded DESC")
    fun getPdfsBySubject(subject: String): Flow<List<PdfEntity>>

    @Query("SELECT * FROM pdfs WHERE uri = :uri LIMIT 1")
    suspend fun getPdfByUri(uri: String): PdfEntity?

    @Query("SELECT * FROM pdfs WHERE uri = :uri LIMIT 1")
    fun observePdfByUri(uri: String): Flow<PdfEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPdf(pdf: PdfEntity): Long

    @Update
    suspend fun updatePdf(pdf: PdfEntity)

    @Query(
        "UPDATE pdfs SET lastPageIndex = :pageIndex, lastScrollOffsetFraction = :offsetFraction, " +
            "lastOpenedAt = :openedAt WHERE uri = :uri"
    )
    suspend fun updateReadingProgress(
        uri: String,
        pageIndex: Int,
        offsetFraction: Float,
        openedAt: Long
    )

    @Query("UPDATE pdfs SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Int, pinned: Boolean)

    @Query("DELETE FROM pdfs WHERE id = :id")
    suspend fun deletePdfById(id: Int)
}
