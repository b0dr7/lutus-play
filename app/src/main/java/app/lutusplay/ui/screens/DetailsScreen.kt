package app.lutusplay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.lutusplay.AppGraph
import app.lutusplay.data.model.Episode
import app.lutusplay.data.model.MetaItem
import app.lutusplay.data.model.PlaybackTarget
import app.lutusplay.data.model.StreamBundle
import app.lutusplay.data.model.StreamItem
import app.lutusplay.data.model.Subtitle
import app.lutusplay.data.extensions.CloudstreamProvider
import app.lutusplay.data.playback.PlaybackHandoff
import app.lutusplay.data.playback.PlaybackRequest
import app.lutusplay.data.simkl.SimklIds
import app.lutusplay.ui.components.MessagePane
import app.lutusplay.ui.components.TagChip
import app.lutusplay.ui.graphViewModel
import coil.compose.AsyncImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class DetailsViewModel(
    private val graph: AppGraph,
    private val type: String,
    private val id: String,
) : ViewModel() {

    data class State(
        val loading: Boolean = true,
        val meta: MetaItem? = null,
        val sourceName: String? = null,
        val streams: List<StreamBundle> = emptyList(),
        val subtitles: List<Subtitle> = emptyList(),
        val activeVideoId: String = "",
        val selectedSeason: Int? = null,
        val selectedEpisode: Episode? = null,
        val loadingStreams: Boolean = false,
        val watchlisted: Boolean = false,
        val message: String? = null,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(State(activeVideoId = id))
    val state: StateFlow<State> = _state.asStateFlow()

    private var extensionProvider: CloudstreamProvider? = null

    init {
        loadMeta()
    }

    private fun loadMeta() {
        viewModelScope.launch {
            val found = runCatching { graph.catalog.meta(type, id) }.getOrNull()
            if (found != null) {
                applyMeta(found.first.manifest.name, found.second, null)
                return@launch
            }
            val providers = runCatching { graph.cloudStream.providers() }.getOrDefault(emptyList())
            for (provider in providers) {
                val meta = runCatching { provider.load(id) }.getOrNull()
                if (meta != null) {
                    extensionProvider = provider
                    applyMeta(provider.name, meta, provider)
                    return@launch
                }
            }
            _state.update {
                it.copy(
                    loading = false,
                    error = "No addon or extension returned metadata for $id. Install a metadata addon to open this title.",
                )
            }
        }
    }

    private suspend fun applyMeta(source: String, meta: MetaItem, provider: CloudstreamProvider?) {
        val season = meta.videos.map { it.season }.distinct().minOrNull()
        _state.update {
            it.copy(
                loading = false,
                meta = meta,
                sourceName = source,
                selectedSeason = season,
            )
        }
        val firstEpisode = meta.videos
            .filter { it.season == season }
            .minByOrNull { it.episode }
        loadStreams(firstEpisode?.id ?: id, firstEpisode)
    }

    private fun loadStreams(videoId: String, episode: Episode?) {
        viewModelScope.launch {
            _state.update { it.copy(loadingStreams = true, streams = emptyList(), selectedEpisode = episode) }
            val bundles = runCatching { graph.catalog.streams(type, videoId) }.getOrDefault(emptyList())
            val extensionStreams = extensionProvider?.let { provider ->
                runCatching { provider.links(videoId) }.getOrDefault(emptyList())
            }.orEmpty()
            val all = if (extensionStreams.isEmpty()) {
                bundles
            } else {
                bundles + StreamBundle(extensionProvider?.name ?: "Extension", extensionStreams)
            }
            val subtitles = runCatching { graph.catalog.subtitles(type, videoId) }.getOrDefault(emptyList())
            _state.update {
                it.copy(
                    loadingStreams = false,
                    streams = all,
                    subtitles = subtitles,
                    activeVideoId = videoId,
                )
            }
        }
    }

    fun selectSeason(season: Int) {
        _state.update { it.copy(selectedSeason = season) }
    }

    fun selectEpisode(episode: Episode) {
        loadStreams(episode.id, episode)
    }

    /** Fills the player handoff; the caller then navigates to the player route. */
    fun preparePlayback(stream: StreamItem, sourceName: String) {
        val url = stream.playableUrl ?: return
        val current = _state.value
        val meta = current.meta ?: return
        val episode = current.selectedEpisode
        val target = PlaybackTarget(
            type = type,
            id = current.activeVideoId,
            title = meta.name,
            year = meta.year?.toIntOrNull(),
            season = episode?.season,
            episode = episode?.episode,
            episodeTitle = episode?.title,
        )
        PlaybackHandoff.current = PlaybackRequest(
            url = url,
            title = meta.name,
            subtitle = episode?.let { "S${it.season}E${it.episode} · ${it.title}" },
            poster = meta.poster,
            headers = stream.behaviorHints?.proxyHeaders?.request.orEmpty(),
            subtitles = current.subtitles + stream.subtitles,
            target = target,
        )
    }

    fun playFirst() {
        val first = _state.value.streams.firstOrNull { it.items.isNotEmpty() } ?: return
        preparePlayback(first.items.first(), first.addonName)
    }

    fun addToWatchlist() {
        viewModelScope.launch {
            val meta = _state.value.meta ?: return@launch
            val token = graph.simklSession.currentToken()
            if (token == null) {
                _state.update { it.copy(message = "Connect Simkl first (Settings → Simkl).") }
                return@launch
            }
            val imdb = id.takeIf { it.startsWith("tt") }?.substringBefore(':')
            runCatching {
                graph.simkl.addToWatchlist(
                    token = token,
                    ids = SimklIds(imdb = imdb),
                    title = meta.name,
                    year = meta.year?.toIntOrNull(),
                )
            }.onSuccess {
                _state.update { it.copy(watchlisted = true, message = "Added to your Simkl watchlist") }
            }.onFailure {
                _state.update { it.copy(message = it.message ?: "Simkl rejected the request") }
            }
        }
    }
}

@Composable
fun DetailsScreen(
    graph: AppGraph,
    isTablet: Boolean,
    type: String,
    id: String,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val viewModel = graphViewModel(graph, "details-$type-$id") {
        DetailsViewModel(it, type, id)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = state.sourceName ?: "Details",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            state.meta == null -> MessagePane(
                title = "Nothing here",
                message = state.error ?: "This title could not be loaded.",
                actionLabel = "Manage addons",
                onAction = onOpenSettings,
            )
            else -> {
                val meta = state.meta ?: return@Column
                if (isTablet) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .weight(0.42f)
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = 24.dp),
                        ) {
                            DetailsHeader(
                                meta = meta,
                                state = state,
                                onPlay = {
                                    viewModel.playFirst()
                                    if (PlaybackHandoff.current != null) onPlay()
                                },
                                onWatchlist = viewModel::addToWatchlist,
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(0.58f)
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = 24.dp),
                        ) {
                            EpisodesSection(meta = meta, state = state, onSeason = viewModel::selectSeason, onEpisode = viewModel::selectEpisode)
                            SourcesSection(
                                state = state,
                                onStream = { stream, name ->
                                    viewModel.preparePlayback(stream, name)
                                    onPlay()
                                },
                                onOpenSettings = onOpenSettings,
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 32.dp),
                    ) {
                        DetailsHeader(
                            meta = meta,
                            state = state,
                            onPlay = {
                                viewModel.playFirst()
                                if (PlaybackHandoff.current != null) onPlay()
                            },
                            onWatchlist = viewModel::addToWatchlist,
                        )
                        EpisodesSection(meta = meta, state = state, onSeason = viewModel::selectSeason, onEpisode = viewModel::selectEpisode)
                        SourcesSection(
                            state = state,
                            onStream = { stream, name ->
                                viewModel.preparePlayback(stream, name)
                                onPlay()
                            },
                            onOpenSettings = onOpenSettings,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailsHeader(
    meta: MetaItem,
    state: DetailsViewModel.State,
    onPlay: () -> Unit,
    onWatchlist: () -> Unit,
) {
    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            AsyncImage(
                model = meta.background ?: meta.landscapePoster ?: meta.poster,
                contentDescription = meta.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.4f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.9f),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(20.dp),
            ) {
                Text(
                    text = meta.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                val metaLine = listOfNotNull(
                    meta.year,
                    meta.runtime?.let { "$it min" },
                    meta.imdbRating?.let { "IMDb $it" },
                    meta.genres.firstOrNull(),
                ).joinToString(" · ")
                if (metaLine.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(metaLine, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(onClick = onPlay, enabled = state.streams.any { it.items.isNotEmpty() }) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Play")
            }
            OutlinedButton(onClick = onWatchlist) {
                Icon(Icons.Rounded.Bookmark, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (state.watchlisted) "Saved" else "Watchlist")
            }
        }

        state.message?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        meta.description?.takeIf { it.isNotBlank() }?.let { description ->
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        if (meta.genres.isNotEmpty()) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                meta.genres.take(4).forEach { genre -> TagChip(genre) }
            }
        }
    }
}

@Composable
private fun EpisodesSection(
    meta: MetaItem,
    state: DetailsViewModel.State,
    onSeason: (Int) -> Unit,
    onEpisode: (Episode) -> Unit,
) {
    if (meta.videos.isEmpty()) return
    val seasons = meta.videos.map { it.season }.distinct().sorted()
    val episodes = meta.videos.filter { it.season == state.selectedSeason }.sortedBy { it.episode }

    Column(modifier = Modifier.padding(top = 8.dp)) {
        if (seasons.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(seasons) { season ->
                    val selected = season == state.selectedSeason
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { onSeason(season) },
                    ) {
                        Text(
                            text = if (season == 0) "Specials" else "Season $season",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            episodes.forEach { episode ->
                val selected = episode.id == state.selectedEpisode?.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.surfaceVariant
                            else MaterialTheme.colorScheme.surface,
                        )
                        .clickable { onEpisode(episode) }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(96.dp)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        AsyncImage(
                            model = episode.thumbnail,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "E${episode.episode} · ${episode.title}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        episode.overview?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourcesSection(
    state: DetailsViewModel.State,
    onStream: (StreamItem, String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(modifier = Modifier.padding(top = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Sources",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (state.loadingStreams) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        if (!state.loadingStreams && state.streams.isEmpty()) {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    text = "No playable source for this title. Install a stream addon or a CloudStream extension that covers it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onOpenSettings) { Text("Manage addons") }
            }
        }

        state.streams.forEach { bundle ->
            Text(
                text = bundle.addonName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp),
            )
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                bundle.items.forEach { stream ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .clickable { onStream(stream, bundle.addonName) }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stream.name ?: bundle.addonName,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stream.displayTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
