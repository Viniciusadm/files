package com.archieapps.relay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.archieapps.relay.security.PIN_LENGTH
import com.archieapps.relay.security.PinPad
import com.archieapps.relay.ui.components.AppButton
import com.archieapps.relay.ui.components.AppButtonVariant
import com.archieapps.relay.ui.components.AppDialog
import com.archieapps.relay.ui.components.EmptyState
import com.archieapps.relay.ui.components.LeadingIcon
import com.archieapps.relay.ui.components.LoadingState
import com.archieapps.relay.ui.components.ScreenHeader
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.ui.theme.withAlpha
import com.archieapps.relay.ui.viewmodel.SecureFoldersUiState
import kotlinx.coroutines.delay

@Composable
fun SecureFoldersScreen(
    state: SecureFoldersUiState,
    onBack: () -> Unit,
    onPinChange: (String) -> Unit,
    onSetup: () -> Unit,
    onPickPair: (String) -> Unit,
    onErasePair: () -> Unit,
    onLockEnded: () -> Unit,
    onReset: () -> Unit,
    onLock: () -> Unit
) {
    val colors = FlesTheme.colors
    val digits = remember(state.configured, state.unlocked) { (0..9).shuffled() }
    var resetting by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val unlocking = state.configured && !resetting
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val locked = unlocking && !state.unlocked && state.lockedUntil > now

    LaunchedEffect(state.lockedUntil) {
        if (state.lockedUntil == 0L) return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            if (now >= state.lockedUntil) break
            delay(1000)
        }
        onLockEnded()
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        ScreenHeader("Pastas seguras", onBack = onBack)
        when {
            state.loading && state.pin.isEmpty() && state.choices.isEmpty() -> LoadingState()
            state.unlocked -> EmptyState(
                title = "Pastas seguras abertas",
                description = "Elas aparecem junto com as outras pastas até você trancar de novo ou fechar o app.",
                modifier = Modifier.fillMaxSize(),
                icon = Icons.Filled.LockOpen,
                tone = colors.tones.blue,
                actionLabel = "Trancar agora",
                actionIcon = Icons.Filled.Lock,
                onAction = onLock
            )
            locked -> {
                val seconds = (state.lockedUntil - now + 999) / 1000
                EmptyState(
                    title = "Pastas seguras bloqueadas",
                    description = "Foram 5 tentativas erradas. Você pode tentar de novo em:",
                    modifier = Modifier.fillMaxSize(),
                    icon = Icons.Filled.Lock,
                    tone = colors.tones.blue,
                    secondaryLabel = "Esqueci o PIN",
                    onSecondary = { confirmReset = true }
                ) {
                    Text("%d:%02d".format(seconds / 60, seconds % 60), color = colors.foreground, style = MaterialTheme.typography.displaySmall)
                }
            }
            else -> Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(24.dp))
                LeadingIcon(Icons.Filled.Lock, tone = colors.tones.blue, size = 64.dp, iconSize = FlesTheme.icon.hero, circle = true)
                Spacer(Modifier.height(20.dp))
                Text(
                    when {
                        resetting -> "Crie um PIN novo"
                        state.configured -> "Digite seu PIN"
                        else -> "Crie um PIN"
                    },
                    color = colors.foreground,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (unlocking) "Toque na tecla que tem cada número do seu PIN." else "Quatro números, usados em todos os seus aparelhos.",
                    color = colors.mutedForeground,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(28.dp))
                PinDots(count = if (unlocking) state.choices.size else state.pin.length, error = state.error != null)
                Box(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                    when {
                        state.loading -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = colors.primary)
                        state.error != null -> Text(state.error, color = colors.destructive, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    }
                }
                if (unlocking) {
                    PairKeypad(
                        pairs = state.pairs,
                        enabled = !state.loading,
                        canErase = state.choices.isNotEmpty(),
                        onPick = onPickPair,
                        onErase = onErasePair
                    )
                } else {
                    PinKeypad(
                        digits = digits,
                        enabled = !state.loading,
                        canErase = state.pin.isNotEmpty(),
                        onDigit = { if (state.pin.length < PIN_LENGTH) onPinChange(state.pin + it) },
                        onErase = { onPinChange(state.pin.dropLast(1)) }
                    )
                }
                Spacer(Modifier.height(20.dp))
                if (unlocking) {
                    AppButton("Esqueci o PIN", variant = AppButtonVariant.Ghost, enabled = !state.loading, onClick = { confirmReset = true })
                } else {
                    AppButton(
                        if (resetting) "Apagar tudo e salvar PIN" else "Salvar PIN",
                        variant = if (resetting) AppButtonVariant.Destructive else AppButtonVariant.Default,
                        enabled = state.pin.length == PIN_LENGTH && !state.loading,
                        onClick = if (resetting) onReset else onSetup
                    )
                    if (resetting) {
                        Spacer(Modifier.height(4.dp))
                        AppButton("Cancelar", variant = AppButtonVariant.Ghost, enabled = !state.loading, onClick = {
                            onPinChange("")
                            resetting = false
                        })
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (confirmReset) {
        AppDialog(
            title = "Esqueceu o PIN?",
            onDismiss = { confirmReset = false },
            text = "Sem o PIN não dá para abrir as pastas seguras. Para criar um novo, todas elas e os arquivos dentro serão apagados para sempre.",
            confirmLabel = "Criar PIN novo",
            destructive = true,
            onConfirm = {
                confirmReset = false
                onPinChange("")
                resetting = true
            }
        )
    }
}

@Composable
private fun PinDots(count: Int, error: Boolean) {
    val colors = FlesTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        repeat(PIN_LENGTH) { index ->
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            index < count -> colors.primary
                            error -> colors.destructive.withAlpha(0.5f)
                            else -> colors.mutedForeground.withAlpha(0.35f)
                        }
                    )
            )
        }
    }
}

@Composable
private fun PinKeypad(
    digits: List<Int>,
    enabled: Boolean,
    canErase: Boolean,
    onDigit: (Int) -> Unit,
    onErase: () -> Unit
) {
    Column(modifier = Modifier.widthIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        digits.take(9).chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { digit -> DigitKey(digit, enabled, onDigit, Modifier.weight(1f)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Spacer(Modifier.weight(1f))
            DigitKey(digits.last(), enabled, onDigit, Modifier.weight(1f))
            EraseKey(enabled && canErase, onErase, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PairKeypad(
    pairs: List<String>,
    enabled: Boolean,
    canErase: Boolean,
    onPick: (String) -> Unit,
    onErase: () -> Unit
) {
    Column(modifier = Modifier.widthIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        pairs.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { pair -> PadKey(PinPad.label(pair), enabled, { onPick(pair) }, Modifier.weight(1f)) }
                if (row.size == 1) EraseKey(enabled && canErase, onErase, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun EraseKey(enabled: Boolean, onErase: () -> Unit, modifier: Modifier) {
    val colors = FlesTheme.colors
    Box(
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(FlesTheme.radius.medium))
            .clickable(enabled = enabled, role = Role.Button, onClick = onErase),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.AutoMirrored.Filled.Backspace,
            "Apagar",
            modifier = Modifier.size(24.dp),
            tint = if (enabled) colors.foreground else colors.mutedForeground.withAlpha(0.5f)
        )
    }
}

@Composable
private fun DigitKey(digit: Int, enabled: Boolean, onDigit: (Int) -> Unit, modifier: Modifier) {
    PadKey("$digit", enabled, { onDigit(digit) }, modifier)
}

@Composable
private fun PadKey(label: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = FlesTheme.colors
    Box(
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(FlesTheme.radius.medium))
            .background(colors.card)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = colors.foreground, style = MaterialTheme.typography.headlineSmall)
    }
}
