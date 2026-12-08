package com.githubhub.app.ui.repos

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.githubhub.app.ui.theme.OnSurfaceMuted
import com.githubhub.app.ui.theme.Pink

private val NAME_PATTERN = Regex("^[A-Za-z0-9._-]{1,100}$")

@Composable
fun CreateRepoDialog(
    creating: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onCreate: (name: String, description: String, isPrivate: Boolean) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var isPrivate by remember { mutableStateOf(false) }

    val nameValid = NAME_PATTERN.matches(name)
    val showNameError = name.isNotEmpty() && !nameValid

    AlertDialog(
        onDismissRequest = { if (!creating) onDismiss() },
        title = { Text("Repository baru") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.trim() },
                    label = { Text("Nama repository") },
                    singleLine = true,
                    isError = showNameError,
                    supportingText = {
                        Text(
                            if (showNameError) "Gunakan huruf, angka, titik, strip, atau garis bawah."
                            else "Contoh: CHAOS-ARENA"
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Deskripsi (opsional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Private")
                        Text(
                            if (isPrivate) "Hanya kamu yang bisa melihat" else "Bisa dilihat semua orang",
                            style = MaterialTheme.typography.bodySmall,
                            color = OnSurfaceMuted,
                        )
                    }
                    Switch(
                        checked = isPrivate,
                        onCheckedChange = { isPrivate = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = Pink),
                    )
                }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, description.trim(), isPrivate) },
                enabled = nameValid && !creating,
                colors = ButtonDefaults.buttonColors(containerColor = Pink, contentColor = Color.Black),
            ) {
                if (creating) {
                    CircularProgressIndicator(modifier = Modifier.height(18.dp), color = Color.Black, strokeWidth = 2.dp)
                } else {
                    Text("Buat")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !creating) { Text("Batal") }
        },
    )
}
