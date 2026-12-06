package app.lutusplay.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import app.lutusplay.AppGraph

/** Minimal ViewModel factory: the graph is passed in explicitly, no DI framework. */
@Composable
inline fun <reified T : ViewModel> graphViewModel(
    graph: AppGraph,
    key: String,
    crossinline build: (AppGraph) -> T,
): T {
    val factory = remember(graph, key) {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = build(graph) as VM
        }
    }
    return viewModel(key = key, factory = factory)
}
