package app.lutusplay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.lutusplay.AppGraph
import app.lutusplay.data.model.MetaPreview
import app.lutusplay.ui.components.MessagePane
import app.lutusplay.ui.components.PosterCard
import app.lutusplay.ui.graphViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SearchViewModel(private val graph: AppGraph) : ViewModel() {

    data class State(
        val query: String = "",
        val loading: Boolean = false,
        val results: List<MetaPreview> = emptyList(),
        val searched: Boolean = false,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var job: Job? = null

    fun onQueryChange(query: String) {
        _state.value = _state.value.copy(query = query)
        job?.cancel()
        if (query.trim().length < 2) {
            _state.value = _state.value.copy(results = emptyList(), searched = false, loading = false)
            return
        }
        job = viewModelScope.launch {
            delay(300)
            search(query.trim())
        }
    }

    fun search(query: String) {
        job?.cancel()
        job = viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            val addons = runCatching { graph.catalog.search(query) }.getOrDefault(emptyList())
            // CloudStream extensions are searched too, so one query covers every source.
            val extensions = runCatching {
                graph.cloudStream.providers().flatMap { provider -> provider.search(query) }
            }.getOrDefault(emptyList())
            val merged = (addons + extensions).distinctBy { it.type to it.id }
            _state.value = State(query = query, loading = false, results = merged, searched = true)
        }
    }
}

@Composable
fun SearchScreen(
    graph: AppGraph,
    isTablet: Boolean,
    onOpen: (MetaPreview) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val viewModel = graphViewModel(graph, "search") { SearchViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::onQueryChange,
            singleLine = true,
            placeholder = { Text("Search every addon and extension") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { viewModel.search(state.query.trim()) }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Spacer(Modifier.height(4.dp))
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                state.loading -> CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 32.dp),
                )
                state.results.isNotEmpty() -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(if (isTablet) 156.dp else 112.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(state.results, key = { it.type + "/" + it.id }) { item ->
                        PosterCard(
                            item = item,
                            width = if (isTablet) 156.dp else 112.dp,
                            onClick = { onOpen(item) },
                        )
                    }
                }
                state.searched -> MessagePane(
                    title = "No matches",
                    message = "Nothing in your addons matched “${state.query}”. Try a shorter title, an IMDB id, or install another addon.",
                    actionLabel = "Manage addons",
                    onAction = onOpenSettings,
                )
                else -> MessagePane(
                    title = "Find something to watch",
                    message = "Search runs against every installed addon and CloudStream extension at once.",
                )
            }
        }
    }
}
