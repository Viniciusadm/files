package com.archieapps.relay.ui.screens

import com.archieapps.relay.ui.components.ScreenHeader
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.text.selection.SelectionContainer
import com.archieapps.relay.data.repository.VoiceWebhook
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archieapps.relay.security.BiometricAvailability
import com.archieapps.relay.ui.components.CreateChannelDialog
import com.archieapps.relay.ui.components.IconButtonBox
import com.archieapps.relay.ui.theme.FlesTheme

@Composable
fun SettingsScreen(
    secureUnlocked: Boolean,
    appLockEnabled: Boolean,
    appLockAvailability: BiometricAvailability,
    onBack: () -> Unit,
    onCreateChannel: (String, String, String, Boolean) -> Unit,
    onNavigateKey: () -> Unit,
    onNavigateSecureFolders: () -> Unit,
    onNavigateConnectComputer: () -> Unit,
    userName: String?,
    userEmail: String?,
    onEnableAppLock: () -> Unit,
    onDisableAppLock: () -> Unit,
    onRefreshAppLockAvailability: () -> Unit,
    onCreateVoiceWebhook: suspend () -> VoiceWebhook,
    onLogout: () -> Unit
) {
    val colors = FlesTheme.colors
    var createOpen by remember { mutableStateOf(false) }
    var appLockDialog by remember { mutableStateOf(false) }
    var logoutDialog by remember { mutableStateOf(false) }
    var voiceDialog by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        ScreenHeader("Configurações", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            ProfileCard(userName, userEmail)
            SettingsGroup("Geral") {
                SettingsItem(Icons.Filled.CreateNewFolder, "Nova pasta", "Organize notas, listas e arquivos", onClick = { createOpen = true })
                SettingsItem(Icons.Filled.Computer, "Conectar computador", "Use seus arquivos no navegador ou no terminal", onClick = onNavigateConnectComputer)
                SettingsItem(Icons.Filled.Mic, "Gravador de Voz", "Receba as gravações na pasta Gravações", onClick = { voiceDialog = true })
            }
            SettingsGroup("Segurança") {
                SettingsItem(Icons.Filled.Key, "Chave de criptografia", "Ver, copiar ou configurar", onClick = onNavigateKey)
                SettingsItem(
                    if (secureUnlocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                    "Pastas seguras",
                    "Protegidas por PIN",
                    value = if (secureUnlocked) "Abertas" else "Trancadas",
                    onClick = onNavigateSecureFolders
                )
                SettingsItem(
                    Icons.Filled.Fingerprint,
                    "Bloqueio do aplicativo",
                    if (appLockAvailability != BiometricAvailability.Available && !appLockEnabled) "Indisponível neste dispositivo" else "Biometria ou credencial ao abrir",
                    value = if (appLockEnabled) "Ativado" else null,
                    onClick = {
                        onRefreshAppLockAvailability()
                        appLockDialog = true
                    }
                )
            }
            SettingsGroup(null) {
                SettingsItem(Icons.AutoMirrored.Filled.Logout, "Sair da conta", "Remove a chave deste aparelho", destructive = true, onClick = { logoutDialog = true })
            }
        }
    }
    if (createOpen) {
        CreateChannelDialog(
            secureEnabled = secureUnlocked,
            onClose = { createOpen = false },
            onCreate = { name, icon, color, isSecure ->
                onCreateChannel(name, icon, color, isSecure)
                createOpen = false
            }
        )
    }
    if (voiceDialog) {
        VoiceWebhookDialog(onCreate = onCreateVoiceWebhook, onDismiss = { voiceDialog = false })
    }
    if (logoutDialog) {
        AlertDialog(
            onDismissRequest = { logoutDialog = false },
            containerColor = colors.card,
            title = { Text("Sair da conta?", color = colors.foreground) },
            text = { Text("A chave de criptografia será removida deste aparelho. Para ler seus arquivos de novo, você vai precisar dela.", color = colors.mutedForeground) },
            confirmButton = {
                TextButton(onClick = {
                    logoutDialog = false
                    onLogout()
                }) { Text("Sair", color = colors.destructive) }
            },
            dismissButton = { TextButton(onClick = { logoutDialog = false }) { Text("Cancelar", color = colors.mutedForeground) } }
        )
    }
    if (appLockDialog) {
        AppLockDialog(
            enabled = appLockEnabled,
            availability = appLockAvailability,
            onDismiss = { appLockDialog = false },
            onEnable = {
                appLockDialog = false
                onEnableAppLock()
            },
            onDisable = {
                appLockDialog = false
                onDisableAppLock()
            }
        )
    }
}

@Composable
private fun AppLockDialog(
    enabled: Boolean,
    availability: BiometricAvailability,
    onDismiss: () -> Unit,
    onEnable: () -> Unit,
    onDisable: () -> Unit
) {
    val colors = FlesTheme.colors
    val available = availability == BiometricAvailability.Available
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = { Text("Bloqueio do aplicativo", color = colors.foreground) },
        text = {
            Text(
                text = when {
                    !available && !enabled -> when (availability) {
                        BiometricAvailability.NoneEnrolled ->
                            "Configure biometria, PIN, senha ou padrão de desbloqueio nas Configurações do sistema para usar este recurso."
                        BiometricAvailability.NoHardware ->
                            "Este dispositivo não possui autenticação biométrica disponível."
                        else ->
                            "Autenticação do dispositivo indisponível no momento."
                    }
                    enabled ->
                        "Ao desativar, o aplicativo não exigirá mais autenticação local ao abrir."
                    else ->
                        "Ao ativar, o aplicativo exigirá biometria ou credencial do dispositivo para ser aberto."
                },
                color = colors.mutedForeground
            )
        },
        confirmButton = {
            when {
                enabled -> TextButton(onClick = onDisable) {
                    Text("Desativar", color = colors.destructive)
                }
                available -> TextButton(onClick = onEnable) {
                    Text("Ativar", color = colors.primary)
                }
                else -> TextButton(onClick = onDismiss) {
                    Text("Entendi", color = colors.primary)
                }
            }
        },
        dismissButton = if (enabled || available) {
            { TextButton(onClick = onDismiss) { Text("Cancelar", color = colors.mutedForeground) } }
        } else null
    )
}

@Composable
private fun ProfileCard(name: String?, email: String?) {
    val colors = FlesTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(FlesTheme.radius.xl),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(48.dp).clip(CircleShape).background(colors.primaryFill),
                contentAlignment = Alignment.Center
            ) {
                Text((name ?: email)?.trim()?.firstOrNull()?.uppercase() ?: "?", color = colors.primaryForeground, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(name?.takeIf { it.isNotBlank() } ?: "Sua conta", color = colors.foreground, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                if (email != null) Text(email, color = colors.mutedForeground, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: String?, content: @Composable () -> Unit) {
    val colors = FlesTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) {
            Text(title.uppercase(), modifier = Modifier.padding(horizontal = 4.dp), color = colors.mutedForeground, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(FlesTheme.radius.xl),
            color = colors.card,
            border = BorderStroke(1.dp, colors.border)
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) { content() }
        }
    }
}

@Composable
private fun SettingsItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    value: String? = null,
    destructive: Boolean = false
) {
    val colors = FlesTheme.colors
    val accent = if (destructive) colors.destructive else colors.primary
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(FlesTheme.radius.lg)).background(accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = if (destructive) colors.destructive else colors.foreground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = colors.mutedForeground, fontSize = 13.sp)
        }
        if (value != null) Text(value, color = colors.mutedForeground, fontSize = 13.sp)
        if (!destructive) Icon(Icons.Filled.ChevronRight, null, tint = colors.mutedForeground, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun VoiceWebhookDialog(onCreate: suspend () -> VoiceWebhook, onDismiss: () -> Unit) {
    val colors = FlesTheme.colors
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var created by remember { mutableStateOf<VoiceWebhook?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val result = created
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        title = { Text("Gravador de Voz", color = colors.foreground) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (result == null) {
                    Text(
                        "Cria um token que só serve para receber gravações. No Gravador de Voz, em Ajustes → Webhook, cole o endereço e o token. As gravações chegam na pasta Gravações, criptografadas por este aparelho.",
                        color = colors.mutedForeground
                    )
                } else {
                    Text("Endereço", color = colors.foreground, fontWeight = FontWeight.SemiBold)
                    SelectionContainer { Text(result.url, color = colors.mutedForeground) }
                    Text("Token", color = colors.foreground, fontWeight = FontWeight.SemiBold)
                    SelectionContainer { Text(result.token, color = colors.mutedForeground) }
                    Text("O token só aparece agora. Guarde-o no Gravador de Voz antes de fechar.", color = colors.mutedForeground, fontSize = 13.sp)
                }
                error?.let { Text(it, color = colors.destructive) }
            }
        },
        confirmButton = {
            if (result == null) {
                TextButton(enabled = !busy, onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        runCatching { onCreate() }
                            .onSuccess { created = it }
                            .onFailure { error = it.message ?: "Não deu para criar o token." }
                        busy = false
                    }
                }) { Text(if (busy) "Criando…" else "Criar token", color = colors.primary) }
            } else {
                TextButton(onClick = { clipboard.setText(AnnotatedString(result.token)) }) { Text("Copiar token", color = colors.primary) }
            }
        },
        dismissButton = {
            if (result == null) {
                TextButton(onClick = onDismiss) { Text("Cancelar", color = colors.mutedForeground) }
            } else {
                Row {
                    TextButton(onClick = { clipboard.setText(AnnotatedString(result.url)) }) { Text("Copiar endereço", color = colors.primary) }
                    TextButton(onClick = onDismiss) { Text("Fechar", color = colors.mutedForeground) }
                }
            }
        }
    )
}
