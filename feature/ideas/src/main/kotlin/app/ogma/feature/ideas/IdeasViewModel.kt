package app.ogma.feature.ideas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.ogma.core.data.ApplicationScope
import app.ogma.core.data.IdeaRepository
import app.ogma.core.model.IdeaSummary
import app.ogma.core.model.Note
import app.ogma.core.model.SearchHit
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface IdeasUiState {
    data object Loading : IdeasUiState
    /** [hits] is null unless something is being searched for. */
    data class Loaded(val rows: List<IdeaSummary>, val hits: List<SearchHit>? = null) : IdeasUiState
}

@HiltViewModel
class IdeasViewModel @Inject constructor(
    private val repository: IdeaRepository,
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    private val query = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class)
    private val hits = query.flatMapLatest { if (it.isBlank()) flowOf(null) else repository.search(it) }

    val state: StateFlow<IdeasUiState> = combine(repository.observeSummaries(), hits, IdeasUiState::Loaded)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), IdeasUiState.Loading)

    fun search(text: String) { query.value = text }

    fun create(onCreated: (Long) -> Unit) {
        viewModelScope.launch { onCreated(repository.createIdea()) }
    }

    /** A null [id] is the Inbox, which can also go without a color. */
    fun setColor(id: Long?, index: Int?) {
        appScope.launch { if (id == null) repository.setInboxColor(index) else if (index != null) repository.setColor(id, index) }
    }
    fun setPinned(id: Long, pinned: Boolean) { appScope.launch { repository.setPinned(id, pinned) } }

    /** Everything noted under an idea, or in the Inbox when [id] is null. */
    fun notes(id: Long?, onRead: (List<Note>) -> Unit) {
        viewModelScope.launch { onRead(repository.observeNotes(id).first()) }
    }

    fun delete(id: Long, onDeleted: (Undoable) -> Unit) {
        viewModelScope.launch {
            val deleted = repository.deleteIdea(id) ?: return@launch
            onDeleted(Undoable(undo = { appScope.launch { repository.restore(deleted) } }))
        }
    }
}
