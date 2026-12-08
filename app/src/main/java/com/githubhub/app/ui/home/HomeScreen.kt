package com.githubhub.app.ui.home

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.githubhub.app.data.GitHubUser
import com.githubhub.app.data.Repo
import com.githubhub.app.ui.repos.CreateRepoDialog
import com.githubhub.app.ui.repos.VisibilityBadge
import com.githubhub.app.ui.theme.OnSurface
import com.githubhub.app.ui.theme.OnSurfaceMuted
import com.githubhub.app.ui.theme.Pink
import com.githubhub.app.ui.theme.Surface
import java.time.Duration
import java.time.Instant

@Composable
fun HomeScreen(
    onOpenRepos: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenRepo: (Repo) -> Unit = {},
    viewModel: HomeViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        state.user?.let { user ->
            item {
                ProfileCard(
                    user = user,
                    repoCount = state.repos.size,
                    commitCount = state.commitCount,
                    onClick = onOpenProfile,
                )
            }
        }

        if (state.loading) {
            item {
                CircularProgressIndicator(color = Pink, modifier = Modifier.padding(vertical = 8.dp))
            }
        }

        item {
            Button(
                onClick = viewModel::openCreate,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Pink, contentColor = Color.Black),
            ) {
                Text("+ New Repository", fontWeight = FontWeight.SemiBold)
            }
        }

        state.error?.let { message ->
            item {
                Text(message, color = MaterialTheme.colorScheme.error)
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "My Repositories",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = OnSurface,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onOpenRepos) {
                    Text("See All", color = Pink)
                    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Pink)
                }
            }
        }

        if (!state.loading && state.repos.isEmpty() && state.error == null) {
            item { Text("Belum ada repository.", color = OnSurfaceMuted) }
        }
        items(state.repos.take(5), key = { it.fullName }) { repo ->
            RepoRow(repo = repo, onClick = { onOpenRepo(repo) })
        }
    }

    if (state.showCreate) {
        CreateRepoDialog(
            creating = state.creating,
            error = state.createError,
            onDismiss = viewModel::closeCreate,
            onCreate = viewModel::createRepo,
        )
    }
}

@Composable
private fun ProfileCard(user: GitHubUser, repoCount: Int, commitCount: Int?, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = user.avatarUrl,
                    contentDescription = "Avatar ${user.login}",
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape),
                )
                Spacer(Modifier.size(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user.name ?: user.login,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = OnSurface,
                    )
                    Text("@${user.login}", color = OnSurfaceMuted)
                }
                Icon(Icons.Filled.ChevronRight, contentDescription = "Buka profil", tint = OnSurfaceMuted)
            }
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                StatItem("Repositories", repoCount.toString(), Modifier.weight(1f))
                StatItem("Commits", commitCount?.toString() ?: "–", Modifier.weight(1f))
                StatItem("Followers", user.followers.toString(), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StatItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Pink)
        Text(label, style = MaterialTheme.typography.labelSmall, color = OnSurfaceMuted)
    }
}

@Composable
private fun RepoRow(repo: Repo, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Inisial nama repo sebagai ikon, tanpa gambar palsu.
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Pink.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = repo.name.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Pink,
                )
            }
            Spacer(Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = repo.name,
                    fontWeight = FontWeight.SemiBold,
                    color = OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = repo.description?.takeIf { it.isNotBlank() } ?: "Tidak ada deskripsi",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Diperbarui ${relativeTime(repo.updatedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = OnSurfaceMuted,
                )
            }
            Spacer(Modifier.size(8.dp))
            VisibilityBadge(isPrivate = repo.isPrivate)
        }
    }
}

private fun relativeTime(iso: String): String =
    try {
        val d = Duration.between(Instant.parse(iso), Instant.now())
        when {
            d.toMinutes() < 1 -> "baru saja"
            d.toHours() < 1 -> "${d.toMinutes()} menit lalu"
            d.toDays() < 1 -> "${d.toHours()} jam lalu"
            else -> "${d.toDays()} hari lalu"
        }
    } catch (e: Exception) {
        iso.take(10)
    }
