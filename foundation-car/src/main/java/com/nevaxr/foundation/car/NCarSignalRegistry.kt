package com.nevaxr.foundation.car

import java.util.IdentityHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** One registry per car. Construct before starting providers; access on the car's main dispatcher. */
class NCarSignalRegistry internal constructor(
  definitions: List<NCarSignal<*>>,
  service: NCarServiceBase,
  scope: CoroutineScope,
) {
  private val signals = definitions.filter { it.property.isSupported }.toList()
  val catalog: List<NCarSignalDescriptor> = signals.map { it.descriptor }
  val requiredPermissions: Set<String> =
    signals.flatMap { it.property.requiredPermissions.orEmpty() }.toSet()

  private var active = false
  private var closed = false
  private val jobs = mutableListOf<Job>()
  private val unavailableReasons = mutableMapOf<String, String>()
  private val samples = MutableStateFlow(signals.associate {
    it.key to it.unavailable("Car providers are stopped")
  })
  val state: StateFlow<Map<String, NCarSignalSample>> = samples.asStateFlow()

  init {
    require(definitions.map { it.key }.distinct().size == definitions.size) {
      "Signal keys must be unique within a car spec"
    }
    // Identity grouping avoids attaching one property handler per derived signal.
    val groups = IdentityHashMap<NCarProperty<*>, MutableList<NCarSignal<*>>>()
    signals.forEach { groups.getOrPut(it.property) { mutableListOf() }.add(it) }
    groups.values.forEach { group -> attach(group, service, scope) }
  }

  fun supports(key: String): Boolean = samples.value.containsKey(key)

  fun current(key: String): NCarSignalSample = samples.value[key] ?: unsupported(key)

  fun observe(key: String): Flow<NCarSignalSample> = state
    .map { it[key] ?: unsupported(key) }
    .distinctUntilChanged()

  /**
   * Complete scene snapshot for the requested keys, including missing-sensor availability flags.
   * Absent values must not be rendered when their :AVAILABLE flag is false. No fake zero is sent.
   * Consumers should collect this flow afresh when switching to a different car registry.
   */
  fun variables(keys: Set<String>): Flow<Map<String, NCarSignalValue>> {
    val requested = keys.toSet()
    require(requested.none { it.isBlank() || it.endsWith(":AVAILABLE") })
    return state.map { current ->
      buildMap {
        requested.forEach { key ->
          val sample = current[key]
          val available = sample?.status == NCarSignalStatus.AVAILABLE
          put("$key:AVAILABLE", NCarSignalValue.Boolean(available))
          if (available) put(key, requireNotNull(sample?.value))
        }
      }
    }.distinctUntilChanged()
  }

  internal fun setActive(value: Boolean) {
    if (closed) return
    active = value
    // Never replay values captured during a previous running session.
    samples.value = signals.associate {
      val reason = if (value) unavailableReasons[it.key] ?: "Waiting for a reading"
        else "Car providers are stopped"
      it.key to it.unavailable(reason)
    }
  }

  internal fun close() {
    setActive(false)
    closed = true
    jobs.forEach { it.cancel() }
    jobs.clear()
  }

  @Suppress("UNCHECKED_CAST")
  private fun attach(
    group: List<NCarSignal<*>>,
    service: NCarServiceBase,
    scope: CoroutineScope,
  ) {
    // All definitions in this identity group refer to the exact same typed property instance.
    val typed = group as List<NCarSignal<Any?>>
    val property = typed.first().property
    val rate = typed.maxOf { it.rate }
    try {
      val readings = property.subscribeReadings(service, rate)
      jobs += scope.launch(start = CoroutineStart.UNDISPATCHED) {
        readings.collect { reading ->
          typed.forEach { signal ->
            if (reading is NCarReading.Unavailable) unavailableReasons[signal.key] = reading.reason
            else unavailableReasons.remove(signal.key)
          }
          if (active && !closed) {
            // Publish all projections atomically (e.g. reset reverse speed with forward speed).
            samples.value = samples.value + typed.associate { it.key to it.project(reading) }
          }
        }
      }
    } catch (error: Exception) {
      if (error is CancellationException) throw error
      val reason = error.message ?: "Property subscription failed"
      typed.forEach { unavailableReasons[it.key] = reason }
      samples.value = samples.value + typed.associate { it.key to it.unavailable(reason) }
    }
  }

  private fun unsupported(key: String) =
    NCarSignalSample(key, NCarSignalStatus.UNSUPPORTED, reason = "Not declared by this car spec")
}
