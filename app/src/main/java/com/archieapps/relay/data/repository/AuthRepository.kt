package com.archieapps.relay.data.repository

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.archieapps.relay.data.local.TokenStorage
import com.archieapps.relay.data.local.db.FlesDatabase
import com.archieapps.relay.data.local.db.SessionEntity
import com.archieapps.relay.data.local.db.UserEntity
import com.archieapps.relay.data.local.db.nowMs
import com.archieapps.relay.data.remote.ApiService
import com.archieapps.relay.data.remote.LoginRequest
import com.archieapps.relay.data.remote.LoginResponse
import com.archieapps.relay.data.remote.requireBody
import com.archieapps.relay.ui.model.User

class AuthRepository(
    private val apiService: ApiService,
    private val tokenStorage: TokenStorage,
    private val database: FlesDatabase,
    private val secureFoldersRepository: SecureFoldersRepository,
    private val cryptoRepository: CryptoRepository
) {
    suspend fun login(email: String, password: String): LoginResponse {
        val response = apiService.login(LoginRequest(email, password)).requireBody()
        response.user?.let { user ->
            val previous = database.userDao().current()
            if (previous != null && !isSameAccount(previous, user.id, user.email)) clearLocalData()
        }
        tokenStorage.setToken(response.token)
        response.user?.let { user ->
            val now = nowMs()
            val localId = user.id ?: user.email
            database.userDao().upsert(UserEntity(localId, user.id, user.name, user.email, now))
            database.sessionDao().upsert(SessionEntity("current", localId, now, now))
        }
        return response
    }

    suspend fun logout() {
        secureFoldersRepository.lock()
        if (!tokenStorage.getToken().isNullOrBlank()) {
            runCatching { apiService.logout() }
        }
        tokenStorage.clearToken()
        clearLocalData()
        cryptoRepository.clearKey()
    }

    suspend fun expireSession() {
        secureFoldersRepository.lock()
        tokenStorage.clearToken()
    }

    private suspend fun clearLocalData() = withContext(Dispatchers.IO) { database.clearAllTables() }

    suspend fun getSavedToken(): String? {
        return tokenStorage.getToken()
    }

    suspend fun cachedUser(): User? {
        val user = database.userDao().current() ?: return null
        return User(id = user.remoteId?.toLongOrNull() ?: 0L, name = user.name, email = user.email)
    }

    suspend fun me(): User {
        val response = apiService.me().requireBody()
        val now = nowMs()
        val localId = response.id ?: response.email
        database.userDao().upsert(UserEntity(localId, response.id, response.name, response.email, now))
        database.sessionDao().upsert(SessionEntity("current", localId, now, now))
        return User(
            id = response.id?.toLongOrNull() ?: 0L,
            name = response.name,
            email = response.email
        )
    }
}

fun isSameAccount(previous: UserEntity, remoteId: String?, email: String): Boolean =
    if (previous.remoteId != null && remoteId != null) previous.remoteId == remoteId
    else previous.email.equals(email, ignoreCase = true)
