package com.githubhub.app.ui.home

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.githubhub.app.data.ActivityItem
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
    onOpenUpload: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    viewModel: HomeViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "GitHub Hub",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = OnSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = viewModel::load, enabled = !state.loading) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = Pink)
                }
            }
        }

        state.user?.let { user ->
            item {
                ProfileCard(
                    user = user,
                    repoCount = state.repos.size,
                    commitCount = state.commitCount,
                    onOpenProfile = onOpenProfile,
                    onOpenBrowser = {
                        user.htmlUrl?.let { url ->
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    },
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

        item {
            OutlinedButton(
                onClick = onOpenUpload,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("Upload Project", fontWeight = FontWeight.SemiBold)
            }
        }

        state.error?.let { message ->
            item {
                Text(message, color = MaterialTheme.colorScheme.error)
            }
        }

        item { SectionTitle("Repository terbaru") }
        if (!state.loading && state.repos.isEmpty() && state.error == null) {
            item { Text("Belum ada repository.", color = OnSurfaceMuted) }
        }
        items(state.repos.take(5), key = { it.fullName }) { repo ->
            RecentRepoRow(repo)
        }

        item { SectionTitle("Aktivitas terbaru") }
        if (!state.loading && state.activity.isEmpty() && state.error == null) {
            item { Text("Belum ada aktivitas.", color = OnSurfaceMuted) }
        }
        items(state.activity) { activity ->
            ActivityRow(activity)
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
private fun ProfileCard(
    user: GitHubUser,
    repoCount: Int,
    commitCount: Int?,
    onOpenBrowser: () -> Unit,
    onOpenProfile: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = user.avatarUrl,
                    contentDescription = "Avatar ${user.login}",
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape),
                )
                Spacer(Modifier.size(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user.name ?: user.login,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = OnSurface,
                    )
                    Text("@${user.login}", color = OnSurfaceMuted)
                }
            }
            user.bio?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = OnSurface)
            }
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                StatItem("Repository", repoCount.toString(), Modifier.weight(1f))
                StatItem("Commit", commitCount?.toString() ?: "–", Modifier.weight(1f))
                StatItem("Followers", user.followers.toString(), Modifier.weight(1f))
                StatItem("Following", user.following.toString(), Modifier.weight(1f))
            }
            if (user.htmlUrl != null) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onOpenProfile,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Pink, contentColor = Color.Black),
                ) { Text("Profil lengkap") }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenBrowser,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                ) { Text("Buka profil GitHub") }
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
private fun SectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = OnSurface,
    )
}

@Composable
private fun RecentRepoRow(repo: Repo) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(repo.name, fontWeight = FontWeight.SemiBold, color = OnSurface)
                Text(
                    text = "Diperbarui ${relativeTime(repo.updatedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = OnSurfaceMuted,
                )
            }
            VisibilityBadge(isPrivate = repo.isPrivate)
        }
    }
}

@Composable
private fun ActivityRow(activity: ActivityItem) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(activity.title, color = OnSurface, fontWeight = FontWeight.Medium)
            activity.subtitle?.let {
                Text(it, color = OnSurfaceMuted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp))
            }
            Text(
                text = relativeTime(activity.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = OnSurfaceMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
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
