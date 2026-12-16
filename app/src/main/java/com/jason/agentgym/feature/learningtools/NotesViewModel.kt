package com.jason.agentgym.feature.learningtools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jason.agentgym.domain.model.NoteItem
import com.jason.agentgym.domain.repository.LearningToolsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

/** Notes list state (P5-02D §10); ordering is the repository's (updatedAt DESC, id ASC). */
data class NotesUiState(
    val items: List<NoteItem> = emptyList(),
)

/**
 * Notes page ViewModel (P5-02D §10/§11).
 *
 * Edit and delete work for BOTH current and historical notes:
 *  - saveNote reuses the P5-02B frozen semantics — an existing note (even with a
 *    deleted anchor) updates ONLY noteText + updatedAt; blank is rejected by the
 *    repository as the final guard.
 *  - deleteNote is called only after the explicit confirmation dialog.
 * The list re-emits automatically from the repository flow.
 */
@HiltViewModel
class NotesViewModel @Inject constructor(
    private val learningToolsRepository: LearningToolsRepository,
) : ViewModel() {
    val uiState: StateFlow<NotesUiState> =
        learningToolsRepository.observeNotes()
            .map { NotesUiState(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesUiState())

    private val writingBlocks = mutableSetOf<String>()

    fun saveNote(blockId: String, noteText: String, onResult: (Boolean) -> Unit) {
        write(blockId, onResult) { learningToolsRepository.saveNote(blockId, noteText) }
    }

    fun deleteNote(blockId: String, onResult: (Boolean) -> Unit = {}) {
        write(blockId, onResult) { learningToolsRepository.deleteNote(blockId); true }
    }

    private fun write(blockId: String, onResult: (Boolean) -> Unit, action: suspend () -> Boolean) {
        if (!writingBlocks.add(blockId)) { onResult(false); return }
        viewModelScope.launch {
            var success = false
            try { success = action() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* The editor reports save/delete separately. */ }
            finally { writingBlocks.remove(blockId) }
            onResult(success)
        }
    }
}
