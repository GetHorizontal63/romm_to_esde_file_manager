package com.romdownloader.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.romdownloader.app.data.AuthMode
import com.romdownloader.app.data.RommApi
import com.romdownloader.app.data.RommException
import com.romdownloader.app.data.ServerConfig
import com.romdownloader.app.ui.LocalContainer
import com.romdownloader.app.ui.components.XbButton
import com.romdownloader.app.ui.theme.Xb
import kotlinx.coroutines.launch

@Composable
fun xbFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Xb.GreenBright, unfocusedBorderColor = Xb.Outline,
    focusedContainerColor = Xb.Surface, unfocusedContainerColor = Xb.Surface,
    focusedLabelColor = Xb.GreenBright, cursorColor = Xb.GreenBright,
)

@Composable
fun ConnectScreen(onConnected: () -> Unit) {
    val c = LocalContainer.current
    val saved = remember { c.settings.value }
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(saved.serverUrl) }
    var mode by remember { mutableStateOf(saved.authMode) }
    var user by remember { mutableStateOf(saved.username) }
    var pass by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var trustAll by remember { mutableStateOf(saved.trustAllCerts) }
    var showPass by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun connect() {
        error = null; busy = true
        scope.launch {
            try {
                val cfg = ServerConfig(ServerConfig.normalizeUrl(url), mode, user.trim(), pass, token.trim(), trustAll)
                if (cfg.baseUrl.isBlank()) throw IllegalArgumentException("Enter your RomM server address")
                val api = RommApi(cfg)
                try { api.heartbeat() } catch (e: RommException) { throw e } catch (e: Exception) {
                    throw IllegalStateException("Can't reach RomM at ${cfg.baseUrl} (${e.message})")
                }
                val me = api.me()
                c.settingsRepo.saveServer(cfg.baseUrl, mode, cfg.username, pass, cfg.token, trustAll)
                // Wait for the settings flow to pick up the new values before building the shared client.
                while (c.settings.value.serverUrl != cfg.baseUrl || !c.settings.value.signedIn) kotlinx.coroutines.delay(20)
                c.setUser(me)
                runCatching { c.refreshSession() }
                onConnected()
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
            } finally { busy = false }
        }
    }

    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Xb.Green.copy(alpha = 0.30f), Color.Transparent)))
            .statusBarsPadding().imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(24.dp))
            Box(Modifier.size(56.dp).background(Xb.Green, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Dns, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(30.dp))
            }
            Text("Sign in to RomM", style = MaterialTheme.typography.headlineLarge)
            Text("Connect to your RomM server by IP address or URL to browse and download your library.",
                color = Xb.TextDim, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))

            Field(url, { url = it }, "Server address", Icons.Filled.Dns, "192.168.1.20:8080 or https://romm.example.com", KeyboardType.Uri)

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(AuthMode.PASSWORD to "Username & password", AuthMode.TOKEN to "API token").forEachIndexed { i, (m, label) ->
                    SegmentedButton(
                        selected = mode == m, onClick = { mode = m }, shape = SegmentedButtonDefaults.itemShape(i, 2),
                        colors = SegmentedButtonDefaults.colors(activeContainerColor = Xb.Green, activeContentColor = androidx.compose.ui.graphics.Color.White, inactiveContainerColor = Xb.Surface),
                    ) { Text(label, maxLines = 1) }
                }
            }

            if (mode == AuthMode.PASSWORD) {
                Field(user, { user = it }, "Username", Icons.Filled.Person)
                OutlinedTextField(
                    pass, { pass = it }, Modifier.fillMaxWidth(), label = { Text("Password") },
                    leadingIcon = { Icon(Icons.Filled.Lock, null) }, singleLine = true,
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { IconButton({ showPass = !showPass }) { Icon(if (showPass) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, "Show password") } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    colors = xbFieldColors(), shape = RoundedCornerShape(12.dp),
                )
            } else {
                Field(token, { token = it }, "API token", Icons.Filled.Key, "Create one in RomM → Profile → Client tokens")
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Allow self-signed certificates", style = MaterialTheme.typography.titleSmall)
                    Text("Only for HTTPS servers on your own network", color = Xb.TextDim, style = MaterialTheme.typography.bodySmall)
                }
                Switch(trustAll, { trustAll = it }, colors = SwitchDefaults.colors(checkedTrackColor = Xb.Green))
            }

            if (error != null) Text(error!!, color = Xb.Error, style = MaterialTheme.typography.bodyMedium)

            XbButton(if (busy) "Connecting…" else "Sign in", ::connect, Modifier.fillMaxWidth(), enabled = !busy && url.isNotBlank())
        }
    }
}

@Composable
private fun Field(
    value: String, onChange: (String) -> Unit, label: String, icon: ImageVector,
    hint: String? = null, type: KeyboardType = KeyboardType.Text,
) = OutlinedTextField(
    value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
    leadingIcon = { Icon(icon, null) }, placeholder = hint?.let { { Text(it, color = Xb.TextFaint) } },
    keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = ImeAction.Next),
    colors = xbFieldColors(), shape = RoundedCornerShape(12.dp),
)
