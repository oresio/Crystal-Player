package com.nexusiptv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.*
import com.nexusiptv.data.XtreamCredentials
import com.nexusiptv.theme.VortexColors

@Composable
fun SettingsScreen(current: XtreamCredentials, onSave: (XtreamCredentials) -> Unit) {
    var server by remember(current) { mutableStateOf(current.serverUrl) }
    var user by remember(current) { mutableStateOf(current.username) }
    var pass by remember(current) { mutableStateOf(current.password) }
    var saved by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().background(VortexColors.ObsidianBase).padding(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("DEFINIÇÕES • CONTA XTREAM CODES", color = VortexColors.FocusCyan, style = MaterialTheme.typography.headlineSmall)
        Text("As credenciais ficam guardadas apenas neste dispositivo.", color = VortexColors.TextMuted)
        OutlinedTextField(value = server, onValueChange = { server = it }, label = { Text("URL do servidor (ex: http://servidor:8080)") }, modifier = Modifier.fillMaxWidth(0.6f))
        OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("Username") }, modifier = Modifier.fillMaxWidth(0.6f))
        OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text("Password") }, modifier = Modifier.fillMaxWidth(0.6f))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(onClick = { onSave(XtreamCredentials(server, user, pass)); saved = true }) { Text("Guardar e Sincronizar") }
            if (saved) Text("Guardado!", color = VortexColors.LiveAlert)
        }
    }
}
