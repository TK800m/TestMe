package nl.tapo.deurbel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.tapo.deurbel.Camera
import nl.tapo.deurbel.Prefs
import nl.tapo.deurbel.core.CameraHttps
import nl.tapo.deurbel.core.Diagnostics

/** "Verbinding testen": checks every step and shows a report (no passwords) that can be copied. */
@Composable
fun DiagnosticsDialog(devId: String?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var report by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(devId) {
        report = withContext(Dispatchers.IO) {
            try {
                val p = Prefs(ctx, devId)
                Camera.reset(devId)
                Diagnostics.run(p.host, p.password, CameraHttps(p.certPin) { Prefs(ctx, devId).certPin = it }, p.method) { Prefs(ctx, devId).method = it } +
                    "App: ${ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName}"
            } catch (e: Exception) { "Test mislukt: ${e.message}" }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Verbinding testen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (report == null) {
                    CircularProgressIndicator()
                    Text("Bezig met testen… (± 15 seconden)")
                } else {
                    Text(report!!, Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                    if (copied) Text("Gekopieerd. Plak het in een bericht aan de ontwikkelaar.", color = MaterialTheme.colorScheme.secondary)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = report != null, onClick = {
                val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                cm.setPrimaryClip(android.content.ClipData.newPlainText("Verbinding testen", report))
                copied = true
            }) { Text("Kopiëren") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Sluiten") } },
    )
}
