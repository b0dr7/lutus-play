package app.lutusplay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.lutusplay.AppGraph
import app.lutusplay.data.addon.InstalledAddon
import app.lutusplay.ui.graphViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AddonsViewModel(private val graph: AppGraph) : ViewModel() {

    data class State(
        val addons: List<InstalledAddon> = emptyList(),
        val url: String = "",
        val busy: Boolean = false,
        val message: String? = null,
        val error: Boolean = false,
    )

    private val _state = MutableStateFlow(State(url = graph.pendingAddonUrl.orEmpty()))
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            graph.addonStore.addons.collect { addons ->
                _state.update { it.copy(addons = addons) }
            }
        }
    }

    fun onUrlChange(url: String) = _state.update { it.copy(url = url, error = false, message = null) }

    fun install() {
        val url = _state.value.url.trim()
        if (url.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, message = null, error = false) }
            runCatching {
                val manifest = graph.addonClient.fetchManifest(url)
                graph.addonStore.install(url, manifest)
                manifest
            }.onSuccess { manifest ->
                graph.pendingAddonUrl = null
                _state.update {
                    it.copy(
                        busy = false,
                        url = "",
                        message = "Installed ${manifest.name}",
                        error = false,
                    )
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        busy = false,
                        message = error.message ?: "Could not read that manifest",
                        error = true,
                    )
                }
            }
        }
    }

    fun remove(addon: InstalledAddon) = viewModelScope.launch {
        graph.addonStore.remove(addon.url)
    }

    fun setEnabled(addon: InstalledAddon, enabled: Boolean) = viewModelScope.launch {
        graph.addonStore.setEnabled(addon.url, enabled)
    }
}

@Composable
fun AddonsScreen(graph: AppGraph, onBack: () -> Unit) {
    val viewModel = graphViewModel(graph, "addons") { AddonsViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text("Addons", style = MaterialTheme.typography.titleLarge)
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = state.url,
                    onValueChange = viewModel::onUrlChange,
                    singleLine = true,
                    label = { Text("Manifest URL") },
                    placeholder = { Text("https://addon.example.com/manifest.json") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { viewModel.install() }),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                Button(onClick = viewModel::install, enabled = !state.busy) {
                    if (state.busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.height(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text("Install")
                    }
                }
            }
            state.message?.let { message ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (state.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        if (state.addons.isEmpty()) {
            Text(
                text = "No addons installed. Paste a Stremio/Nuvio manifest URL, or open a stremio:// / nuvio:// install link while Lutus Play is installed.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(state.addons, key = { it.url }) { addon ->
                    AddonRow(
                        addon = addon,
                        onToggle = { enabled -> viewModel.setEnabled(addon, enabled) },
                        onDelete = { viewModel.remove(addon) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AddonRow(
    addon: InstalledAddon,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(addon.manifest.name, style = MaterialTheme.typography.titleSmall)
            Text(
                text = buildString {
                    append(addon.manifest.version.ifBlank { "1.0" })
                    append(" · ")
                    append(addon.manifest.catalogs.size)
                    append(" catalogs · ")
                    append(addon.manifest.resourceNames.joinToString("/"))
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = addon.url,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(checked = addon.enabled, onCheckedChange = onToggle)
        IconButton(onClick = onDelete) {
            Icon(Icons.Rounded.Delete, contentDescription = "Remove")
        }
    }
}
