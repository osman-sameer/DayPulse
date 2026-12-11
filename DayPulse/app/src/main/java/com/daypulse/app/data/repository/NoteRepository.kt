package com.daypulse.app.data.repository

import com.daypulse.app.data.local.NoteDao
import com.daypulse.app.data.local.NoteEntity
import kotlinx.coroutines.flow.Flow

class NoteRepository(
    private val noteDao: NoteDao
) {
    fun observeAllNotes(): Flow<List<NoteEntity>> = noteDao.observeAllNotes()

    suspend fun getNoteById(noteId: Long): NoteEntity? = noteDao.getNoteById(noteId)

    suspend fun saveNote(
        existingId: Long = 0L,
        title: String,
        contentText: String,
        spansJson: String,
        label: String,
        accentColorIndex: Int,
        isPinned: Boolean,
        createdAtEpochMs: Long? = null
    ): Long {
        val now = System.currentTimeMillis()
        val cleanContent = contentText.trimEnd()
        val cleanTitle = title.trim().ifEmpty {
            cleanContent.lineSequence()
                .map { it.trim().removePrefix("• ").removePrefix("☐ ").removePrefix("☑ ").removePrefix("┃ ") }
                .firstOrNull { it.isNotBlank() }
                ?.take(48)
                ?: "Untitled Note"
        }
        val cleanLabel = label.trim().ifEmpty { "General" }
        val existingCreated = createdAtEpochMs
            ?: if (existingId > 0L) noteDao.getNoteById(existingId)?.createdAtEpochMs ?: now else now

        val entity = NoteEntity(
            id = existingId,
            title = cleanTitle,
            contentText = contentText,
            spansJson = spansJson,
            label = cleanLabel,
            accentColorIndex = accentColorIndex,
            isPinned = isPinned,
            createdAtEpochMs = existingCreated,
            updatedAtEpochMs = now
        )
        val resultId = noteDao.upsertNote(entity)
        return if (existingId > 0L) existingId else resultId
    }

    suspend fun deleteNote(noteId: Long) {
        noteDao.deleteNote(noteId)
    }

    suspend fun togglePin(noteId: Long, pinned: Boolean) {
        noteDao.setPinned(noteId, pinned)
    }
}
