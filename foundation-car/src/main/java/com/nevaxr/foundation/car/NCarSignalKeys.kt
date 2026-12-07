package com.nevaxr.foundation.car

/**
 * Standard external identifiers, not a list of required sensors.
 * Implement this interface to override names and add car-specific key properties.
 * Only keys bound by the car spec's signals are exposed at runtime.
 */
interface NCarSignalKeys {
  val courseDegrees: String get() = "SENSOR:COURSE:DEGREES"
  val speed: String get() = "SENSOR:SPEED:RAW"
  val reverseSpeed: String get() = "SENSOR:REVERSE_SPEED:RAW"
  val speedNormalized: String get() = "SENSOR:SPEED:NORMALIZED"
  val reverseSpeedNormalized: String get() = "SENSOR:REVERSE_SPEED:NORMALIZED"
  val speedGeneric: String get() = "SENSOR:SPEED:GENERIC"
  val gear: String get() = "SENSOR:GEAR:NORMALIZED"
  val doors: String get() = "SENSOR:DOORS_STATE:RAW"
  val windows: String get() = "SENSOR:WINDOWS_STATE:RAW"
  val batteryEnergy: String get() = "SENSOR:BATTERY_ENERGY:RAW"
  val batteryCapacity: String get() = "SENSOR:BATTERY_CAPACITY:STATIC"
  val hvacStatus: String get() = "SENSOR:HVAC_STATUS:RAW"
  val hvacDualStatus: String get() = "SENSOR:HVAC_DUAL_STATUS:RAW"
  val hvacMaxStatus: String get() = "SENSOR:HVAC_MAX:RAW"
  val interiorTemperature: String get() = "SENSOR:HVAC_INTERIOR_TEMPERATURE:RAW"
  val exteriorTemperature: String get() = "SENSOR:HVAC_EXTERIOR_TEMPERATURE:RAW"
  val steeringWheelAngle: String get() = "SENSOR:STEERING_WHEEL_ANGLE:RAW"
  val acceleration: String get() = "SENSOR:ACCELERATION:RAW"
  val ambientLight: String get() = "SENSOR:AMBIENT_LIGHT:RAW"
}

/** Shared defaults for cars that do not need their own key type. */
object NCarDefaultSignalKeys : NCarSignalKeys
