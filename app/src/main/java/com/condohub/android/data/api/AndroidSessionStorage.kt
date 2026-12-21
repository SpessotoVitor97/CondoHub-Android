package com.condohub.android.data.api

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.condohub.android.domain.AppError
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class AndroidSessionStorage(context: Context, private val origin: String) : SessionStorage {
    private val preferences = context.getSharedPreferences("condohub_api_session", Context.MODE_PRIVATE)

    override fun read(): SavedSession? {
        val saved = preferences.getString("session", null) ?: return null
        return try {
            val (nonce, ciphertext) = saved.split(':', limit = 2).map(Base64.getDecoder()::decode)
            val key = existingKey() ?: error("Missing session key")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, nonce))
            cipher.updateAAD(origin.encodeToByteArray())
            val data = Json.parseToJsonElement(cipher.doFinal(ciphertext).decodeToString()).jsonObject
            SavedSession(data.string("token"), data.instant("expiresAt"), data.getValue("profile").jsonObject)
        } catch (_: Exception) {
            clear()
            null
        }
    }

    override fun write(session: SavedSession) {
        try {
            val key = existingKey() ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                init(
                    KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build(),
                )
                generateKey()
            }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            cipher.updateAAD(origin.encodeToByteArray())
            val plaintext = buildJsonObject {
                put("token", session.token)
                put("expiresAt", session.expiresAt.toString())
                put("profile", session.profile)
            }
            val encoder = Base64.getEncoder()
            val nonce = encoder.encodeToString(cipher.iv)
            val ciphertext = encoder.encodeToString(cipher.doFinal(plaintext.toString().encodeToByteArray()))
            check(preferences.edit().putString("session", "$nonce:$ciphertext").commit())
        } catch (_: Exception) {
            throw AppError.Data("Não foi possível salvar a sessão no dispositivo.")
        }
    }

    override fun clear() {
        preferences.edit().remove("session").apply()
    }

    private fun existingKey() = KeyStore.getInstance("AndroidKeyStore").run {
        load(null)
        getKey(alias, null) as? SecretKey
    }

    private companion object {
        const val alias = "condohub_api_session"
    }
}
