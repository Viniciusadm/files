package com.archieapps.relay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archieapps.relay.ui.components.AppButton
import com.archieapps.relay.ui.components.AppButtonVariant
import com.archieapps.relay.ui.components.AppCard
import com.archieapps.relay.ui.components.AppInput
import com.archieapps.relay.ui.components.LeadingIcon
import com.archieapps.relay.ui.components.PairingCodeTransformation
import com.archieapps.relay.ui.components.ScreenHeader
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.ui.viewmodel.ConnectComputerUiState

@Composable
fun ConnectComputerScreen(
    state: ConnectComputerUiState,
    onBack: () -> Unit,
    onCodeChange: (String) -> Unit,
    onConnect: () -> Unit,
    onConnectAnother: () -> Unit,
    onConfigureKey: () -> Unit
) {
    val colors = FlesTheme.colors
    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        ScreenHeader("Conectar computador", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = FlesTheme.space.screen, end = FlesTheme.space.screen, top = 8.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AppCard(modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp)) {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LeadingIcon(if (state.connected) Icons.Filled.CheckCircle else Icons.Filled.Computer, tone = if (state.connected) colors.tones.green else colors.tones.blue)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            if (state.connected) "Computador conectado" else "Leve sua chave para o computador",
                            color = colors.cardForeground,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    when {
                        !state.hasKey -> {
                            Text("Configure a chave de criptografia neste celular antes de conectar um computador.", color = colors.mutedForeground, style = MaterialTheme.typography.bodyMedium)
                            AppButton("Configurar chave", onClick = onConfigureKey, modifier = Modifier.fillMaxWidth())
                        }
                        state.connected -> {
                            Text(
                                "${state.connectedDevice ?: "O computador"} já pode ver e enviar arquivos. Confira se a impressão digital mostrada lá é a mesma:",
                                color = colors.mutedForeground,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(state.fingerprint.orEmpty(), color = colors.foreground, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
                            AppButton("Concluir", onClick = onBack, modifier = Modifier.fillMaxWidth())
                            AppButton("Conectar outro computador", onClick = onConnectAnother, modifier = Modifier.fillMaxWidth(), variant = AppButtonVariant.Secondary)
                        }
                        else -> {
                            listOf(
                                "No computador, abra o Relay no navegador ou rode relay pair no terminal.",
                                "Digite abaixo o código que aparecer na tela dele.",
                                "A chave vai criptografada direto para o computador."
                            ).forEachIndexed { index, step ->
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(modifier = Modifier.size(28.dp).clip(CircleShape).background(colors.tones.blue.background), contentAlignment = Alignment.Center) {
                                        Text("${index + 1}", color = colors.tones.blue.foreground, style = MaterialTheme.typography.labelMedium)
                                    }
                                    Text(step, modifier = Modifier.weight(1f), color = colors.foreground, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            AppInput(
                                state.code,
                                onCodeChange,
                                "XXXXX-XXXXX",
                                modifier = Modifier.fillMaxWidth(),
                                minHeight = 56.dp,
                                visualTransformation = PairingCodeTransformation,
                                label = "Código do computador",
                                error = state.error,
                                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 22.sp, letterSpacing = 3.sp, textAlign = TextAlign.Center),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { onConnect() })
                            )
                            AppButton(
                                "Conectar",
                                onClick = onConnect,
                                modifier = Modifier.fillMaxWidth(),
                                enabled = state.code.count { it.isLetterOrDigit() } == 10,
                                loading = state.loading
                            )
                        }
                    }
                }
            }
        }
    }
}
