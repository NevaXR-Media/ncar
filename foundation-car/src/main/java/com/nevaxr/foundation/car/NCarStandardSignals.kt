package com.nevaxr.foundation.car

import com.nevaxr.foundation.car.device.NCarDoorState
import kotlin.math.abs



/** Standard bridge definitions are Kotlin data; each spec may replace or extend this list. */
fun NCarSpecGeneric.standardSignals(): List<NCarSignal<*>> = buildList {
  val keys = signalKeys
  val descriptors = standardDescriptors(keys, speedRange.convert(UnitSpeed.kilometersPerHour).endInclusive).associateBy { it.key }
  if (speed.isSupported) {
    val bounds = speedRange.convert(UnitSpeed.metersPerSecond)
    require(bounds.start >= 0f && bounds.endInclusive > bounds.start)
    fun normalized(value: Float): Float =
      ((value - bounds.start) / (bounds.endInclusive - bounds.start)).coerceIn(0f, 1f)
    fun speedSignal(
      key: String,
      value: (Float) -> Float,
    ) = NCarSignal(
      descriptor = descriptors.getValue(key),
      property = speed,
      rate = NSensorRate.UI,
    ) { measurement ->
      NCarSignalValue.Number(value(measurement.convert(UnitSpeed.metersPerSecond).value))
    }
    add(speedSignal(keys.speed) {
      UnitSpeed.metersPerSecond.convert(it.coerceAtLeast(0f), UnitSpeed.kilometersPerHour)
    })
    add(speedSignal(keys.reverseSpeed) {
      UnitSpeed.metersPerSecond.convert((-it).coerceAtLeast(0f), UnitSpeed.kilometersPerHour)
    })
    add(speedSignal(keys.speedNormalized) { normalized(it.coerceAtLeast(0f)) })
    add(speedSignal(keys.reverseSpeedNormalized) {
      normalized((-it).coerceAtLeast(0f))
    })
    add(speedSignal(keys.speedGeneric) { normalized(abs(it)) })
  }
  add(NCarSignal(
    descriptors.getValue(keys.gear),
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
    descriptors.getValue(keys.doors),
    doorState,
  ) { NCarSignalValue.Booleans(it.values()) })
  add(NCarSignal(
    NCarSignalDescriptor(keys.windows, NCarSignalType.NUMBERS, "%", 0f..100f,
      elements = carPositions),
    windowState,
  ) { NCarSignalValue.Numbers(it.values()) })
  // Scalars let native scene runtimes bind each element without understanding array payloads.
  carPositions.forEachIndexed { index, position ->
    add(NCarSignal(
      descriptors.getValue("${keys.doors}:$position"),
      doorState,
    ) { NCarSignalValue.Boolean(it.values()[index]) })
    add(NCarSignal(
      descriptors.getValue("${keys.windows}:$position"),
      windowState,
    ) { NCarSignalValue.Number(it.values()[index]) })
  }
  add(NCarSignal(
    descriptors.getValue(keys.batteryEnergy), battery,
  ) { NCarSignalValue.Number(it) })
  add(NCarSignal(
    descriptors.getValue(keys.batteryCapacity), batteryCapacity,
  ) { NCarSignalValue.Number(it.convert(UnitEnergy.kilowattHours).value) })
  listOf(keys.hvacStatus to hvacStatus, keys.hvacDualStatus to hvacDualStatus,
    keys.hvacMaxStatus to hvacMaxStatus).forEach { (key, property) ->
    add(NCarSignal(descriptors.getValue(key), property) {
      NCarSignalValue.Boolean(it)
    })
  }
  listOf(keys.interiorTemperature to hvacInteriorTemperature,
    keys.exteriorTemperature to hvacExteriorTemperature).forEach { (key, property) ->
    add(NCarSignal(descriptors.getValue(key), property) {
      NCarSignalValue.Number(it.convert(UnitTemperature.celsius).value)
    })
  }
  add(NCarSignal(
    descriptors.getValue(keys.steeringWheelAngle),
    steeringWheelAngle,
  ) { NCarSignalValue.Number(it.convert(UnitAngle.degrees).value) })
  add(NCarSignal(
    descriptors.getValue(keys.acceleration), acceleration,
  ) { NCarSignalValue.Number(it) })
  add(NCarSignal(
    descriptors.getValue(keys.ambientLight), ambientLight,
  ) { NCarSignalValue.Text(it.name) })
}.filter { it.property.isSupported }
