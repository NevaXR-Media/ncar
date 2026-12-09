package com.nevaxr.foundation.car

import android.os.SystemClock
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONException
import org.json.JSONObject
import timber.log.Timber

/** One native reader per requested topic. All native lifecycle operations run in order off the UI thread. */
internal class NCarDdsProvider(
    val scope: CoroutineScope,
    fields: List<NCarDdsField>,
    private val transport: NCarDdsTransport,
) : NCarPropertyProvider {
    private val worker = Executors.newSingleThreadScheduledExecutor { task -> Thread(task, "ncar-dds") }
    private val states = fields.associateWith { MutableStateFlow<NCarReading<Float>>(NCarReading.Unavailable("Waiting for DDS")) }
    private val groups = fields.groupBy { it.topic }.mapValues { (_, list) -> list.groupBy { it.frame } }
    private val lastSeen = mutableMapOf<NCarDdsField, Long>()
    private var generation = 0L
    private var running = false
    private var released = false
    private var connection: NCarDdsConnection? = null
    private var watchdog: ScheduledFuture<*>? = null

    fun state(field: NCarDdsField): StateFlow<NCarReading<Float>> = states.getValue(field)

    override suspend fun start() = startAsync()
    @Synchronized private fun startAsync() {
        if (released || running) return
        running = true
        val session = ++generation
        worker.execute {
            if (!isCurrent(session)) return@execute
            try {
                val opened = transport.open()
                connection = opened
                for ((topic, frames) in groups) {
                    try {
                        if (!opened.subscribe(topic) { json -> receive(session, frames, json) })
                            Timber.w("DDS reader unavailable for %s", topic)
                    } catch (e: RuntimeException) {
                        Timber.w(e, "DDS reader unavailable for %s", topic)
                    }
                }
                watchdog = worker.scheduleWithFixedDelay({ expire(session) }, 250, 250, TimeUnit.MILLISECONDS)
            } catch (e: LinkageError) { Timber.w(e, "DDS runtime unavailable") }
              catch (e: Exception) { Timber.w(e, "DDS subscription unavailable") }
        }
    }
    @Synchronized private fun isCurrent(session: Long) = running && generation == session

    @Synchronized private fun receive(session: Long, frames: Map<String,List<NCarDdsField>>, json: String) {
        if (!running || generation != session) return
        val root = try { JSONObject(json) } catch (_: JSONException) { return }
        val now = SystemClock.elapsedRealtime()
        for ((frame, fields) in frames) {
            val data = root.optJSONObject(frame) ?: continue
            for (field in fields) {
                val value = field.decode(data)
                if (value == null) {
                    lastSeen.remove(field)
                    states.getValue(field).value = NCarReading.Unavailable("Invalid DDS reading")
                } else {
                    lastSeen[field] = now
                    states.getValue(field).value = NCarReading.Available(value, NCarReadingSource.VEHICLE)
                }
            }
        }
    }
    @Synchronized private fun expire(session: Long) {
        if (generation != session) return
        val now = SystemClock.elapsedRealtime()
        lastSeen.entries.removeAll { (field, timestamp) ->
            (now - timestamp >= field.timeoutMs).also { expired ->
                if (expired) states.getValue(field).value = NCarReading.Unavailable("Stale DDS reading")
            }
        }
    }
    @Synchronized override fun stop() {
        if (!running) return
        running = false
        generation++
        lastSeen.clear()
        states.values.forEach { it.value = NCarReading.Unavailable("DDS stopped") }
        worker.execute {
            watchdog?.cancel(false)
            watchdog = null
            connection?.let { opened ->
                connection = null
                try { opened.close() } catch (e: RuntimeException) { Timber.w(e, "DDS close failed") }
            }
        }
    }
    @Synchronized override fun release() {
        if (released) return
        stop()
        released = true
        worker.shutdown()
    }
}
