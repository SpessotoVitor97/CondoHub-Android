package com.condohub.android.data.api

import com.condohub.android.domain.AppError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.time.DateTimeException
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class CondoApi(
    baseUrl: String,
    private val token: () -> String? = { null },
    private val unauthorized: (String) -> Unit = {},
) {
    val origin = baseUrl.trimEnd('/')
    private val base = origin.toHttpUrlOrNull()?.takeUnless {
        it.username.isNotEmpty() || it.password.isNotEmpty() || it.query != null || it.fragment != null
    }
    private val http = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectionPool(ConnectionPool(5, 3, TimeUnit.SECONDS))
        .retryOnConnectionFailure(false)
        .build()
    private val readHttp = http.newBuilder().retryOnConnectionFailure(true).build()

    suspend fun <T> list(path: String, map: (JsonObject) -> T): List<T> = buildList {
        val limit = 100
        val separator = if ('?' in path) '&' else '?'
        for (offset in 0..100_000 step limit) {
            val page = decode {
                (request("$path${separator}limit=$limit&offset=$offset") as JsonArray).map { map(it.jsonObject) }
            }
            addAll(page)
            if (page.size < limit) return@buildList
        }
        throw AppError.Data("A lista excede o limite de consulta.")
    }

    suspend fun <T> record(
        path: String,
        method: String = "GET",
        body: JsonObject? = null,
        authenticated: Boolean = true,
        map: (JsonObject) -> T,
    ): T = decode { map(requireNotNull(request(path, method, body, authenticated)).jsonObject) }

    suspend fun change(path: String, method: String, body: JsonObject? = null) {
        request(path, method, body)
    }

    suspend fun <T> reservationAvailability(query: String, map: (JsonObject) -> T): List<T>? {
        val response = request("reservations/availability?$query", allowLegacyAvailability = true) ?: return null
        return decode {
            val slots = if (response is JsonArray) response else with(response.jsonObject) {
                (get("bookedSlots") ?: get("slots"))?.jsonArray ?: JsonArray(emptyList())
            }
            slots.map { map(it.jsonObject) }
        }
    }

    suspend fun facilityTimeZone(): ZoneId? {
        val response = request("condo/settings", allowUnavailableSettings = true) ?: return null
        val zone = decode { response.jsonObject.optional("timeZone") } ?: return null
        return try {
            ZoneId.of(zone)
        } catch (_: DateTimeException) {
            null
        }
    }

    private suspend fun request(
        path: String,
        method: String = "GET",
        body: JsonObject? = null,
        authenticated: Boolean = true,
        allowLegacyAvailability: Boolean = false,
        allowUnavailableSettings: Boolean = false,
    ): JsonElement? {
        val url = base?.resolve("${origin}/api/v1/$path") ?: throw AppError.Network("Endereço da API não configurado.")
        val bearer = if (authenticated) token() ?: throw AppError.Authentication("Sessão ausente.") else null
        val requestBody = body?.toString()?.toRequestBody(jsonMediaType)
            ?: if (method == "PUT") "".toRequestBody() else null
        val request = Request.Builder().url(url).method(method, requestBody).header("Accept", "application/json")
        if (bearer != null) request.header("Authorization", "Bearer $bearer")

        val (status, payload) = send(request.build())
        if (allowLegacyAvailability && (status == 404 || (status == 400 && isLegacyReservationItemError(payload)))) return null
        if (allowUnavailableSettings && (status == 403 || status == 404)) return null
        return when (status) {
            204 -> null
            in 200..299 -> decode { Json.parseToJsonElement(payload) }
            400, 422 -> throw AppError.Validation("Os dados não foram aceitos pelo servidor.")
            401 -> {
                bearer?.let(unauthorized)
                throw AppError.Authentication(if (authenticated) "Sessão encerrada." else "Credenciais inválidas.")
            }
            403 -> throw AppError.Data("Esta operação não está disponível para sua conta.")
            404 -> throw AppError.Data("Registro não encontrado.")
            409 -> throw AppError.Validation("A operação conflita com um registro existente.")
            429 -> throw AppError.Network("Muitas solicitações. Tente novamente em instantes.")
            else -> throw AppError.Network("Servidor indisponível (HTTP $status).")
        }
    }

    private fun isLegacyReservationItemError(payload: String) = runCatching {
        val details = Json.parseToJsonElement(payload).jsonObject["details"]?.jsonArray
        val detail = details?.singleOrNull()?.jsonObject
        detail?.get("path")?.jsonArray?.isEmpty() == true &&
            detail["message"]?.jsonPrimitive?.content == "Invalid UUID"
    }.getOrDefault(false)

    private suspend fun send(request: Request): Pair<Int, String> = suspendCancellableCoroutine { continuation ->
        val call = (if (request.method == "GET") readHttp else http).newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(AppError.Network("Não foi possível conectar ao servidor."))
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val result = response.use { it.code to it.body?.string().orEmpty() }
                    continuation.resume(result)
                } catch (_: IOException) {
                    continuation.resumeWithException(AppError.Network("Não foi possível ler a resposta do servidor."))
                }
            }
        })
    }

    private inline fun <T> decode(block: () -> T): T = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: IllegalArgumentException) {
        throw AppError.Data("Resposta inválida do servidor.")
    } catch (_: IllegalStateException) {
        throw AppError.Data("Resposta inválida do servidor.")
    } catch (_: java.time.DateTimeException) {
        throw AppError.Data("Data inválida na resposta do servidor.")
    } catch (_: NoSuchElementException) {
        throw AppError.Data("Resposta incompleta do servidor.")
    }

    private companion object {
        val jsonMediaType = "application/json".toMediaType()
    }
}
