package app.lutusplay.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lutusplay.AppGraph
import app.lutusplay.data.playback.ProgressEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch

class LibraryViewModel(private val graph: AppGraph) : ViewModel() {

    data class State(
        val entries: List<ProgressEntry> = emptyList(),
        val simklConnected: Boolean = false,
    )

    private val connected = MutableStateFlow(false)
    val state: StateFlow<State> = combine(graph.progressStore.entries, connected) { entries, isConnected ->
        State(entries = entries, simklConnected = isConnected)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), State())

    init {
        viewModelScope.launch {
            graph.simklSession.currentToken().let { connected.value = it != null }
        }
    }
}
