package com.archieapps.relay.share

import com.archieapps.relay.ui.model.shareDestinations
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.archieapps.relay.data.repository.ChannelsRepository
import com.archieapps.relay.data.repository.MessagesRepository
import com.archieapps.relay.data.repository.SecureFoldersRepository
import com.archieapps.relay.ui.model.Channel
import com.archieapps.relay.ui.model.PendingAttachment
import com.archieapps.relay.ui.viewmodel.SharePayload
import com.archieapps.relay.ui.viewmodel.userMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val COMPUTER_FOLDER_NAME = "Para o PC"

fun findComputerFolder(channels: List<Channel>): Channel? =
    channels.filter { !it.isSecure && it.name.trim().equals(COMPUTER_FOLDER_NAME, ignoreCase = true) }.minByOrNull { if (it.parentId == null) 0 else 1 }

class ShareTargetViewModel(
    private val channelsRepository: ChannelsRepository,
    private val messagesRepository: MessagesRepository,
    private val secureFoldersRepository: SecureFoldersRepository
) : ViewModel() {

    private var payload: SharePayload? = null
    private val _state = MutableStateFlow(ShareTargetUiState())
    val state: StateFlow<ShareTargetUiState> = _state.asStateFlow()

    fun setPayload(value: SharePayload) {
        payload = value
        _state.update {
            it.copy(
                summary = value.summary(),
                attachmentsPreview = value.attachments,
                error = null,
                toast = null,
                sending = false
            )
        }
        load()
    }

    fun onQueryChange(value: String) {
        _state.update { it.copy(query = value) }
        load()
    }

    fun sendTo(channelId: String, onDone: () -> Unit) {
        val current = payload ?: return
        if (_state.value.sending) return
        viewModelScope.launch {
            _state.update { it.copy(sending = true, toast = "Enviando...", error = null) }
            runCatching {
                messagesRepository.send(
                    folderId = channelId,
                    content = current.content(),
                    attachments = current.attachments
                )
            }.onSuccess {
                _state.update { it.copy(sending = false, toast = "Enviado!") }
                onDone()
            }.onFailure { error ->
                _state.update { it.copy(sending = false, toast = null, error = error.userMessage()) }
            }
        }
    }

    fun sendToComputer(onDone: () -> Unit) {
        viewModelScope.launch {
            runCatching {
                val channels = channelsRepository.getChannels()
                (findComputerFolder(channels) ?: channelsRepository.createChannel(COMPUTER_FOLDER_NAME, "Inbox", "#3390ec")).id
            }.onSuccess { sendTo(it, onDone) }
                .onFailure { error -> _state.update { it.copy(error = error.userMessage()) } }
        }
    }

    private fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching {
                val query = _state.value.query
                val normal = channelsRepository.getChannels()
                val secure = if (secureFoldersRepository.state.value.unlocked) {
                    channelsRepository.getSecureChannels()
                } else {
                    emptyList()
                }
                shareDestinations(normal + secure, query)
            }.onSuccess { channels ->
                _state.update { it.copy(channels = channels, loading = false) }
            }.onFailure { error ->
                _state.update { it.copy(loading = false, error = error.userMessage()) }
            }
        }
    }
}

data class ShareTargetUiState(
    val channels: List<Channel> = emptyList(),
    val query: String = "",
    val summary: String = "Conteúdo compartilhado",
    val attachmentsPreview: List<PendingAttachment> = emptyList(),
    val toast: String? = null,
    val loading: Boolean = true,
    val sending: Boolean = false,
    val error: String? = null
)
