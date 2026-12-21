package com.condohub.android.data.api

import com.condohub.android.domain.AppError
import com.condohub.android.domain.User
import kotlinx.serialization.json.JsonObject
import java.time.Clock
import java.time.Instant

internal data class SavedSession(val token: String, val expiresAt: Instant, val profile: JsonObject) {
    val user: User = profile.toUser()
}

internal interface SessionStorage {
    fun read(): SavedSession?
    fun write(session: SavedSession)
    fun clear()
}

internal class ApiSession(private val storage: SessionStorage, private val clock: Clock) {
    private var current: SavedSession? = null
    var onInvalidated: () -> Unit = {}

    @Synchronized
    fun restore(): SavedSession? {
        val saved = storage.read() ?: return null
        if (!saved.expiresAt.isAfter(clock.instant())) {
            storage.clear()
            return null
        }
        current = saved
        return saved
    }

    @Synchronized
    fun save(token: String, lifetime: Int, profile: JsonObject): User {
        require(token.isNotBlank() && lifetime > 0)
        val session = SavedSession(token, clock.instant().plusSeconds(lifetime.toLong()), profile)
        storage.write(session)
        current = session
        return session.user
    }

    @Synchronized
    fun refreshProfile(token: String, profile: JsonObject): User? {
        val session = current ?: return null
        if (session.token != token || token() == null) return null
        val refreshed = session.copy(profile = profile)
        try {
            storage.write(refreshed)
        } catch (_: AppError.Data) {
            // Use the validated profile for this session even if it could not be saved.
        }
        current = refreshed
        return refreshed.user
    }

    @Synchronized
    fun token(): String? {
        val session = current ?: return null
        if (!session.expiresAt.isAfter(clock.instant())) {
            invalidate(session.token)
            return null
        }
        return session.token
    }

    @Synchronized
    fun user(): User = current?.user ?: throw AppError.Authentication("Sessão ausente.")

    @Synchronized
    fun invalidate(token: String) {
        if (token == current?.token) clear()
    }

    @Synchronized
    fun clear() {
        storage.clear()
        current = null
        onInvalidated()
    }
}
