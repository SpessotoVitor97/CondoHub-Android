package com.condohub.android.data.api

import com.condohub.android.domain.AppError
import com.condohub.android.domain.UserRole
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
import okhttp3.Headers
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
        var offset = 0
        while (offset <= 100_000) {
            val response = request("$path${separator}limit=$limit&offset=$offset")
            val page = decode {
                requireNotNull(response.body).jsonArray.map { map(it.jsonObject) }
            }
            addAll(page)
            val next = response.headers["X-Next-Offset"]?.toIntOrNull()
            val more = response.headers["X-Has-More"]?.toBooleanStrictOrNull() ?: (next != null || page.size >= limit)
            if (!more) return@buildList
            val nextOffset = next ?: (offset + limit)
            if (nextOffset <= offset) throw AppError.Data("Paginação inválida na resposta do servidor.")
            offset = nextOffset
        }
        throw AppError.Data("A lista excede o limite de consulta.")
    }

    suspend fun <T> record(
        path: String,
        method: String = "GET",
        body: JsonObject? = null,
        authenticated: Boolean = true,
        map: (JsonObject) -> T,
    ): T = decode { map(requireNotNull(request(path, method, body, authenticated).body).jsonObject) }

    suspend fun change(path: String, method: String, body: JsonObject? = null) {
        request(path, method, body)
    }

    suspend fun <T> reservationAvailability(query: String, map: (JsonObject) -> T): List<T>? {
        val response = request("reservations/availability?$query", allowLegacyAvailability = true).body ?: return null
        return decode {
            val slots = if (response is JsonArray) response else with(response.jsonObject) {
                (get("bookedSlots") ?: get("slots"))?.jsonArray ?: JsonArray(emptyList())
            }
            slots.map { map(it.jsonObject) }
        }
    }

    suspend fun facilityTimeZone(role: UserRole): ZoneId? {
        val response = request("condo/settings", allowForbidden = role == UserRole.RESIDENT, allowNotFound = true).body
            ?: return null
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
        allowForbidden: Boolean = false,
        allowNotFound: Boolean = false,
    ): ApiResponse {
        val url = base?.resolve("${origin}/api/v1/$path") ?: throw AppError.Network("Endereço da API não configurado.")
        val bearer = if (authenticated) token() ?: throw AppError.Authentication("Sessão ausente.") else null
        val requestBody = body?.toString()?.toRequestBody(jsonMediaType)
            ?: if (method == "PUT") "".toRequestBody() else null
        val request = Request.Builder().url(url).method(method, requestBody).header("Accept", "application/json")
        if (bearer != null) request.header("Authorization", "Bearer $bearer")

        val (status, payload, headers) = send(request.build())
        if (allowLegacyAvailability && (status == 404 || (status == 400 && isLegacyReservationItemError(payload)))) {
            return ApiResponse(null, headers)
        }
        val result = when (status) {
            204 -> null
            in 200..299 -> decode { Json.parseToJsonElement(payload) }
            400, 422 -> throw AppError.Validation("Os dados não foram aceitos pelo servidor.")
            401 -> {
                bearer?.let(unauthorized)
                throw AppError.Authentication(if (authenticated) "Sessão encerrada." else "Credenciais inválidas.")
            }
            402 -> throw AppError.Validation("Pagamento simulado recusado. Nenhuma cobrança foi realizada.")
            403 -> if (allowForbidden) null else throw AppError.Data("Esta operação não está disponível para sua conta.")
            404 -> if (allowNotFound) null else throw AppError.Data("Registro não encontrado.")
            409 -> throw AppError.Validation(conflictMessage(payload))
            429 -> throw AppError.Network("Muitas solicitações. Tente novamente em instantes.")
            else -> throw AppError.Network("Servidor indisponível (HTTP $status).")
        }
        return ApiResponse(result, headers)
    }

    private fun conflictMessage(payload: String) = when (runCatching {
        Json.parseToJsonElement(payload).jsonObject.optional("code")
    }.getOrNull()) {
        "RESERVATION_OVERLAP" -> "O horário selecionado não está disponível."
        "RESERVATION_INVALID_TRANSITION" -> "Não é possível alterar uma reserva neste estado."
        "VISITOR_WINDOW_LOCKED" -> "Só é possível reagendar visitas pendentes que ainda não começaram."
        "VISITOR_INVALID_TRANSITION" -> "Não é possível alterar uma visita neste estado."
        "MAINTENANCE_INVALID_TRANSITION" -> "Não é possível alterar uma solicitação neste estado."
        "DELIVERY_INVALID_TRANSITION" -> "Uma encomenda retirada não pode ser reaberta."
        "DELIVERY_NOT_READY" -> "A encomenda ainda não está disponível para retirada."
        "PAYMENT_ALREADY_RECORDED" -> "Um pagamento registrado não pode ser alterado."
        "PAYMENT_NOT_PAYABLE", "PAYMENT_INVALID_TRANSITION" -> "Este pagamento não está disponível para quitação."
        else -> "A operação conflita com um registro existente."
    }

    private fun isLegacyReservationItemError(payload: String) = runCatching {
        val details = Json.parseToJsonElement(payload).jsonObject["details"]?.jsonArray
        val detail = details?.singleOrNull()?.jsonObject
        detail?.get("path")?.jsonArray?.isEmpty() == true &&
            detail["message"]?.jsonPrimitive?.content == "Invalid UUID"
    }.getOrDefault(false)

    private data class ApiResponse(val body: JsonElement?, val headers: Headers)

    private suspend fun send(request: Request): Triple<Int, String, Headers> = suspendCancellableCoroutine { continuation ->
        val call = (if (request.method == "GET") readHttp else http).newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(AppError.Network("Não foi possível conectar ao servidor."))
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val result = response.use { Triple(it.code, it.body?.string().orEmpty(), it.headers) }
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
