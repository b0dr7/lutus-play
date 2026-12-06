package app.lutusplay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.lutusplay.AppGraph
import app.lutusplay.ui.graphViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SimklViewModel(private val graph: AppGraph) : ViewModel() {

    data class State(
        val configured: Boolean = false,
        val connected: Boolean = false,
        val tracking: Boolean = true,
        val pin: String? = null,
        val verificationUrl: String? = null,
        val busy: Boolean = false,
        val message: String? = null,
    )

    private val _state = MutableStateFlow(State(configured = graph.simkl.isConfigured))
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val token = graph.simklSession.currentToken()
            _state.update {
                it.copy(
                    connected = token != null,
                    tracking = graph.simklSession.isTrackingEnabled(),
                )
            }
        }
    }

    fun connect() {
        viewModelScope.launch {
            if (!graph.simkl.isConfigured) {
                _state.update {
                    it.copy(message = "Set SIMKL_CLIENT_ID before building to use Simkl.")
                }
                return@launch
            }
            _state.update { it.copy(busy = true, message = null) }
            runCatching { graph.simkl.requestPin() }
                .onSuccess { pin ->
                    val code = pin.userCode
                    if (code.isNullOrBlank()) {
                        _state.update { it.copy(busy = false, message = pin.message ?: "Simkl did not return a code") }
                        return@onSuccess
                    }
                    _state.update {
                        it.copy(
                            busy = false,
                            pin = code,
                            verificationUrl = graph.simkl.verificationUrl(pin),
                            message = "Enter the code at simkl.com/pin",
                        )
                    }
                    poll(code, pin.interval ?: 5)
                }
                .onFailure { error ->
                    _state.update { it.copy(busy = false, message = error.message ?: "Simkl is unreachable") }
                }
        }
    }

    private suspend fun poll(code: String, intervalSeconds: Int) {
        repeat(MAX_POLLS) {
            delay(intervalSeconds.coerceAtLeast(3) * 1000L)
            val result = runCatching { graph.simkl.pollPin(code) }.getOrNull() ?: return@repeat
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                graph.simklSession.saveToken(token)
                _state.update {
                    it.copy(connected = true, pin = null, message = "Simkl linked")
                }
                return
            }
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            graph.simklSession.clear()
            _state.update { it.copy(connected = false, pin = null, message = "Disconnected") }
        }
    }

    fun setTracking(enabled: Boolean) {
        viewModelScope.launch {
            graph.simklSession.setTrackingEnabled(enabled)
            _state.update { it.copy(tracking = enabled) }
        }
    }

    private companion object {
        const val MAX_POLLS = 180
    }
}

@Composable
fun SimklScreen(graph: AppGraph, onBack: () -> Unit) {
    val viewModel = graphViewModel(graph, "simkl") { SimklViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text("Simkl", style = MaterialTheme.typography.titleLarge)
        }

        Column(modifier = Modifier.padding(16.dp)) {
            if (!state.configured) {
                Text(
                    text = "No Simkl client id",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Simkl needs an application client_id. Create one at simkl.com/developers, then build with -Plutusplay.simklClientId=… or the SIMKL_CLIENT_ID repository secret. Nothing else is required: the PIN flow needs no redirect URI.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else when {
                state.connected -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Connected", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Simkl receives a scrobble start on play and a stop with progress on exit.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = state.tracking, onCheckedChange = viewModel::setTracking)
                    }
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(onClick = viewModel::disconnect) { Text("Disconnect") }
                }

                state.pin != null -> {
                    Text("Enter this code", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = state.pin.orEmpty(),
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "at ${state.verificationUrl ?: "simkl.com/pin"}. Lutus Play is waiting for you to approve it.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = viewModel::connect) { Text("Restart") }
                }

                else -> {
                    Text(
                        text = "Track everything you watch. Simkl keeps your history, watchlist and playback progress across devices.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = viewModel::connect, enabled = !state.busy) {
                        Text(if (state.busy) "Connecting…" else "Connect Simkl")
                    }
                }
            }

            state.message?.let {
                Spacer(Modifier.height(16.dp))
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
