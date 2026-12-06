package app.lutusplay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import app.lutusplay.AppGraph

@Composable
fun SettingsScreen(
    graph: AppGraph,
    isTablet: Boolean,
    onOpenAddons: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenSimkl: () -> Unit,
) {
    val addonCount = remember { mutableStateOf(0) }
    val extensionCount = remember { mutableStateOf(0) }
    val simklLinked = remember { mutableStateOf(false) }

    LaunchedEffect(graph) {
        addonCount.value = graph.addonStore.snapshot().size
        extensionCount.value = graph.extensionStore.snapshot().size
        simklLinked.value = graph.simklSession.currentToken() != null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(16.dp))

        SettingsGroup(title = "Content") {
            SettingsRow(
                icon = Icons.Rounded.Extension,
                title = "Addons",
                subtitle = "${addonCount.value} installed · Stremio & Nuvio manifests",
                onClick = onOpenAddons,
            )
            SettingsRow(
                icon = Icons.Rounded.Tune,
                title = "CloudStream extensions",
                subtitle = "${extensionCount.value} installed · .cs3 files",
                onClick = onOpenExtensions,
            )
        }

        Spacer(Modifier.height(16.dp))

        SettingsGroup(title = "Tracking") {
            SettingsRow(
                icon = Icons.Rounded.Insights,
                title = "Simkl",
                subtitle = if (simklLinked.value) "Connected · scrobbling enabled" else "Not connected",
                onClick = onOpenSimkl,
            )
        }

        Spacer(Modifier.height(16.dp))

        SettingsGroup(title = "About") {
            SettingsRow(
                icon = Icons.Rounded.Info,
                title = "Lutus Play 1.0.0",
                subtitle = "Local-first media hub. No accounts, no telemetry, no bundled content.",
                onClick = null,
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            text = "Lutus Play plays only what your addons return. You are responsible for the addons and extensions you install.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp)),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.size(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onClick != null) {
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
