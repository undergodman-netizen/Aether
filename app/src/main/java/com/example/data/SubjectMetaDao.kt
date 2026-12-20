package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SubjectMetaDao {
    @Query("SELECT * FROM subject_meta")
    fun getAllSubjectMeta(): Flow<List<SubjectMetaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(meta: SubjectMetaEntity)
}
