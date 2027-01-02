package com.archieapps.relay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.archieapps.relay.security.BiometricAvailability
import com.archieapps.relay.ui.components.EmptyState
import com.archieapps.relay.ui.theme.FlesTheme

@Composable
fun AppLockScreen(
    availability: BiometricAvailability,
    onUnlockClick: () -> Unit
) {
    val colors = FlesTheme.colors
    val available = availability == BiometricAvailability.Available

    LaunchedEffect(available) {
        if (available) onUnlockClick()
    }

    EmptyState(
        title = "Relay está bloqueado",
        description = when (availability) {
            BiometricAvailability.Available ->
                "Use sua digital, rosto ou a senha do aparelho para continuar."
            BiometricAvailability.NoneEnrolled ->
                "Configure biometria, PIN ou senha nas Configurações do sistema para desbloquear."
            BiometricAvailability.NoHardware ->
                "Este dispositivo não possui autenticação biométrica disponível."
            BiometricAvailability.Unavailable ->
                "Autenticação do dispositivo indisponível no momento."
        },
        modifier = Modifier.fillMaxSize().background(colors.background),
        icon = Icons.Filled.Lock,
        tone = colors.tones.blue,
        actionLabel = if (available) "Desbloquear" else null,
        onAction = onUnlockClick
    )
}
