package com.githubhub.app.ui.upload

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.githubhub.app.data.UploadFile
import com.githubhub.app.ui.theme.OnSurface
import com.githubhub.app.ui.theme.OnSurfaceMuted
import com.githubhub.app.ui.theme.Pink
import com.githubhub.app.ui.theme.Surface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Folder

private val SuccessGreen = Color(0xFF3FB950)

@Composable
fun UploadScreen(viewModel: UploadViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.pickFolder(uri)
    }
    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.pickZip(uri)
    }

    val targets = state.targetFiles()
    val conflictCount = state.conflictPaths().size
    val targetBytes = targets.sumOf { it.size }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
    ) {
        item {
            Text(
                text = "Upload Project",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = OnSurface,
            )
        }

        item {
            SourceCard(
                state = state,
                onPickFolder = { folderPicker.launch(null) },
                onPickZip = {
                    zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed"))
                },
                onZipMode = viewModel::setZipMode,
            )
        }

        if (state.scanning) {
            item { CircularProgressIndicator(color = Pink) }
        }

        state.sourceLabel?.let { label ->
            item {
                SummaryCard(
                    label = label,
                    fileCount = targets.size,
                    totalBytes = targetBytes,
                    skipped = state.skippedCount,
                    oversized = state.oversized.size,
                    lfsCount = targets.count { it.size > LFS_THRESHOLD_BYTES },
                )
            }

            item {
                TargetCard(
                    state = state,
                    conflictCount = conflictCount,
                    onSelectRepo = viewModel::selectRepo,
                    onSelectBranch = viewModel::selectBranch,
                    onCommitMessage = viewModel::setCommitMessage,
                    onOverwrite = viewModel::requestOverwrite,
                )
            }

            item {
                val canUpload = !state.uploading &&
                    state.selectedRepo != null &&
                    state.selectedBranch != null &&
                    targets.isNotEmpty() &&
                    state.commitMessage.isNotBlank()
                Button(
                    onClick = viewModel::upload,
                    enabled = canUpload,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Pink, contentColor = Color.Black),
                ) {
                    Text(
                        if (state.uploading) "Mengunggah..." else "Upload Sekarang",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            if (state.statuses.isNotEmpty()) {
                item { ProgressCard(state = state, onRetry = viewModel::upload) }
            }

            item {
                Text(
                    text = "Daftar file (${state.files.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = OnSurface,
                )
            }
            items(state.files, key = { it.path }) { file ->
                FileRow(file = file, status = state.statuses[file.path])
            }
        }

        state.message?.let { message ->
            item { Text(message, color = SuccessGreen) }
        }
        state.error?.let { message ->
            item { Text(message, color = MaterialTheme.colorScheme.error) }
        }
    }

    if (state.showOverwriteConfirm) {
        AlertDialog(
            onDismissRequest = viewModel::dismissOverwrite,
            title = { Text("Timpa file yang sudah ada?") },
            text = {
                Text(
                    "$conflictCount file akan diganti dengan versi dari perangkat. " +
                        "File lain di repository tidak akan dihapus."
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmOverwrite,
                    colors = ButtonDefaults.buttonColors(containerColor = Pink, contentColor = Color.Black),
                ) { Text("Timpa") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissOverwrite) { Text("Batal") }
            },
        )
    }
}

@Composable
private fun SourceCard(
    state: UploadUiState,
    onPickFolder: () -> Unit,
    onPickZip: () -> Unit,
    onZipMode: (ZipMode) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Pink.copy(alpha = 0.08f))
                    .padding(vertical = 20.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = Pink, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(8.dp))
                Text("Pilih Folder atau ZIP", fontWeight = FontWeight.SemiBold, color = OnSurface)
                Text(
                    "Upload seluruh isi project ke GitHub dengan mudah",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceMuted,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onPickFolder,
                    enabled = !state.uploading,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Pink, contentColor = Color.Black),
                ) {
                    Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pilih Folder")
                }
                OutlinedButton(
                    onClick = onPickZip,
                    enabled = !state.uploading,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Filled.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pilih ZIP")
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Untuk ZIP:", color = OnSurfaceMuted, style = MaterialTheme.typography.bodySmall)
            ZipModeOption(
                label = "Isi ZIP (diekstrak, struktur folder tetap)",
                selected = state.zipMode == ZipMode.EXTRACT,
                onClick = { onZipMode(ZipMode.EXTRACT) },
            )
            ZipModeOption(
                label = "ZIP sebagai satu file",
                selected = state.zipMode == ZipMode.SINGLE_FILE,
                onClick = { onZipMode(ZipMode.SINGLE_FILE) },
            )
            state.sourceLabel?.let {
                Spacer(Modifier.height(8.dp))
                Text("Dipilih: $it", color = OnSurfaceMuted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ZipModeOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = Pink),
        )
        Text(label, color = OnSurface)
    }
}

@Composable
private fun SummaryCard(label: String, fileCount: Int, totalBytes: Long, skipped: Int, oversized: Int, lfsCount: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(label, fontWeight = FontWeight.Bold, color = OnSurface, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                SummaryItem("File", fileCount.toString(), Modifier.weight(1f))
                SummaryItem("Total ukuran", formatSize(totalBytes), Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            val notes = buildList {
                if (skipped > 0) add("$skipped item diabaikan (.git, .godot, dll.)")
                if (lfsCount > 0) add("$lfsCount file lebih dari 25 MB akan diunggah lewat Git LFS. Akun gratis punya kuota LFS 1 GB.")
                if (oversized > 0) add("$oversized file lebih dari 2 GB tidak bisa diunggah")
            }
            notes.forEach {
                Text(it, color = OnSurfaceMuted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun SummaryItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(value, color = Pink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Text(label, color = OnSurfaceMuted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun TargetCard(
    state: UploadUiState,
    conflictCount: Int,
    onSelectRepo: (com.githubhub.app.data.Repo) -> Unit,
    onSelectBranch: (String) -> Unit,
    onCommitMessage: (String) -> Unit,
    onOverwrite: (Boolean) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Tujuan", fontWeight = FontWeight.SemiBold, color = OnSurface)

            if (state.reposLoading) {
                CircularProgressIndicator(color = Pink, modifier = Modifier.height(24.dp))
            }
            PickerField(
                label = "Repository",
                value = state.selectedRepo?.fullName ?: "Pilih repository",
                options = state.repos,
                optionLabel = { it.fullName },
                onSelect = onSelectRepo,
                enabled = !state.uploading && state.repos.isNotEmpty(),
            )

            PickerField(
                label = "Branch",
                value = state.selectedBranch ?: "Pilih branch",
                options = state.branches,
                optionLabel = { it },
                onSelect = onSelectBranch,
                enabled = !state.uploading && state.branches.isNotEmpty(),
            )
            if (state.selectedRepo != null && state.branches.isEmpty()) {
                Text(
                    "Repository masih kosong. File akan dibuat di branch ${state.selectedBranch}.",
                    color = OnSurfaceMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            OutlinedTextField(
                value = state.commitMessage,
                onValueChange = onCommitMessage,
                label = { Text("Commit message") },
                singleLine = true,
                enabled = !state.uploading,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Timpa file yang sudah ada", color = OnSurface)
                    Text(
                        if (conflictCount == 0) "Tidak ada file yang sama namanya."
                        else "$conflictCount file sama namanya. Tanpa ini, file tersebut dilewati.",
                        color = OnSurfaceMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(
                    checked = state.allowOverwrite,
                    onCheckedChange = onOverwrite,
                    enabled = conflictCount > 0 && !state.uploading,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = Pink),
                )
            }
        }
    }
}

@Composable
internal fun <T> PickerField(
    label: String,
    value: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    enabled: Boolean,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
        ) {
            Text("$label: $value", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 360.dp),
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun ProgressCard(state: UploadUiState, onRetry: () -> Unit) {
    val tracked = state.statuses.values.filter { it.state != FileState.SKIPPED }
    val total = tracked.size
    val done = tracked.count { it.state == FileState.DONE }
    val failed = tracked.count { it.state == FileState.FAILED }
    val retryable = tracked.any { it.state == FileState.FAILED && it.reason != OVERSIZE_REASON }
    val fraction = if (total == 0) 0f else done.toFloat() / total

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                if (state.uploading) "Mengirim file ke GitHub..." else "Hasil upload",
                fontWeight = FontWeight.SemiBold,
                color = OnSurface,
            )
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth(),
                color = Pink,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "$done dari $total file berhasil (${(fraction * 100).toInt()}%)",
                color = OnSurfaceMuted,
                style = MaterialTheme.typography.bodySmall,
            )
            if (failed > 0) {
                Text("$failed file gagal", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (!state.uploading && retryable) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onRetry,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Pink, contentColor = Color.Black),
                ) { Text("Coba lagi yang gagal") }
            }
        }
    }
}

@Composable
private fun FileRow(file: UploadFile, status: FileStatus?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(file.path, color = OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(formatSize(file.size), color = OnSurfaceMuted, style = MaterialTheme.typography.labelSmall)
            }
            val (text, color) = when (status?.state) {
                FileState.UPLOADING -> "Mengirim" to Pink
                FileState.DONE -> "Berhasil" to SuccessGreen
                FileState.FAILED -> (status?.reason ?: "Gagal") to MaterialTheme.colorScheme.error
                FileState.SKIPPED -> (status?.reason ?: "Dilewati") to OnSurfaceMuted
                else -> "Menunggu" to OnSurfaceMuted
            }
            Text(
                text = text,
                color = color,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024L * 1024 -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    else -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
}
