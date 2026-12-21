package com.condohub.android.data.api

import com.condohub.android.domain.AppError
import com.condohub.android.domain.User
import com.condohub.android.domain.UserRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

internal class ApiUserRepository(
    private val api: CondoApi,
    private val session: ApiSession,
    private val onAuthenticated: suspend () -> Unit = {},
) : UserRepository {
    override suspend fun getCurrentUser() = api.record("users/me", map = JsonObject::toUser)

    override suspend fun signIn(email: String, password: String): User {
        val response = api.record("auth/login", "POST", buildJsonObject {
            put("email", email.trim())
            put("password", password)
        }, authenticated = false) {
            val profile = requireNotNull(it["user"]).jsonObject
            Triple(it.string("accessToken"), it.int("expiresIn"), profile.also { profile -> profile.toUser() })
        }
        val user = withContext(Dispatchers.IO) { session.save(response.first, response.second, response.third) }
        onAuthenticated()
        return user
    }

    override suspend fun signOut() = session.clear()

    override suspend fun updateProfile(user: User) = api.record("users/me", "PATCH", buildJsonObject {
        put("name", user.name)
        put("phone", user.phone)
        putNullable("avatar", user.avatar)
        put("isFaceIDEnabled", user.isFaceIDEnabled)
    }, map = JsonObject::toUser)

    override suspend fun enableFaceID(user: User) = api.record("users/me", "PATCH", buildJsonObject {
        put("isFaceIDEnabled", true)
    }, map = JsonObject::toUser)

    override suspend fun setPIN(user: User, pin: String) = user.copy(pin = pin)

    suspend fun restoreSession(): User? {
        val cached = withContext(Dispatchers.IO) { session.restore() } ?: return null
        return try {
            val profile = api.record("users/me") { it.also { profile -> profile.toUser() } }
            val user = withContext(Dispatchers.IO) { session.refreshProfile(cached.token, profile) }
            if (user != null) onAuthenticated()
            user
        } catch (_: AppError.Network) {
            cached.user.takeIf { session.token() == cached.token }
        } catch (_: AppError) {
            session.invalidate(cached.token)
            null
        }
    }
}
