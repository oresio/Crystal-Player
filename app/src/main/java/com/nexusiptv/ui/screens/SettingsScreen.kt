package com.nexusiptv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.tv.material3.*
import com.nexusiptv.data.XtreamCredentials
import com.nexusiptv.theme.VortexColors

@Composable
fun SettingsScreen(
    current: XtreamCredentials,
    onSave: (XtreamCredentials) -> Unit
) {
    var server by remember(current) { mutableStateOf(current.serverUrl) }
    var user by remember(current) { mutableStateOf(current.username) }
    var pass by remember(current) { mutableStateOf(current.password) }
    var saved by remember { mutableStateOf(false) }

    var focusedField by remember { mutableStateOf<String?>(null) }

    val serverFocus = remember { FocusRequester() }
    val userFocus = remember { FocusRequester() }
    val passFocus = remember { FocusRequester() }
    val saveFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        serverFocus.requestFocus()
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = VortexColors.CardSurface,
        unfocusedContainerColor = VortexColors.CardSurface,
        focusedTextColor = VortexColors.TextPrimary,
        unfocusedTextColor = VortexColors.TextPrimary,
        focusedLabelColor = VortexColors.FocusCyan,
        unfocusedLabelColor = VortexColors.TextMuted,
        focusedBorderColor = VortexColors.FocusCyan,
        unfocusedBorderColor = VortexColors.CardSurface,
        cursorColor = VortexColors.FocusCyan
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VortexColors.ObsidianBase)
            .padding(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            "DEFINIÇÕES • CONTA XTREAM CODES",
            color = VortexColors.FocusCyan,
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            "Usa o comando (D-pad) para navegar entre campos. As credenciais ficam apenas neste dispositivo.",
            color = VortexColors.TextMuted
        )

        OutlinedTextField(
            value = server,
            onValueChange = { server = it; saved = false },
            singleLine = true,
            label = { Text("URL do servidor (ex: http://servidor:8080)") },
            colors = fieldColors,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(onNext = { userFocus.requestFocus() }),
            modifier = Modifier
                .fillMaxWidth(0.65f)
                .focusRequester(serverFocus)
                .focusProperties {
                    down = userFocus
                    next = userFocus
                }
                .onFocusChanged { focusedField = if (it.isFocused) "server" else focusedField }
                .border(
                    width = if (focusedField == "server") 2.dp else 0.dp,
                    color = if (focusedField == "server") VortexColors.FocusCyan else VortexColors.CardSurface,
                    shape = RoundedCornerShape(4.dp)
                )
        )

        OutlinedTextField(
            value = user,
            onValueChange = { user = it; saved = false },
            singleLine = true,
            label = { Text("Username") },
            colors = fieldColors,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(onNext = { passFocus.requestFocus() }),
            modifier = Modifier
                .fillMaxWidth(0.65f)
                .focusRequester(userFocus)
                .focusProperties {
                    up = serverFocus
                    down = passFocus
                    previous = serverFocus
                    next = passFocus
                }
                .onFocusChanged { focusedField = if (it.isFocused) "user" else focusedField }
                .border(
                    width = if (focusedField == "user") 2.dp else 0.dp,
                    color = if (focusedField == "user") VortexColors.FocusCyan else VortexColors.CardSurface,
                    shape = RoundedCornerShape(4.dp)
                )
        )

        OutlinedTextField(
            value = pass,
            onValueChange = { pass = it; saved = false },
            singleLine = true,
            label = { Text("Password") },
            visualTransformation = PasswordVisualTransformation(),
            colors = fieldColors,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    keyboard?.hide()
                    saveFocus.requestFocus()
                }
            ),
            modifier = Modifier
                .fillMaxWidth(0.65f)
                .focusRequester(passFocus)
                .focusProperties {
                    up = userFocus
                    down = saveFocus
                    previous = userFocus
                    next = saveFocus
                }
                .onFocusChanged { focusedField = if (it.isFocused) "pass" else focusedField }
                .border(
                    width = if (focusedField == "pass") 2.dp else 0.dp,
                    color = if (focusedField == "pass") VortexColors.FocusCyan else VortexColors.CardSurface,
                    shape = RoundedCornerShape(4.dp)
                )
        )

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(
                onClick = {
                    keyboard?.hide()
                    focusManager.clearFocus()
                    focusedField = null
                    onSave(XtreamCredentials(server, user, pass))
                    saved = true
                },
                border = ButtonDefaults.border(
                    focusedBorder = Border(
                        border = BorderStroke(2.dp, VortexColors.FocusCyan),
                        shape = ButtonDefaults.shape().shape
                    )
                ),
                modifier = Modifier
                    .focusRequester(saveFocus)
                    .focusProperties { up = passFocus }
            ) {
                Text("Guardar e Sincronizar")
            }
            if (saved) Text("Guardado!", color = VortexColors.LiveAlert)
        }
    }
}
