package com.githubhub.app.ui.explorer

import android.app.Application
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.LaunchedEffect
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
import com.githubhub.app.ui.history.BranchesTab
import com.githubhub.app.ui.history.CommitDetailPanel
import com.githubhub.app.ui.history.CommitsTab
import com.githubhub.app.ui.history.CommitsViewModel
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import com.githubhub.app.ui.repos.VisibilityBadge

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
    var tab by remember { mutableStateOf(0) }
    val commitsFactory = remember(owner, name) {
        viewModelFactory { initializer { CommitsViewModel(app, owner, name) } }
    }
    val commitsVm: CommitsViewModel = viewModel(key = "commits/$owner/$name", factory = commitsFactory)
    val commitsState by commitsVm.state.collectAsState()
    LaunchedEffect(state.branch) {
        state.branch?.let { commitsVm.setBranch(it) }
    }

    val downloadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> vm.saveDownload(uri) }

    LaunchedEffect(state.deleted) {
        if (state.deleted) onBack()
    }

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

    if (commitsState.showDetail) {
        CommitDetailPanel(
            detail = commitsState.detail,
            loading = commitsState.detailLoading,
            error = commitsState.detailError,
            onBack = commitsVm::closeCommit,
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
            RepoMenu(
                isPrivate = state.info?.isPrivate,
                enabled = state.info != null && !state.busy,
                onEditDescription = { vm.openDialog(RepoDialog.DESCRIPTION) },
                onToggleVisibility = { vm.openDialog(RepoDialog.VISIBILITY) },
                onDelete = { vm.openDialog(RepoDialog.DELETE) },
            )
        }

        state.info?.let { info ->
            Spacer(Modifier.height(8.dp))
            VisibilityBadge(isPrivate = info.isPrivate)
            info.description?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceMuted,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }

        TabRow(
            selectedTabIndex = tab,
            containerColor = Surface,
            contentColor = Pink,
        ) {
            listOf("Files", "Commits", "Branches").forEachIndexed { index, title ->
                Tab(
                    selected = tab == index,
                    onClick = { tab = index },
                    text = { Text(title) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        if (tab == 0) {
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
        } else if (tab == 1) {
            CommitsTab(
                state = commitsState,
                onRefresh = commitsVm::refresh,
                onLoadMore = commitsVm::loadMore,
                onOpen = commitsVm::openCommit,
                modifier = Modifier.weight(1f),
            )
        } else {
            BranchesTab(
                branches = state.branches,
                active = branch,
                onSelect = { b ->
                    vm.selectBranch(b)
                    tab = 0
                },
                modifier = Modifier.weight(1f),
            )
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
            title = { Text(if (item.isDirectory) "Hapus folder?" else "Hapus file?") },
            text = {
                Text(
                    if (item.isDirectory) {
                        "${item.path} dan SEMUA isinya akan dihapus dari branch ini. Perubahan dicatat sebagai satu commit baru."
                    } else {
                        "${item.path} akan dihapus. Perubahan ini dicatat sebagai commit baru."
                    }
                )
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

    state.dialog?.let { dialog ->
        when (dialog) {
            RepoDialog.DESCRIPTION -> DescriptionDialog(
                initial = state.info?.description.orEmpty(),
                busy = state.busy,
                error = state.error,
                onDismiss = { vm.openDialog(null) },
                onSave = vm::saveDescription,
            )
            RepoDialog.VISIBILITY -> VisibilityDialog(
                isPrivate = state.info?.isPrivate ?: false,
                busy = state.busy,
                error = state.error,
                onDismiss = { vm.openDialog(null) },
                onConfirm = { vm.setPrivate(!(state.info?.isPrivate ?: false)) },
            )
            RepoDialog.DELETE -> DeleteRepoDialog(
                repoName = name,
                busy = state.busy,
                error = state.error,
                onDismiss = { vm.openDialog(null) },
                onConfirm = vm::deleteRepo,
            )
        }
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
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Hapus", tint = MaterialTheme.colorScheme.error)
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

@Composable
private fun RepoMenu(
    isPrivate: Boolean?,
    enabled: Boolean,
    onEditDescription: () -> Unit,
    onToggleVisibility: () -> Unit,
    onDelete: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, enabled = enabled) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Menu repository", tint = OnSurface)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Edit deskripsi") },
                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                onClick = {
                    open = false
                    onEditDescription()
                },
            )
            DropdownMenuItem(
                text = { Text(if (isPrivate == true) "Jadikan Public" else "Jadikan Private") },
                leadingIcon = {
                    Icon(
                        if (isPrivate == true) Icons.Filled.Public else Icons.Filled.Lock,
                        contentDescription = null,
                    )
                },
                onClick = {
                    open = false
                    onToggleVisibility()
                },
            )
            DropdownMenuItem(
                text = { Text("Hapus repository", color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                onClick = {
                    open = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun DescriptionDialog(
    initial: String,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = Surface,
        title = { Text("Edit deskripsi") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Deskripsi") },
                    maxLines = 4,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                }
                if (busy) {
                    CircularProgressIndicator(color = Pink, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(text) },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = Pink, contentColor = Color.Black),
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Batal") }
        },
    )
}

@Composable
private fun VisibilityDialog(
    isPrivate: Boolean,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val target = if (isPrivate) "Public" else "Private"
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = Surface,
        title = { Text("Ubah ke $target?") },
        text = {
            Column {
                Text(
                    if (isPrivate) {
                        "Repository akan bisa dilihat semua orang di internet."
                    } else {
                        "Repository hanya bisa dilihat oleh kamu dan kolaborator yang diundang."
                    },
                    color = OnSurface,
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                }
                if (busy) {
                    CircularProgressIndicator(color = Pink, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = Pink, contentColor = Color.Black),
            ) { Text("Ubah ke $target") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Batal") }
        },
    )
}

@Composable
private fun DeleteRepoDialog(
    repoName: String,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    var typed by remember { mutableStateOf("") }
    val confirmed = typed == repoName
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = Surface,
        title = { Text("Hapus repository?") },
        text = {
            Column {
                Text(
                    "Repository \"$repoName\" beserta SEMUA isinya (file, branch, riwayat commit) " +
                        "akan dihapus permanen dan tidak bisa dikembalikan.",
                    color = OnSurface,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Ketik nama repository untuk konfirmasi:",
                    style = MaterialTheme.typography.labelSmall,
                    color = OnSurfaceMuted,
                )
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    placeholder = { Text(repoName) },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                }
                if (busy) {
                    CircularProgressIndicator(color = Pink, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = confirmed && !busy,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text("Hapus permanen") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Batal") }
        },
    )
}
