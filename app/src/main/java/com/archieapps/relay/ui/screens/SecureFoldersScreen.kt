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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archieapps.relay.security.PIN_LENGTH
import com.archieapps.relay.security.PinPad
import com.archieapps.relay.ui.components.AppButton
import com.archieapps.relay.ui.components.AppButtonVariant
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
            state.loading && state.pin.isEmpty() && state.choices.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.primary)
            }
            state.unlocked -> Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                LockBadge(Icons.Filled.LockOpen)
                Spacer(Modifier.height(20.dp))
                Text("Pastas seguras abertas", color = colors.foreground, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                Text("Elas aparecem junto com as outras pastas até você trancar de novo ou fechar o app.", color = colors.mutedForeground, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                AppButton("Trancar agora", leadingIcon = Icons.Filled.Lock, onClick = onLock)
            }
            locked -> Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                val seconds = (state.lockedUntil - now + 999) / 1000
                LockBadge(Icons.Filled.Lock)
                Spacer(Modifier.height(20.dp))
                Text("Pastas seguras bloqueadas", color = colors.foreground, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                Text("Foram 5 tentativas erradas. Você pode tentar de novo em:", color = colors.mutedForeground, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Text("%d:%02d".format(seconds / 60, seconds % 60), color = colors.foreground, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(24.dp))
                AppButton("Esqueci o PIN", variant = AppButtonVariant.Ghost, onClick = { confirmReset = true })
            }
            else -> Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(24.dp))
                LockBadge(Icons.Filled.Lock)
                Spacer(Modifier.height(20.dp))
                Text(
                    when {
                        resetting -> "Crie um PIN novo"
                        state.configured -> "Digite seu PIN"
                        else -> "Crie um PIN"
                    },
                    color = colors.foreground,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (unlocking) "Toque na tecla que tem cada número do seu PIN." else "Quatro números, usados em todos os seus aparelhos.",
                    color = colors.mutedForeground,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(28.dp))
                PinDots(count = if (unlocking) state.choices.size else state.pin.length, error = state.error != null)
                Box(modifier = Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                    when {
                        state.loading -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = colors.primary)
                        state.error != null -> Text(state.error, color = colors.destructive, fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 2)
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
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = colors.card,
            title = { Text("Esqueceu o PIN?", color = colors.foreground) },
            text = { Text("Sem o PIN não dá para abrir as pastas seguras. Para criar um novo, todas elas e os arquivos dentro serão apagados para sempre.", color = colors.mutedForeground) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    onPinChange("")
                    resetting = true
                }) { Text("Criar PIN novo", color = colors.destructive) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancelar", color = colors.mutedForeground) } }
        )
    }
}

@Composable
private fun LockBadge(icon: ImageVector) {
    val colors = FlesTheme.colors
    Box(
        modifier = Modifier.size(64.dp).clip(CircleShape).background(colors.primary.withAlpha(0.15f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, modifier = Modifier.size(28.dp), tint = colors.primary)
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
            .clip(RoundedCornerShape(FlesTheme.radius.x2l))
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
            .clip(RoundedCornerShape(FlesTheme.radius.x2l))
            .background(colors.muted.withAlpha(0.6f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = colors.foreground, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    }
}
