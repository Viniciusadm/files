package com.archieapps.relay.share

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.archieapps.relay.FlesApp
import com.archieapps.relay.MainActivity
import com.archieapps.relay.di.AppContainer
import com.archieapps.relay.ui.components.EmptyState
import com.archieapps.relay.ui.components.LoadingState
import com.archieapps.relay.ui.screens.ShareTargetScreen
import com.archieapps.relay.ui.theme.FlesTheme
import com.archieapps.relay.ui.viewmodel.SharePayload

class ShareTargetActivity : ComponentActivity() {

    private val viewModel by lazy {
        val container = appContainer()
        ShareTargetViewModel(
            channelsRepository = container.channelsRepository,
            messagesRepository = container.messagesRepository,
            secureFoldersRepository = container.secureFoldersRepository
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val payload = parsePayload(intent)
        if (payload == null) {
            Toast.makeText(this, "Nada para compartilhar.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        setContent {
            FlesTheme {
                var authChecked by remember { mutableStateOf<Boolean?>(null) }
                LaunchedEffect(Unit) {
                    val token = appContainer().authRepository.getSavedToken()
                    authChecked = !token.isNullOrBlank()
                    if (authChecked == true) {
                        viewModel.setPayload(payload)
                        if (savedInstanceState == null && isComputerTarget(intent)) sendToComputer()
                    }
                }
                when (authChecked) {
                    null -> LoadingBox()
                    false -> NotAuthenticatedScreen(
                        onOpenApp = {
                            startActivity(Intent(this, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            })
                            finish()
                        },
                        onClose = ::finish
                    )
                    true -> {
                        val state by viewModel.state.collectAsState()
                        ShareTargetScreen(
                            state = state,
                            onQueryChange = viewModel::onQueryChange,
                            onSendToComputer = ::sendToComputer,
                            onSend = { channelId ->
                                viewModel.sendTo(channelId) { finish() }
                            },
                            onClose = ::finish
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val payload = parsePayload(intent) ?: return
        viewModel.setPayload(payload)
        if (isComputerTarget(intent)) sendToComputer()
    }

    private fun isComputerTarget(source: Intent?): Boolean = source?.component?.className?.endsWith(".SendToComputerActivity") == true

    private fun sendToComputer() {
        viewModel.sendToComputer {
            Toast.makeText(applicationContext, "Enviando para o PC", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun parsePayload(source: Intent?): SharePayload? {
        return SharePayload.fromIntent(source, appContainer().attachmentIo)
    }

    private fun appContainer(): AppContainer = (application as FlesApp).container
}

@Composable
private fun LoadingBox() {
    LoadingState(modifier = Modifier.fillMaxSize().background(FlesTheme.colors.background))
}

@Composable
private fun NotAuthenticatedScreen(onOpenApp: () -> Unit, onClose: () -> Unit) {
    EmptyState(
        title = "Faça login para compartilhar",
        description = "Abra o app e entre na sua conta para receber arquivos compartilhados.",
        modifier = Modifier.fillMaxSize().background(FlesTheme.colors.background).safeDrawingPadding(),
        icon = Icons.Filled.Lock,
        tone = FlesTheme.colors.tones.blue,
        actionLabel = "Abrir o app",
        onAction = onOpenApp,
        secondaryLabel = "Fechar",
        onSecondary = onClose
    )
}
