package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RambleNoteDao {
    @Query("SELECT * FROM ramble_notes ORDER BY isPinned DESC, createdAt DESC")
    fun observeAllNotes(): Flow<List<RambleNoteEntity>>

    @Query("SELECT * FROM ramble_notes ORDER BY isPinned DESC, createdAt DESC")
    suspend fun getAllNotesOnce(): List<RambleNoteEntity>

    @Query("SELECT * FROM ramble_notes WHERE isArchived = 0 AND deletedAt IS NULL ORDER BY isPinned DESC, createdAt DESC")
    suspend fun getActiveNotesOnce(): List<RambleNoteEntity>

    @Query("SELECT * FROM ramble_notes WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    suspend fun getTrashedNotesOnce(): List<RambleNoteEntity>

    @Query("SELECT * FROM ramble_notes WHERE audioFilePath IS NOT NULL AND audioFilePath != ''")
    suspend fun getNotesWithAudioOnce(): List<RambleNoteEntity>

    @Query("SELECT * FROM ramble_notes WHERE id = :id LIMIT 1")
    suspend fun getNoteById(id: Long): RambleNoteEntity?

    @Query("SELECT * FROM ramble_notes WHERE statusKey = :statusKey ORDER BY createdAt ASC")
    suspend fun getNotesByStatus(statusKey: String): List<RambleNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: RambleNoteEntity): Long

    @Update
    suspend fun update(note: RambleNoteEntity)

    @Query("UPDATE ramble_notes SET isPinned = :pinned, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE ramble_notes SET isArchived = :archived, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE ramble_notes SET deletedAt = :deletedAt, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setDeletedAt(id: Long, deletedAt: Long?, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE ramble_notes SET audioFilePath = NULL, audioSizeBytes = 0, updatedAt = :updatedAt WHERE id = :id")
    suspend fun clearAudioForNote(id: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE ramble_notes SET notebookId = :notebookId, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setNotebook(id: Long, notebookId: String?, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE ramble_notes SET notebookId = NULL, updatedAt = :updatedAt WHERE notebookId = :notebookId")
    suspend fun clearNotebookId(notebookId: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM ramble_notes WHERE id = :id")
    suspend fun deleteById(id: Long)
}
