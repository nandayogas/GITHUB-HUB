package com.githubhub.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.githubhub.app.data.AppSettings
import com.githubhub.app.ui.theme.AppTheme
import com.githubhub.app.ui.theme.OnSurface
import com.githubhub.app.ui.theme.OnSurfaceMuted
import com.githubhub.app.ui.theme.Pink
import com.githubhub.app.ui.theme.Surface

@Composable
fun SettingsScreen(onLogout: () -> Unit) {
    val context = LocalContext.current
    val notify by AppSettings.notifyUpload.collectAsState()
    val savedCommit by AppSettings.commitMessage.collectAsState()
    var draftCommit by remember(savedCommit) { mutableStateOf(savedCommit) }
    var confirmLogout by remember { mutableStateOf(false) }
    val versionName = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "-"
        } catch (e: Exception) {
            "-"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            "Pengaturan",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = OnSurface,
        )

        SettingsCard(title = "Akun") {
            Text(
                "Token login tersimpan terenkripsi di perangkat ini.",
                style = MaterialTheme.typography.bodySmall,
                color = OnSurfaceMuted,
            )
            Text(
                "Izin: repo, read:user, delete_repo.",
                style = MaterialTheme.typography.bodySmall,
                color = OnSurfaceMuted,
            )
            OutlinedButton(
                onClick = { confirmLogout = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("Keluar dari akun", color = MaterialTheme.colorScheme.error)
            }
        }

        SettingsCard(title = "Upload") {
            OutlinedTextField(
                value = draftCommit,
                onValueChange = { draftCommit = it },
                label = { Text("Pesan commit default") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    AppSettings.setCommitMessage(draftCommit)
                    draftCommit = AppSettings.commitMessage.value
                },
                enabled = draftCommit.trim() != savedCommit,
                modifier = Modifier.align(Alignment.End),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Pink, contentColor = Color.Black),
            ) {
                Text("Simpan")
            }
        }

        SettingsCard(title = "Notifikasi") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Beri tahu saat upload selesai", color = OnSurface, fontWeight = FontWeight.Medium)
                    Text(
                        "Muncul saat upload di background selesai.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OnSurfaceMuted,
                    )
                }
                Switch(
                    checked = notify,
                    onCheckedChange = { AppSettings.setNotifyUpload(it) },
                )
            }
        }

        SettingsCard(title = "Tampilan") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Mode gelap", color = OnSurface, fontWeight = FontWeight.Medium)
                    Text(
                        "Matikan untuk memakai tema terang.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OnSurfaceMuted,
                    )
                }
                Switch(
                    checked = AppTheme.isDark,
                    onCheckedChange = { AppSettings.setDarkTheme(it) },
                )
            }
        }

        SettingsCard(title = "Aplikasi") {
            InfoRow("Nama", "GitHub Hub")
            InfoRow("Versi", versionName)
            InfoRow("Kode sumber", "github.com/nandayogas/GITHUB-HUB")
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            containerColor = Surface,
            title = { Text("Keluar dari akun?") },
            text = {
                Text("Token di perangkat ini akan dihapus. Kamu perlu login ulang dengan kode dari GitHub.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmLogout = false
                        onLogout()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Keluar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text("Batal") }
            },
        )
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Pink)
            content()
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = OnSurfaceMuted)
        Text(value, color = OnSurface)
    }
}
