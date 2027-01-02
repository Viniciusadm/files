package com.archieapps.relay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.archieapps.relay.data.repository.VoiceWebhook
import com.archieapps.relay.security.BiometricAvailability
import com.archieapps.relay.ui.components.AppCard
import com.archieapps.relay.ui.components.AppDialog
import com.archieapps.relay.ui.components.AppListRow
import com.archieapps.relay.ui.components.CreateChannelDialog
import com.archieapps.relay.ui.components.InlineNotice
import com.archieapps.relay.ui.components.LeadingIcon
import com.archieapps.relay.ui.components.ScreenHeader
import com.archieapps.relay.ui.components.SectionLabel
import com.archieapps.relay.ui.theme.FlesTheme
import kotlinx.coroutines.launch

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
                .padding(start = FlesTheme.space.screen, end = FlesTheme.space.screen, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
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
        AppDialog(
            title = "Sair da conta?",
            onDismiss = { logoutDialog = false },
            text = "A chave de criptografia será removida deste aparelho. Para ler seus arquivos de novo, você vai precisar dela.",
            confirmLabel = "Sair",
            destructive = true,
            onConfirm = {
                logoutDialog = false
                onLogout()
            }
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
    val available = availability == BiometricAvailability.Available
    AppDialog(
        title = "Bloqueio do aplicativo",
        onDismiss = onDismiss,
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
        confirmLabel = when {
            enabled -> "Desativar"
            available -> "Ativar"
            else -> "Entendi"
        },
        onConfirm = when {
            enabled -> onDisable
            available -> onEnable
            else -> onDismiss
        },
        destructive = enabled,
        dismissLabel = if (enabled || available) "Cancelar" else null
    )
}

@Composable
private fun ProfileCard(name: String?, email: String?) {
    val colors = FlesTheme.colors
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(48.dp).clip(CircleShape).background(colors.primaryFill),
                contentAlignment = Alignment.Center
            ) {
                Text((name ?: email)?.trim()?.firstOrNull()?.uppercase() ?: "?", color = colors.primaryForeground, style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(name?.takeIf { it.isNotBlank() } ?: "Sua conta", color = colors.foreground, style = MaterialTheme.typography.titleMedium)
                if (email != null) Text(email, color = colors.mutedForeground, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: String?, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) SectionLabel(title)
        AppCard(modifier = Modifier.fillMaxWidth()) {
            Column { content() }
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
    AppListRow(
        title = title,
        onClick = onClick,
        subtitle = subtitle,
        destructive = destructive,
        titleLines = 2,
        subtitleLines = 3,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        leading = { LeadingIcon(icon, tone = if (destructive) colors.tones.red else colors.tones.blue) },
        trailing = if (destructive) null else {
            {
                if (value != null) Text(value, color = colors.mutedForeground, style = MaterialTheme.typography.bodySmall)
                Icon(Icons.Filled.ChevronRight, null, tint = colors.mutedForeground, modifier = Modifier.size(FlesTheme.icon.regular))
            }
        }
    )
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
    AppDialog(
        title = "Gravador de Voz",
        onDismiss = onDismiss,
        text = if (result == null) "Cria um token que só serve para receber gravações. No Gravador de Voz, em Ajustes → Webhook, cole o endereço e o token. As gravações chegam na pasta Gravações, criptografadas por este aparelho." else null,
        confirmLabel = if (result == null) "Criar token" else "Copiar token",
        confirmLoading = busy,
        onConfirm = {
            if (result != null) {
                clipboard.setText(AnnotatedString(result.token))
            } else {
                busy = true
                error = null
                scope.launch {
                    runCatching { onCreate() }
                        .onSuccess { created = it }
                        .onFailure { error = it.message ?: "Não deu para criar o token." }
                    busy = false
                }
            }
        },
        dismissLabel = if (result == null) "Cancelar" else "Fechar",
        extraLabel = if (result != null) "Copiar endereço" else null,
        onExtra = { result?.let { clipboard.setText(AnnotatedString(it.url)) } }
    ) {
        if (result != null) {
            WebhookValue("Endereço", result.url)
            WebhookValue("Token", result.token)
            Text("O token só aparece agora. Guarde-o no Gravador de Voz antes de fechar.", color = colors.mutedForeground, style = MaterialTheme.typography.bodySmall)
        }
        error?.let { InlineNotice(it) }
    }
}

@Composable
private fun WebhookValue(label: String, value: String) {
    val colors = FlesTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(FlesTheme.space.xs)) {
        Text(label, color = colors.foreground, style = MaterialTheme.typography.titleSmall)
        SelectionContainer { Text(value, color = colors.mutedForeground, style = MaterialTheme.typography.bodyMedium) }
    }
}
