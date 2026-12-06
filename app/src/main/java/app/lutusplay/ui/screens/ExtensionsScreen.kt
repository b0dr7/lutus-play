package app.lutusplay.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.lutusplay.AppGraph
import app.lutusplay.data.extensions.InstalledExtension
import app.lutusplay.ui.graphViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ExtensionsViewModel(private val graph: AppGraph) : ViewModel() {

    data class State(
        val extensions: List<InstalledExtension> = emptyList(),
        val busy: Boolean = false,
        val message: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            graph.extensionStore.extensions.collect { extensions ->
                _state.update { it.copy(extensions = extensions) }
            }
        }
    }

    fun install(uri: Uri, name: String?) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, message = null) }
            runCatching { graph.cloudStream.install(uri, name) }
                .onSuccess { extension ->
                    _state.update {
                        it.copy(busy = false, message = "${extension.name}: ${extension.status.ifBlank { "installed" }}")
                    }
                }
                .onFailure { error ->
                    _state.update { it.copy(busy = false, message = error.message ?: "Could not load that extension") }
                }
        }
    }

    fun setEnabled(extension: InstalledExtension, enabled: Boolean) = viewModelScope.launch {
        graph.extensionStore.setEnabled(extension.id, enabled)
    }

    fun remove(extension: InstalledExtension) = viewModelScope.launch {
        graph.extensionStore.remove(extension.id)
    }
}

@Composable
fun ExtensionsScreen(graph: AppGraph, onBack: () -> Unit) {
    val viewModel = graphViewModel(graph, "extensions") { ExtensionsViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.install(uri, null)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text("Extensions", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Button(
                onClick = { picker.launch(arrayOf("*/*")) },
                enabled = !state.busy,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.height(0.dp))
                Text(" .cs3")
            }
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                text = "Lutus Play runs CloudStream .cs3 files through a compatibility layer that covers the common provider API (MainAPI, app, ExtractorLink, jsoup). Extensions that need deeper CloudStream internals will not load; their error is shown on the row.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.message?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(12.dp))
        }

        if (state.extensions.isEmpty()) {
            Text(
                text = "No extensions installed. Pick a .cs3 file exported from CloudStream's extension store.",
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
                items(state.extensions, key = { it.id }) { extension ->
                    ExtensionRow(
                        extension = extension,
                        onToggle = { enabled -> viewModel.setEnabled(extension, enabled) },
                        onDelete = { viewModel.remove(extension) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtensionRow(
    extension: InstalledExtension,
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
            Text(extension.name, style = MaterialTheme.typography.titleSmall)
            Text(
                text = extension.status.ifBlank { "Provider loaded" },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(checked = extension.enabled, onCheckedChange = onToggle)
        IconButton(onClick = onDelete) {
            Icon(Icons.Rounded.Delete, contentDescription = "Remove")
        }
    }
}
