package com.archieapps.relay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.archieapps.relay.ui.components.AppButton
import com.archieapps.relay.ui.components.AppButtonVariant
import com.archieapps.relay.ui.components.AppCard
import com.archieapps.relay.ui.components.AppInput
import com.archieapps.relay.ui.components.InlineNotice
import com.archieapps.relay.ui.components.LeadingIcon
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.ui.viewmodel.LoginUiState

@Composable
fun LoginScreen(
    state: LoginUiState,
    keyConfigured: Boolean,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onLoginClick: () -> Unit,
    onKeyClick: () -> Unit
) {
    val colors = FlesTheme.colors
    var passwordVisible by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .safeDrawingPadding()
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 384.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bem-vindo ao Relay", color = colors.foreground, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Text("Seus arquivos, notas e listas, criptografados de ponta a ponta.", color = colors.mutedForeground, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
            if (keyConfigured) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    AppInput(state.email, onEmailChange, "email@email.com", modifier = Modifier.fillMaxWidth(), label = "E-mail")
                    Column {
                        AppInput(
                            state.password,
                            onPasswordChange,
                            "Sua senha",
                            modifier = Modifier.fillMaxWidth(),
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            label = "Senha"
                        )
                        AppButton(
                            if (passwordVisible) "Ocultar senha" else "Mostrar senha",
                            onClick = { passwordVisible = !passwordVisible },
                            variant = AppButtonVariant.Ghost,
                            compact = true,
                            contentColor = colors.primary
                        )
                    }
                    if (state.error != null) InlineNotice(state.error, modifier = Modifier.fillMaxWidth())
                    AppButton(
                        text = "Entrar",
                        onClick = onLoginClick,
                        loading = state.loading,
                        enabled = !state.loading,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            LeadingIcon(Icons.Filled.Key, tone = colors.tones.amber)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Primeiro, a chave de criptografia", color = colors.foreground, style = MaterialTheme.typography.titleMedium)
                                Text("Sem ela, nada pode ser enviado nem lido.", color = colors.mutedForeground, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        AppButton("Configurar chave", onClick = onKeyClick, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
