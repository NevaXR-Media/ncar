package com.nevaxr.foundation.car

import kotlinx.coroutines.CancellationException

/** Portable values. Arrays retain their descriptor's element ordering. */
sealed interface NCarSignalValue {
  data class Number(val value: Float) : NCarSignalValue {
    init { require(value.isFinite()) { "Signal numbers must be finite" } }
  }
  data class Boolean(val value: kotlin.Boolean) : NCarSignalValue
  data class Text(val value: String) : NCarSignalValue
  data class Numbers(val value: List<Float>) : NCarSignalValue {
    init { require(value.all { it.isFinite() }) { "Signal numbers must be finite" } }
  }
  data class Booleans(val value: List<kotlin.Boolean>) : NCarSignalValue
}

enum class NCarSignalType { NUMBER, BOOLEAN, TEXT, NUMBERS, BOOLEANS }
enum class NCarSignalStatus { UNSUPPORTED, UNAVAILABLE, AVAILABLE }

data class NCarSignalDescriptor(
  val key: String,
  val type: NCarSignalType,
  val unit: String? = null,
  val range: ClosedFloatingPointRange<Float>? = null,
  val choices: List<String> = emptyList(),
  val elements: List<String> = emptyList(),
) {
  init {
    require(key.isNotBlank() && !key.endsWith(":AVAILABLE")) {
      "Signal keys must be nonblank and cannot use the reserved :AVAILABLE suffix"
    }
    range?.let {
      require(it.start.isFinite() && it.endInclusive.isFinite() && it.start < it.endInclusive)
    }
  }

  val availabilityKey: String get() = "$key:AVAILABLE"
}

/** Parse a scalar editor value using the same descriptor that declares the vehicle signal. */
fun NCarSignalDescriptor.parseScalar(raw: String): NCarSignalValue? = when (type) {
  NCarSignalType.NUMBER -> raw.toFloatOrNull()
    ?.takeIf { it.isFinite() && (range == null || it in range) }
    ?.let { NCarSignalValue.Number(it) }
  NCarSignalType.BOOLEAN -> raw.toBooleanStrictOrNull()?.let { NCarSignalValue.Boolean(it) }
  NCarSignalType.TEXT -> raw.takeIf { choices.isEmpty() || it in choices }?.let { NCarSignalValue.Text(it) }
  NCarSignalType.NUMBERS, NCarSignalType.BOOLEANS -> null
}

data class NCarSignalSample(
  val key: String,
  val status: NCarSignalStatus,
  val value: NCarSignalValue? = null,
  val source: NCarReadingSource? = null,
  val receivedAtMillis: Long? = null,
  val reason: String? = null,
) {
  init {
    require((status == NCarSignalStatus.AVAILABLE) == (value != null))
  }
}

/** Binds an existing typed property to one portable, discoverable signal. */
class NCarSignal<T>(
  val descriptor: NCarSignalDescriptor,
  val property: NCarProperty<T>,
  val rate: NSensorRate = NSensorRate.OnChange,
  private val transform: (T) -> NCarSignalValue,
) {
  val key: String get() = descriptor.key

  internal fun project(reading: NCarReading<T>): NCarSignalSample = when (reading) {
    is NCarReading.Unavailable -> unavailable(reading.reason)
    is NCarReading.Available -> try {
      val value = transform(reading.value)
      val type = when (value) {
        is NCarSignalValue.Number -> NCarSignalType.NUMBER
        is NCarSignalValue.Boolean -> NCarSignalType.BOOLEAN
        is NCarSignalValue.Text -> NCarSignalType.TEXT
        is NCarSignalValue.Numbers -> NCarSignalType.NUMBERS
        is NCarSignalValue.Booleans -> NCarSignalType.BOOLEANS
      }
      require(type == descriptor.type) { "Value does not match descriptor type" }
      if (value is NCarSignalValue.Text && descriptor.choices.isNotEmpty()) {
        require(value.value in descriptor.choices) { "Value is not a declared choice" }
      }
      val count = when (value) {
        is NCarSignalValue.Numbers -> value.value.size
        is NCarSignalValue.Booleans -> value.value.size
        else -> null
      }
      require(descriptor.elements.isEmpty() || count == descriptor.elements.size) {
        "Array does not match descriptor element order"
      }
      NCarSignalSample(key, NCarSignalStatus.AVAILABLE, value, reading.source,
        reading.receivedAtMillis)
    } catch (error: Exception) {
      if (error is CancellationException) throw error
      unavailable(error.message ?: "Signal conversion failed")
    }
  }

  internal fun unavailable(reason: String) =
    NCarSignalSample(key, NCarSignalStatus.UNAVAILABLE, reason = reason)
}
