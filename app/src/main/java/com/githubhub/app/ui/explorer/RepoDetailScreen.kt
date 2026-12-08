package com.githubhub.app.ui.explorer

import android.app.Application
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.githubhub.app.ui.theme.OnSurface
import com.githubhub.app.ui.theme.OnSurfaceMuted
import com.githubhub.app.ui.theme.Pink
import com.githubhub.app.ui.theme.Surface
import com.githubhub.app.data.ContentItem
import com.githubhub.app.ui.upload.PickerField

private val SuccessGreen = Color(0xFF3FB950)

@Composable
fun RepoDetailScreen(owner: String, name: String, onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as Application
    val factory = remember(owner, name) {
        viewModelFactory { initializer { ExplorerViewModel(app, owner, name) } }
    }
    val vm: ExplorerViewModel = viewModel(key = "explorer/$owner/$name", factory = factory)
    val state by vm.state.collectAsState()
    var editingPath by remember { mutableStateOf<String?>(null) }

    val downloadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> vm.saveDownload(uri) }

    val branch = state.branch
    val openPath = editingPath
    if (openPath != null && branch != null) {
        FileEditorScreen(
            owner = owner,
            repo = name,
            branch = branch,
            path = openPath,
            onClose = {
                editingPath = null
                vm.refresh()
            },
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = OnSurface)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = OnSurface)
                Text(owner, style = MaterialTheme.typography.labelSmall, color = OnSurfaceMuted)
            }
            IconButton(onClick = vm::refresh, enabled = !state.loading && !state.busy) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = Pink)
            }
        }

        if (state.branches.isNotEmpty() && branch != null) {
            PickerField(
                label = "Branch",
                value = branch,
                options = state.branches,
                optionLabel = { it },
                onSelect = vm::selectBranch,
                enabled = !state.busy,
            )
        }

        Spacer(Modifier.height(8.dp))
        Breadcrumb(path = state.path, onJump = vm::jumpTo)
        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { vm.showNew(NewKind.FILE) },
                enabled = branch != null && !state.busy,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Pink, contentColor = Color.Black),
            ) { Text("+ File") }
            OutlinedButton(
                onClick = { vm.showNew(NewKind.FOLDER) },
                enabled = branch != null && !state.busy,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
            ) { Text("+ Folder") }
        }

        if (state.loading || state.busy) {
            Spacer(Modifier.height(8.dp))
            CircularProgressIndicator(color = Pink, modifier = Modifier.height(24.dp))
        }
        state.message?.let {
            Text(it, color = SuccessGreen, modifier = Modifier.padding(top = 8.dp))
        }
        state.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
        }
        if (!state.loading && state.branches.isEmpty() && state.error == null) {
            Text(
                "Repository masih kosong. Buat file pertama dengan tombol + File.",
                color = OnSurfaceMuted,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (!state.loading && state.branches.isNotEmpty() && state.items.isEmpty() && state.error == null) {
            Text("Folder ini kosong.", color = OnSurfaceMuted, modifier = Modifier.padding(top = 8.dp))
        }

        Spacer(Modifier.height(8.dp))
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.items, key = { it.path }) { item ->
                ItemRow(
                    item = item,
                    onOpen = {
                        if (item.isDirectory) vm.open(item) else editingPath = item.path
                    },
                    onDownload = {
                        vm.prepareDownload(item)
                        downloadLauncher.launch(item.name)
                    },
                    onDelete = { vm.requestDelete(item) },
                )
            }
        }
    }

    state.newKind?.let { kind ->
        NewNameDialog(
            kind = kind,
            error = state.error,
            onDismiss = vm::dismissNew,
            onCreate = vm::createNew,
        )
    }

    state.pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = vm::dismissDelete,
            containerColor = Surface,
            title = { Text("Hapus file?") },
            text = {
                Text("${item.path} akan dihapus. Perubahan ini dicatat sebagai commit baru.")
            },
            confirmButton = {
                Button(
                    onClick = vm::confirmDelete,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissDelete) { Text("Batal") }
            },
        )
    }
}

@Composable
private fun Breadcrumb(path: String, onJump: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Root",
            color = Pink,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable { onJump("") },
        )
        var acc = ""
        path.split("/").filter { it.isNotEmpty() }.forEach { segment ->
            acc = if (acc.isEmpty()) segment else "$acc/$segment"
            val target = acc
            Text(" / ", color = OnSurfaceMuted)
            Text(
                segment,
                color = OnSurface,
                modifier = Modifier.clickable { onJump(target) },
            )
        }
    }
}

@Composable
private fun ItemRow(
    item: ContentItem,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (item.isDirectory) Icons.Filled.Folder else Icons.Filled.InsertDriveFile,
                contentDescription = null,
                tint = if (item.isDirectory) Pink else OnSurfaceMuted,
            )
            Spacer(Modifier.height(0.dp))
            Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                Text(
                    item.name,
                    color = OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = if (item.isDirectory) "Folder" else formatSize(item.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = OnSurfaceMuted,
                )
            }
            if (!item.isDirectory) {
                IconButton(onClick = onDownload) {
                    Icon(Icons.Filled.Download, contentDescription = "Unduh", tint = OnSurfaceMuted)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Hapus", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun NewNameDialog(
    kind: NewKind,
    error: String?,
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        title = { Text(if (kind == NewKind.FILE) "File baru" else "Folder baru") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (kind == NewKind.FILE) "Nama file (contoh: main.gd)" else "Nama folder") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Pink, contentColor = Color.Black),
            ) { Text("Buat") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

private fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024L * 1024 -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    else -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
}
