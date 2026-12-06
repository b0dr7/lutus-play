package app.lutusplay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.lutusplay.AppGraph
import app.lutusplay.data.model.HomeRow
import app.lutusplay.data.model.MetaPreview
import app.lutusplay.ui.components.HorizontalShelf
import app.lutusplay.ui.components.LoadingPane
import app.lutusplay.ui.components.MessagePane
import app.lutusplay.ui.components.Shelf
import app.lutusplay.ui.graphViewModel
import coil.compose.AsyncImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

class HomeViewModel(private val graph: AppGraph) : ViewModel() {

    data class State(
        val loading: Boolean = true,
        val rows: List<HomeRow> = emptyList(),
        val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        refresh()
        // Installing, removing or disabling an addon changes the shelves.
        viewModelScope.launch {
            graph.addonStore.addons.drop(1).collect { refresh() }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            val rows = runCatching { graph.catalog.homeRows() }
            _state.value = rows.fold(
                onSuccess = { State(loading = false, rows = it) },
                onFailure = { State(loading = false, error = it.message ?: "Could not reach your addons") },
            )
        }
    }
}

@Composable
fun HomeScreen(
    graph: AppGraph,
    isTablet: Boolean,
    onOpen: (MetaPreview) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val viewModel = graphViewModel(graph, "home") { HomeViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val cardWidth: Dp = if (isTablet) 168.dp else 132.dp

    Column(modifier = Modifier.fillMaxSize()) {
        HomeTopBar(onRefresh = viewModel::refresh, onSettings = onOpenSettings)
        when {
            state.loading && state.rows.isEmpty() -> LoadingPane()
            state.rows.isEmpty() -> MessagePane(
                title = if (state.error != null) "Could not load your addons" else "Nothing to watch yet",
                message = state.error
                    ?: "Install a Stremio or Nuvio addon manifest to fill this screen. Everything is stored on this device.",
                actionLabel = "Manage addons",
                onAction = onOpenSettings,
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp),
            ) {
                val hero = state.rows.firstOrNull()?.items?.firstOrNull()
                if (hero != null) {
                    item(key = "hero") {
                        HeroHeader(hero = hero, isTablet = isTablet, onClick = { onOpen(hero) })
                    }
                }
                items(state.rows, key = { it.key }) { row ->
                    Column {
                        Spacer(Modifier.height(22.dp))
                        Shelf(title = row.title, subtitle = row.addonName) {
                            HorizontalShelf(items = row.items, cardWidth = cardWidth, onOpen = onOpen)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTopBar(onRefresh: () -> Unit, onSettings: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "LUTUS PLAY",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Black,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onRefresh) {
            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Rounded.Settings, contentDescription = "Settings")
        }
    }
}

@Composable
private fun HeroHeader(hero: MetaPreview, isTablet: Boolean, onClick: () -> Unit) {
    val height = if (isTablet) 340.dp else 230.dp
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(height)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = hero.background ?: hero.landscapePoster ?: hero.poster,
            contentDescription = hero.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.35f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.85f),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(20.dp),
        ) {
            Text(
                text = hero.name,
                style = if (isTablet) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val caption = listOfNotNull(hero.year, hero.genres.firstOrNull()).joinToString(" · ")
            if (caption.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f),
                )
            }
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable(onClick = onClick),
            ) {
                Text(
                    text = "Watch now",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                )
            }
        }
    }
}
