package com.githubhub.app.ui.auth

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.githubhub.app.R
import com.githubhub.app.ui.theme.OnSurface
import com.githubhub.app.ui.theme.OnSurfaceMuted
import com.githubhub.app.ui.theme.Pink
import com.githubhub.app.ui.theme.Surface

@Composable
fun LoginScreen(state: AuthUiState, onLogin: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.github_hub_splash_logo),
            contentDescription = "Logo GitHub Hub",
            modifier = Modifier.size(160.dp),
            contentScale = ContentScale.Fit,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "GitHub Hub",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = OnSurface,
        )
        Text(
            text = "Login untuk mengelola repository kamu",
            style = MaterialTheme.typography.bodyMedium,
            color = OnSurfaceMuted,
        )
        Spacer(Modifier.height(32.dp))

        val code = state.userCode
        if (code == null) {
            Button(
                onClick = onLogin,
                enabled = !state.loggingIn,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Pink, contentColor = androidx.compose.ui.graphics.Color.Black),
            ) {
                if (state.loggingIn) {
                    CircularProgressIndicator(modifier = Modifier.height(20.dp), color = androidx.compose.ui.graphics.Color.Black, strokeWidth = 2.dp)
                    Spacer(Modifier.height(0.dp))
                } else {
                    Text("Login dengan GitHub", fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Surface),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("1. Buka halaman GitHub Device Login", color = OnSurfaceMuted)
                    Text("2. Masukkan kode berikut:", color = OnSurfaceMuted)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = code,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Pink,
                    )
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = { clipboard.setText(AnnotatedString(code)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    ) { Text("Salin kode") }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val url = state.verificationUri ?: "https://github.com/login/device"
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Pink, contentColor = androidx.compose.ui.graphics.Color.Black),
                    ) { Text("Buka github.com/login/device") }
                    Spacer(Modifier.height(16.dp))
                    CircularProgressIndicator(color = Pink, strokeWidth = 2.dp)
                    Text(
                        "Menunggu konfirmasi dari GitHub...",
                        color = OnSurfaceMuted,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    TextButton(onClick = onCancel) { Text("Batal", color = OnSurfaceMuted) }
                }
            }
        }

        state.error?.let { message ->
            Spacer(Modifier.height(16.dp))
            Text(message, color = MaterialTheme.colorScheme.error)
        }
    }
}
