package com.condohub.android.data.api

import com.condohub.android.domain.AppError
import kotlinx.coroutines.CancellationException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicReference

internal class FacilityTimeZone(
    private val fetch: suspend () -> ZoneId?,
    private val fallback: ZoneId,
) {
    private val resolved = AtomicReference<ZoneId?>(null)

    fun current(): ZoneId = resolved.get() ?: fallback

    suspend fun refresh(): ZoneId {
        val zone = try {
            fetch()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: AppError.Network) {
            null
        } catch (_: AppError.Data) {
            null
        }
        resolved.set(zone)
        return zone ?: fallback
    }

    fun clear() {
        resolved.set(null)
    }
}

internal class FacilityClock(
    private val base: Clock,
    private val zoneProvider: () -> ZoneId,
) : Clock() {
    override fun getZone(): ZoneId = zoneProvider()
    override fun withZone(zone: ZoneId): Clock = base.withZone(zone)
    override fun instant(): Instant = base.instant()
}
