package com.archieapps.relay.data.repository

import com.archieapps.relay.data.local.SecureFolderStorage
import com.archieapps.relay.data.remote.ApiService
import com.archieapps.relay.data.remote.SecureFolderMetaResponse
import com.archieapps.relay.data.remote.SecurePinSetupRequest
import com.archieapps.relay.data.remote.SecurePinVerifyRequest
import com.archieapps.relay.data.remote.requireBody
import com.archieapps.relay.security.PIN_LENGTH
import com.archieapps.relay.security.PinLock
import com.archieapps.relay.security.PinPad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private const val HTTP_LOCKED = 423

class SecureFoldersRepository(
    private val apiService: ApiService,
    private val cryptoRepository: CryptoRepository,
    private val attachmentIo: AttachmentIo,
    private val storage: SecureFolderStorage
) {
    private val random = SecureRandom()
    private val _state = MutableStateFlow(SecureFolderSessionState())
    val state: StateFlow<SecureFolderSessionState> = _state

    suspend fun refreshMeta(): SecureFolderMetaResponse? {
        val local = storage.getMeta()
        if (local != null) {
            _state.value = _state.value.copy(configured = true)
        }
        return runCatching { apiService.secureMeta().requireBody() }
            .onSuccess { meta ->
                if (meta.configured) storage.saveMeta(meta)
                _state.value = _state.value.copy(configured = meta.configured)
                followServer(meta)
            }
            .getOrDefault(local)
    }

    suspend fun lockState(): PinLock = storage.getLock()

    private suspend fun followServer(meta: SecureFolderMetaResponse) {
        storage.saveLock(storage.getLock().withServer(meta.attemptsLeft, meta.lockedForSeconds, System.currentTimeMillis()))
    }

    private fun lockedError(lock: PinLock): IllegalStateException {
        val minutes = ((lock.lockedUntil - System.currentTimeMillis() + 59_999) / 60_000).coerceAtLeast(1)
        return IllegalStateException("Muitas tentativas erradas. Tente de novo em $minutes min.")
    }

    suspend fun setup(pin: String): SecureFolderMetaResponse {
        require(pin.matches(Regex("^[0-9]{4}$"))) { "Informe um PIN de 4 dígitos." }
        val request = buildSetupRequest(pin)
        val meta = apiService.setupSecurePin(request).requireBody()
        storage.saveMeta(meta)
        unlockWithMeta(pin, meta)
        return meta
    }

    suspend fun unlock(choices: List<String>) {
        require(choices.size == PIN_LENGTH) { "Informe um PIN de 4 dígitos." }
        val previous = storage.getLock()
        if (previous.isLocked(System.currentTimeMillis())) throw lockedError(previous)
        val meta = storage.getMeta()
            ?: runCatching { apiService.secureMeta().requireBody() }.getOrElse { throw IllegalStateException("Configuração segura indisponível offline.") }
        if (meta.keyEnvelope == null) {
            followServer(meta)
            throw storage.getLock().let { if (it.isLocked(System.currentTimeMillis())) lockedError(it) else IllegalStateException("Configuração segura incompleta.") }
        }
        storage.saveLock(previous.beforeAttempt(System.currentTimeMillis()))
        val candidates = PinPad.candidates(choices)
        val opened = withContext(Dispatchers.Default) {
            coroutineScope {
                candidates
                    .map { candidate -> async { runCatching { candidate to openKey(candidate, meta) } } }
                    .awaitAll()
            }
        }.firstNotNullOfOrNull { it.getOrNull() }
        if (opened == null) {
            storage.saveLock(storage.getLock().afterFailure(System.currentTimeMillis()))
            runCatching { apiService.verifySecurePin(SecurePinVerifyRequest(candidates.first())) }
            runCatching { apiService.secureMeta().requireBody() }.onSuccess { followServer(it) }
            val lock = storage.getLock()
            if (lock.isLocked(System.currentTimeMillis())) throw lockedError(lock)
            throw IllegalStateException(if (lock.attemptsLeft == 1) "PIN incorreto. Resta 1 tentativa." else "PIN incorreto. Restam ${lock.attemptsLeft} tentativas.")
        }
        val (pin, secureKey) = opened
        val refused = runCatching { apiService.verifySecurePin(SecurePinVerifyRequest(pin)) }.exceptionOrNull()
        if (refused is HttpException && refused.code() == HTTP_LOCKED) {
            runCatching { apiService.secureMeta().requireBody() }.onSuccess { followServer(it) }
            throw lockedError(storage.getLock())
        }
        storage.saveMeta(meta)
        storage.saveLock(PinLock())
        _state.value = SecureFolderSessionState(configured = true, unlocked = true, key = secureKey)
    }

    suspend fun reset(pin: String): SecureFolderMetaResponse {
        require(pin.matches(Regex("^[0-9]{4}$"))) { "Informe um PIN de 4 dígitos." }
        val request = buildSetupRequest(pin)
        val meta = apiService.resetSecurePin(request).requireBody()
        storage.clear()
        storage.saveMeta(meta)
        unlockWithMeta(pin, meta)
        return meta
    }

    fun lock() {
        attachmentIo.clearTemporaryCache()
        _state.value = _state.value.copy(unlocked = false, key = null)
    }

    fun secureKey(): ByteArray? = _state.value.key

    fun encryptString(value: String): String {
        val key = secureKey() ?: throw IllegalStateException("Pastas seguras bloqueadas.")
        return cryptoRepository.encryptStringWithKey(value, key, 2)
    }

    fun tryDecryptString(value: String?): String {
        val text = value.orEmpty()
        if (text.isBlank()) return text
        if (!cryptoRepository.looksLikeEnvelope(text)) return text
        val key = secureKey() ?: return ""
        return runCatching { cryptoRepository.decryptStringWithKey(text, key) }.getOrElse { "" }
    }

    fun tryDecryptStringOrNull(value: String?): String? {
        if (value == null) return null
        if (value.isBlank()) return value
        if (!cryptoRepository.looksLikeEnvelope(value)) return value
        val key = secureKey() ?: return null
        return runCatching { cryptoRepository.decryptStringWithKey(value, key) }.getOrNull()
    }

    private suspend fun buildSetupRequest(pin: String): SecurePinSetupRequest {
        val secureKey = ByteArray(32).also(random::nextBytes)
        val salt = ByteArray(16).also(random::nextBytes)
        val iterations = 200_000
        val wrappingKey = withContext(Dispatchers.Default) { deriveWrappingKey(pin, salt, iterations) }
        return SecurePinSetupRequest(
            pin = pin,
            keySalt = cryptoRepository.encodeBytes(salt),
            keyIterations = iterations,
            keyEnvelope = cryptoRepository.encryptEnvelope(secureKey, wrappingKey, 1),
            keyVersion = 1
        )
    }

    private suspend fun unlockWithMeta(pin: String, meta: SecureFolderMetaResponse) {
        val secureKey = withContext(Dispatchers.Default) { openKey(pin, meta) }
        _state.value = SecureFolderSessionState(configured = true, unlocked = true, key = secureKey)
    }

    private suspend fun openKey(pin: String, meta: SecureFolderMetaResponse): ByteArray {
        val salt = cryptoRepository.decodeBytes(meta.keySalt ?: throw IllegalStateException("Configuração segura incompleta."))
        val iterations = meta.keyIterations ?: throw IllegalStateException("Configuração segura incompleta.")
        val envelope = meta.keyEnvelope ?: throw IllegalStateException("Configuração segura incompleta.")
        return cryptoRepository.decryptEnvelope(envelope, deriveWrappingKey(pin, salt, iterations))
    }

    private suspend fun deriveWrappingKey(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val globalKey = cryptoRepository.getKey() ?: throw IllegalStateException("Chave E2EE não configurada.")
        val material = "$globalKey:$pin".toCharArray()
        val spec = PBEKeySpec(material, salt, iterations, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }
}

data class SecureFolderSessionState(
    val configured: Boolean = false,
    val unlocked: Boolean = false,
    val key: ByteArray? = null
)
