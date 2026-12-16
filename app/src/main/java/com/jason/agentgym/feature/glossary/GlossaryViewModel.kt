package com.jason.agentgym.feature.glossary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jason.agentgym.data.beginner.BeginnerTermsRepository
import com.jason.agentgym.domain.model.BeginnerTerm
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Glossary page state (AG-BEG-02): static bundled terms + local search filter. */
sealed interface GlossaryUiState {
    data object Loading : GlossaryUiState

    data class Ready(
        val terms: List<BeginnerTerm>,
        val query: String = "",
    ) : GlossaryUiState {
        val filtered: List<BeginnerTerm>
            get() = if (query.isBlank()) {
                terms
            } else {
                terms.filter { term ->
                    term.term.contains(query, ignoreCase = true) ||
                        term.en.contains(query, ignoreCase = true) ||
                        term.definition.contains(query, ignoreCase = true)
                }
            }
    }

    data class Error(val message: String) : GlossaryUiState
}

@HiltViewModel
class GlossaryViewModel @Inject constructor(
    private val termsRepository: BeginnerTermsRepository,
) : ViewModel() {

    private val uiState = MutableStateFlow<GlossaryUiState>(GlossaryUiState.Loading)
    val state: StateFlow<GlossaryUiState> = uiState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val terms = termsRepository.terms()
                uiState.value = if (terms.isEmpty()) {
                    GlossaryUiState.Error("术语表为空或不可用")
                } else {
                    GlossaryUiState.Ready(terms)
                }
            } catch (t: Throwable) {
                uiState.value = GlossaryUiState.Error(t.message ?: "术语表加载失败")
            }
        }
    }

    fun updateQuery(query: String) {
        val current = uiState.value
        if (current is GlossaryUiState.Ready) {
            uiState.value = current.copy(query = query)
        }
    }
}
