package com.githubhub.app.ui.explorer

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.githubhub.app.ui.theme.OnSurface
import com.githubhub.app.ui.theme.OnSurfaceMuted
import com.githubhub.app.ui.theme.Pink
import com.githubhub.app.ui.theme.Surface

@Composable
fun FileEditorScreen(
    owner: String,
    repo: String,
    branch: String,
    path: String,
    onClose: () -> Unit,
) {
    val app = LocalContext.current.applicationContext as Application
    val key = "editor/$owner/$repo/$branch/$path"
    val factory = remember(key) {
        viewModelFactory { initializer { FileEditorViewModel(app, owner, repo, branch, path) } }
    }
    val vm: FileEditorViewModel = viewModel(key = key, factory = factory)
    val state by vm.state.collectAsState()
    var confirmDiscard by remember { mutableStateOf(false) }

    fun requestClose() {
        if (state.dirty) {
            confirmDiscard = true
        } else {
            onClose()
        }
    }

    BackHandler { requestClose() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { requestClose() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = OnSurface)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = path.substringAfterLast('/'),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = path,
                    style = MaterialTheme.typography.labelSmall,
                    color = OnSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = vm::save, enabled = state.dirty && !state.saving) {
                Text(
                    if (state.saving) "Menyimpan..." else "Simpan",
                    color = if (state.dirty) Pink else OnSurfaceMuted,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        when {
            state.loading -> CircularProgressIndicator(color = Pink)
            state.editable -> OutlinedTextField(
                value = state.text,
                onValueChange = vm::onTextChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
            )
            else -> Text(
                text = state.note ?: "File ini tidak bisa diedit.",
                color = OnSurfaceMuted,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        state.message?.let {
            Text(it, color = Color(0xFF3FB950), modifier = Modifier.padding(top = 8.dp))
        }
        state.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            containerColor = Surface,
            title = { Text("Buang perubahan?") },
            text = { Text("Perubahan yang belum disimpan akan hilang.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDiscard = false
                        onClose()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Buang") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("Lanjut edit") }
            },
        )
    }
}
