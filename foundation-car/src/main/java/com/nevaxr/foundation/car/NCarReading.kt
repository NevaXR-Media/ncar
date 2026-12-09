package com.nevaxr.foundation.car

/** A real observation, separate from a legacy UI property's initial/default value. */
sealed interface NCarReading<out T> {
  data class Available<T>(
    val value: T,
    val source: NCarReadingSource,
    /** Receipt time in Unix epoch milliseconds, not the vehicle's monotonic sensor timestamp. */
    val receivedAtMillis: Long = System.currentTimeMillis(),
  ) : NCarReading<T>

  data class Unavailable(val reason: String) : NCarReading<Nothing>
}

enum class NCarReadingSource { VEHICLE, DEMO, CONSTANT }
