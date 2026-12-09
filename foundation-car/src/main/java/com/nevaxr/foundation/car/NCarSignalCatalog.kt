package com.nevaxr.foundation.car

internal val carPositions = listOf("FRONT_LEFT", "FRONT_RIGHT", "BACK_LEFT", "BACK_RIGHT")
internal const val toggMaxMetersPerSecond = 51.3889f

/** Descriptor metadata can be used by authoring tools and simulators without android.car. */
internal fun standardDescriptors(keys: NCarSignalKeys, maxKmh: Float): List<NCarSignalDescriptor> = buildList {
    fun number(key: String, unit: String? = null, range: ClosedFloatingPointRange<Float>? = null) {
        add(NCarSignalDescriptor(key, NCarSignalType.NUMBER, unit, range))
    }
    fun flag(key: String) { add(NCarSignalDescriptor(key, NCarSignalType.BOOLEAN)) }
    number(keys.speed, "KMH", 0f..maxKmh)
    number(keys.reverseSpeed, "KMH", 0f..maxKmh)
    listOf(keys.speedNormalized, keys.reverseSpeedNormalized, keys.speedGeneric).forEach { number(it, range = 0f..1f) }
    add(NCarSignalDescriptor(keys.gear, NCarSignalType.TEXT, choices = listOf("PARK", "REVERSE", "NEUTRAL", "DRIVE")))
    add(NCarSignalDescriptor(keys.doors, NCarSignalType.BOOLEANS, elements = carPositions))
    add(NCarSignalDescriptor(keys.windows, NCarSignalType.NUMBERS, "%", 0f..100f, elements = carPositions))
    carPositions.forEach {
        flag("${keys.doors}:$it")
        number("${keys.windows}:$it", "%", 0f..100f)
    }
    number(keys.batteryEnergy, "WH", 0f..Float.MAX_VALUE)
    number(keys.batteryCapacity, "KWH", 0f..Float.MAX_VALUE)
    listOf(keys.hvacStatus, keys.hvacDualStatus, keys.hvacMaxStatus).forEach(::flag)
    number(keys.interiorTemperature, "C")
    number(keys.exteriorTemperature, "C")
    number(keys.steeringWheelAngle, "DEGREE")
    number(keys.acceleration)
    add(NCarSignalDescriptor(keys.ambientLight, NCarSignalType.TEXT, choices = NCarAmbientColor.entries.map { it.name }))
}

internal val seatDescriptors = carPositions.map {
    NCarSignalDescriptor("SENSOR:SEAT_OCCUPANCY:RAW:$it", NCarSignalType.NUMBER)
}
internal val frunkDescriptor = NCarSignalDescriptor("SENSOR:FRUNK_STATE:RAW", NCarSignalType.BOOLEAN)
internal val fanDescriptor = NCarSignalDescriptor("SENSOR:HVAC_FAN_SPEED:RAW", NCarSignalType.NUMBER)
internal val passengerFanDescriptor = NCarSignalDescriptor("SENSOR:HVAC_PASSENGER_FAN_SPEED:RAW", NCarSignalType.NUMBER)
internal val plugDescriptor = NCarSignalDescriptor("SENSOR:CHARGE_PORT_CONNECTED:RAW", NCarSignalType.BOOLEAN)
internal val chargingDescriptor = NCarSignalDescriptor("SENSOR:CHARGING_ACTIVE:RAW", NCarSignalType.BOOLEAN)
internal val netPowerDescriptor = NCarSignalDescriptor("SENSOR:BATTERY_NET_POWER:KW", NCarSignalType.NUMBER, "KW")
internal val courseDescriptor = NCarSignalDescriptor(NCarToggSignalKeys.courseDegrees, NCarSignalType.NUMBER, "DEGREE", 0f..Math.nextDown(360f))
internal val driveModeDescriptor = NCarSignalDescriptor(NCarToggSignalKeys.drivingMode, NCarSignalType.TEXT,
    choices = listOf("ECO", "COMFORT", "SPORT", "UNKNOWN"))

val toggSignalCatalog: List<NCarSignalDescriptor> by lazy {
    standardDescriptors(NCarToggSignalKeys, toggMaxMetersPerSecond * 3.6f) + seatDescriptors + listOf(frunkDescriptor, fanDescriptor, passengerFanDescriptor, courseDescriptor, driveModeDescriptor, netPowerDescriptor, plugDescriptor, chargingDescriptor) + NCarDdsField.entries.map { it.descriptor }
}
