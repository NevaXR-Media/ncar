package com.nevaxr.foundation.car

import com.nevaxr.foundation.car.device.NCarDoorState
import kotlin.math.abs

private val wheelPositions = listOf("FRONT_LEFT", "FRONT_RIGHT", "BACK_LEFT", "BACK_RIGHT")

/** Standard bridge definitions are Kotlin data; each spec may replace or extend this list. */
fun NCarSpecGeneric.standardSignals(): List<NCarSignal<*>> = buildList {
  val keys = signalKeys
  if (speed.isSupported) {
    val bounds = speedRange.convert(UnitSpeed.metersPerSecond)
    require(bounds.start >= 0f && bounds.endInclusive > bounds.start)
    val maxKmh = speedRange.convert(UnitSpeed.kilometersPerHour).endInclusive
    fun normalized(value: Float): Float =
      ((value - bounds.start) / (bounds.endInclusive - bounds.start)).coerceIn(0f, 1f)
    fun speedSignal(
      key: String,
      unit: String?,
      range: ClosedFloatingPointRange<Float>,
      value: (Float) -> Float,
    ) = NCarSignal(
      descriptor = NCarSignalDescriptor(key, NCarSignalType.NUMBER, unit, range),
      property = speed,
      rate = NSensorRate.UI,
    ) { measurement ->
      NCarSignalValue.Number(value(measurement.convert(UnitSpeed.metersPerSecond).value))
    }
    add(speedSignal(keys.speed, "KMH", 0f..maxKmh) {
      UnitSpeed.metersPerSecond.convert(it.coerceAtLeast(0f), UnitSpeed.kilometersPerHour)
    })
    add(speedSignal(keys.reverseSpeed, "KMH", 0f..maxKmh) {
      UnitSpeed.metersPerSecond.convert((-it).coerceAtLeast(0f), UnitSpeed.kilometersPerHour)
    })
    add(speedSignal(keys.speedNormalized, null, 0f..1f) { normalized(it.coerceAtLeast(0f)) })
    add(speedSignal(keys.reverseSpeedNormalized, null, 0f..1f) {
      normalized((-it).coerceAtLeast(0f))
    })
    add(speedSignal(keys.speedGeneric, null, 0f..1f) { normalized(abs(it)) })
  }
  add(NCarSignal(
    NCarSignalDescriptor(keys.gear, NCarSignalType.TEXT,
      choices = listOf("PARK", "REVERSE", "NEUTRAL", "DRIVE")),
    gear,
  ) { value -> NCarSignalValue.Text(when (value) {
    NCarGear.Park -> "PARK"
    NCarGear.Reverse -> "REVERSE"
    NCarGear.Neutral -> "NEUTRAL"
    NCarGear.Drive -> "DRIVE"
  }) })

  fun NCarDoorState.values() = listOf(frontLeft, frontRight, backLeft, backRight)
  fun NCarWindowState.values() = listOf(frontLeft, frontRight, backLeft, backRight)
  add(NCarSignal(
    NCarSignalDescriptor(keys.doors, NCarSignalType.BOOLEANS, elements = wheelPositions),
    doorState,
  ) { NCarSignalValue.Booleans(it.values()) })
  add(NCarSignal(
    NCarSignalDescriptor(keys.windows, NCarSignalType.NUMBERS, "%", 0f..100f,
      elements = wheelPositions),
    windowState,
  ) { NCarSignalValue.Numbers(it.values()) })
  // Scalars let native scene runtimes bind each element without understanding array payloads.
  wheelPositions.forEachIndexed { index, position ->
    add(NCarSignal(
      NCarSignalDescriptor("${keys.doors}:$position", NCarSignalType.BOOLEAN),
      doorState,
    ) { NCarSignalValue.Boolean(it.values()[index]) })
    add(NCarSignal(
      NCarSignalDescriptor("${keys.windows}:$position", NCarSignalType.NUMBER, "%", 0f..100f),
      windowState,
    ) { NCarSignalValue.Number(it.values()[index]) })
  }
  add(NCarSignal(
    NCarSignalDescriptor(keys.batteryEnergy, NCarSignalType.NUMBER, "WH"), battery,
  ) { NCarSignalValue.Number(it) })
  add(NCarSignal(
    NCarSignalDescriptor(keys.batteryCapacity, NCarSignalType.NUMBER, "KWH"), batteryCapacity,
  ) { NCarSignalValue.Number(it.convert(UnitEnergy.kilowattHours).value) })
  listOf(keys.hvacStatus to hvacStatus, keys.hvacDualStatus to hvacDualStatus,
    keys.hvacMaxStatus to hvacMaxStatus).forEach { (key, property) ->
    add(NCarSignal(NCarSignalDescriptor(key, NCarSignalType.BOOLEAN), property) {
      NCarSignalValue.Boolean(it)
    })
  }
  listOf(keys.interiorTemperature to hvacInteriorTemperature,
    keys.exteriorTemperature to hvacExteriorTemperature).forEach { (key, property) ->
    add(NCarSignal(NCarSignalDescriptor(key, NCarSignalType.NUMBER, "C"), property) {
      NCarSignalValue.Number(it.convert(UnitTemperature.celsius).value)
    })
  }
  add(NCarSignal(
    NCarSignalDescriptor(keys.steeringWheelAngle, NCarSignalType.NUMBER, "DEGREE"),
    steeringWheelAngle,
  ) { NCarSignalValue.Number(it.convert(UnitAngle.degrees).value) })
  add(NCarSignal(
    NCarSignalDescriptor(keys.acceleration, NCarSignalType.NUMBER), acceleration,
  ) { NCarSignalValue.Number(it) })
  add(NCarSignal(
    NCarSignalDescriptor(keys.ambientLight, NCarSignalType.TEXT), ambientLight,
  ) { NCarSignalValue.Text(it.name) })
}.filter { it.property.isSupported }
