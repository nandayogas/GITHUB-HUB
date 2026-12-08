package com.githubhub.app.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.githubhub.app.data.ChangedFile
import com.githubhub.app.data.CommitDetail
import com.githubhub.app.data.CommitItem
import com.githubhub.app.ui.theme.OnSurface
import com.githubhub.app.ui.theme.OnSurfaceMuted
import com.githubhub.app.ui.theme.Pink
import com.githubhub.app.ui.theme.Surface
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SuccessGreen = Color(0xFF3FB950)

private val commitDateFormat: DateTimeFormatter = DateTimeFormatter
    .ofPattern("d MMM yyyy, HH:mm", Locale.Builder().setLanguage("id").setRegion("ID").build())
    .withZone(ZoneId.systemDefault())

internal fun formatCommitDate(iso: String): String =
    try {
        commitDateFormat.format(Instant.parse(iso))
    } catch (e: Exception) {
        iso.take(10)
    }

@Composable
fun CommitsTab(
    state: CommitsUiState,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Commit di ${state.branch.orEmpty()}",
                style = MaterialTheme.typography.labelLarge,
                color = OnSurfaceMuted,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onRefresh, enabled = !state.loading) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh commit", tint = Pink)
            }
        }
        if (state.loading) {
            CircularProgressIndicator(color = Pink, modifier = Modifier.height(24.dp))
        }
        state.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp))
        }
        if (!state.loading && state.commits.isEmpty() && state.error == null) {
            Text("Belum ada commit di branch ini.", color = OnSurfaceMuted, modifier = Modifier.padding(top = 8.dp))
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.commits, key = { it.sha }) { commit ->
                CommitRow(commit = commit, onClick = { onOpen(commit.sha) })
            }
            if (state.hasMore) {
                item {
                    OutlinedButton(
                        onClick = onLoadMore,
                        enabled = !state.loadingMore,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text(if (state.loadingMore) "Memuat..." else "Muat lebih banyak")
                    }
                }
            }
        }
    }
}

@Composable
private fun CommitRow(commit: CommitItem, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                commit.message.lineSequence().firstOrNull().orEmpty(),
                color = OnSurface,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "${commit.authorLogin ?: commit.authorName} · ${formatCommitDate(commit.date)}",
                style = MaterialTheme.typography.labelSmall,
                color = OnSurfaceMuted,
            )
            Text(
                commit.sha.take(7),
                style = MaterialTheme.typography.labelSmall,
                color = Pink,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

@Composable
fun CommitDetailPanel(
    detail: CommitDetail?,
    loading: Boolean,
    error: String?,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = OnSurface)
            }
            Text(
                "Detail commit",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = OnSurface,
            )
        }
        if (loading) {
            CircularProgressIndicator(color = Pink)
        }
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        detail?.let { d ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Surface),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(d.item.message, color = OnSurface, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    InfoLine("Author", d.item.authorLogin ?: d.item.authorName)
                    InfoLine("Tanggal", formatCommitDate(d.item.date))
                    InfoLine("Hash", d.item.sha)
                }
            }

            val adds = d.files.sumOf { it.additions }
            val dels = d.files.sumOf { it.deletions }
            Text(
                "${d.files.size} file berubah  (+$adds / -$dels)",
                style = MaterialTheme.typography.labelLarge,
                color = OnSurfaceMuted,
            )
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(d.files, key = { it.filename }) { file ->
                    FileChangeRow(file)
                }
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row {
        Text(
            "$label: ",
            style = MaterialTheme.typography.bodySmall,
            color = OnSurfaceMuted,
        )
        Text(value, style = MaterialTheme.typography.bodySmall, color = OnSurface)
    }
}

@Composable
private fun FileChangeRow(file: ChangedFile) {
    val statusColor = when (file.status) {
        "added" -> SuccessGreen
        "removed" -> MaterialTheme.colorScheme.error
        else -> Pink
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(file.filename, color = OnSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(file.status, style = MaterialTheme.typography.labelSmall, color = statusColor)
            }
            Text(
                "+${file.additions} -${file.deletions}",
                style = MaterialTheme.typography.labelSmall,
                color = OnSurfaceMuted,
            )
        }
    }
}

@Composable
fun BranchesTab(
    branches: List<String>,
    active: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            "Pilih branch yang dipakai di tab Files dan Commits.",
            style = MaterialTheme.typography.labelSmall,
            color = OnSurfaceMuted,
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(branches, key = { it }) { branch ->
                Card(
                    onClick = { onSelect(branch) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Surface),
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            branch,
                            color = OnSurface,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        if (branch == active) {
                            Text("Aktif", color = Pink, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}
