package com.nevaxr.foundation.car

import android.car.hardware.CarPropertyValue
import android.car.hardware.property.EvChargeState
import com.nevaxr.foundation.car.device.NCarDoorState
import timber.log.Timber

const val NCAR_TOGG_BRAND = "Togg"

internal val plugSignal = NCarSignal(plugDescriptor, NVhalProperty.raw<Boolean, Boolean>(NVhalKey.EV_CHARGE_PORT_CONNECTED) { it.value }) {
  NCarSignalValue.Boolean(it)
}

internal val chargingSignal = NCarSignal(chargingDescriptor, NVhalProperty.raw<Int, Int>(NVhalKey.EV_CHARGE_STATE) { it.value }) { state ->
  val active = when (state) {
    EvChargeState.STATE_CHARGING -> true
    EvChargeState.STATE_FULLY_CHARGED, EvChargeState.STATE_NOT_CHARGING, EvChargeState.STATE_ERROR -> false
    else -> error("Unknown EV charge state: $state")
  }
  NCarSignalValue.Boolean(active)
}

object NCarSpecTogg : NCarSpecGeneric {
  private object VendorKeys {

    // TODO(umur): These are TOGG specific vendor properties???
    private val VENDOR_PERMISSION = setOf("android.car.permission.CAR_VENDOR_EXTENSION")
    val DRIVE_MODE_PROPERTY =
      NVhalKey(557842693, 0, "Vendor Drive Mode Property", VENDOR_PERMISSION)
    val CABIN_CURRENT_TEMP_DEG_PROPERTY =
      NVhalKey(559939846, 0, "Vendor Cabin Current Temp Deg Property", VENDOR_PERMISSION)
    val SOC_BATTERY_LEVEL_PROPERTY =
      NVhalKey(559939847, 0, "Vendor Soc Battery Level Property", VENDOR_PERMISSION)
    val CRUISE_CONTROL_STATUS =
      NVhalKey(557842696, 0, "Vendor Cruise Control Status", VENDOR_PERMISSION)
    val AMBIENT_LIGHT_READ =
      NVhalKey(
        557842697,
        0,
        "Vendor Ambient Light Property",
        VENDOR_PERMISSION
      ) // VENDOR_AMBIENT_LIGH
    val AMBIENT_LIGHT_WRITE =
      NVhalKey(
        557842961,
        0,
        "Vendor Ambient Light Property",
        VENDOR_PERMISSION
      ) // VENDOR_AMBIENT_LIGHT_REQ
  }

  override val specName = "Togg"
  override val signalKeys = NCarToggSignalKeys
  override val signals: List<NCarSignal<*>> by lazy {
    val seats = listOf(seatOccupancyAreaIds.frontLeft, seatOccupancyAreaIds.frontRight,
      seatOccupancyAreaIds.backLeft, seatOccupancyAreaIds.backRight).zip(seatDescriptors).map { (area, descriptor) ->
      NCarSignal(descriptor, NVhalProperty.int(NVhalKey.SEAT_OCCUPANCY.areaId(area))) { NCarSignalValue.Number(it.toFloat()) }
    }
    val frunk = NVhalProperty.int(NVhalKey.DOOR_POS.areaId(FRUNK_AREA_ID))
    standardSignals() + seats + listOf(
      NCarSignal(frunkDescriptor, frunk) { NCarSignalValue.Boolean(it > 0) },
      NCarSignal(fanDescriptor, hvacFanSpeed) { NCarSignalValue.Number(it.value) },
      NCarSignal(passengerFanDescriptor, hvacPassengerSpeed) { NCarSignalValue.Number(it.value) },
      plugSignal, chargingSignal) + NCarSignal(netPowerDescriptor, NVhalProperty.float(NVhalKey.EV_BATTERY_INSTANTANEOUS_CHARGE_RATE)) { mw ->
      NCarSignalValue.Number(mw / 1_000_000f)
    } + NCarDdsField.entries.map { NCarSignal(it.descriptor, it) { value -> NCarSignalValue.Number(value) } } + NCarSignal(
      courseDescriptor,
      CourseProperty,
    ) { NCarSignalValue.Number(it) } + NCarSignal(
      descriptor = driveModeDescriptor,
      property = drivingMode,
    ) { value -> NCarSignalValue.Text(value.name) }
  }
  override fun providers(carService: NCarServiceBase) = buildList {
    carService.propertyProviderOfOrNull(NCarDdsProvider::class)?.let(::add)
    carService.propertyProviderOfOrNull(NCarCourseProvider::class)?.let(::add)
    carService.propertyProviderOfOrNull(NVhalProvider::class)?.let(::add)
    carService.propertyProviderOfOrNull(DemoPropertyProvider::class)?.let(::add)
    carService.propertyProviderOfOrNull(TruIdAccountManagerProvider::class)?.let(::add)
  }

  override suspend fun identify(carService: NCarServiceBase): Boolean {
    val hasDemoProvider = carService.propertyProviderOfOrNull(DemoPropertyProvider::class) != null
    val hasNvhalProvider = carService.propertyProviderOfOrNull(NVhalProvider::class) != null
    if (!hasNvhalProvider) {
      Timber.d("NVhalProvider is unavailable, falling back to demo provider identification path")
      return hasDemoProvider
    }

    val brand = runCatching { brand.getProperty(carService) }.getOrNull()
    val model = runCatching { model.getProperty(carService) }.getOrNull()
    Timber.d("Checking if the car is Togg, brand: ${brand ?: "null"}, model: ${model ?: "null"}")
    if (brand.equals(NCAR_TOGG_BRAND, ignoreCase = true)) return true
    val canUseDemoFallback = hasDemoProvider
    if (canUseDemoFallback) {
      Timber.d("TOGG brand/model is unavailable; using demo fallback provider")
    }
    return canUseDemoFallback
  }

  override val deviceId = NVhalProperty.string(NVhalKey.INFO_VIN).optional().withInitial(null)
  override val model = NVhalProperty.string(NVhalKey.INFO_MODEL).optional().withInitial(null)
  override val brand = NVhalProperty.string(NVhalKey.INFO_MAKE).optional().withInitial(null)
  override val hvacTemperatureAreaIds = NCarHvacTemperatureAreaIds(driver = 49, passenger = 68)
  override val seatOccupancyAreaIds = NCarQuadAreaIds(
    frontLeft = 1,
    frontRight = 4,
    backLeft = 16,
    backRight = 64
  )
  override val doorAreaIds = NCarQuadAreaIds(
    frontLeft = 1,
    frontRight = 4,
    backLeft = 16,
    backRight = 64
  )

  override val speedRange = MeasurementUnitRange(0f, toggMaxMetersPerSecond, UnitSpeed.metersPerSecond)
  override val speed = FallbackStateProperty(
    displayName = NVhalKey.PERF_VEHICLE_SPEED.name,
    requiredPermissions = NVhalKey.PERF_VEHICLE_SPEED.permissions,
    initialValue = MeasurementRanged(0f, UnitSpeed.metersPerSecond, speedRange),
    subscribePrimaryReadings = { carService, rate, emit ->
      val provider = carService.propertyProviderOfOrNull(NVhalProvider::class)
      if (provider == null) {
        emit(NCarReading.Unavailable("Vehicle provider is unavailable"))
      } else {
        provider.subscribeResult<Number>(NVhalKey.PERF_VEHICLE_SPEED, rate) { result ->
          emit(result.toCarReading { property ->
            MeasurementRanged(property.value.toFloat(), UnitSpeed.metersPerSecond, speedRange)
          })
        }
      }
    },
    subscribePrimary = { carService, rate, emit ->
      carService.propertyProviderOfOrNull(NVhalProvider::class)?.let { provider ->
        provider.subscribe<Number>(NVhalKey.PERF_VEHICLE_SPEED, rate) { property ->
          emit(MeasurementRanged(property.value.toFloat(), UnitSpeed.metersPerSecond, speedRange))
        }
      }
    },
    subscribeFallback = { carService, _, emit ->
      val provider = carService.propertyProviderOf(DemoPropertyProvider::class)
      provider.subscribeSpeed { speed ->
        emit(MeasurementRanged(speed, UnitSpeed.metersPerSecond, speedRange))
      }
    },
    readPrimary = { carService ->
      val provider = carService.propertyProviderOfOrNull(NVhalProvider::class)
        ?: error("NVhalProvider is unavailable")
      val property = provider.getProperty<Number>(NVhalKey.PERF_VEHICLE_SPEED)
      MeasurementRanged(property.value.toFloat(), UnitSpeed.metersPerSecond, speedRange)
    },
    readFallback = { carService ->
      val provider = carService.propertyProviderOf(DemoPropertyProvider::class)
      MeasurementRanged(
        provider.currentSpeedMetersPerSecond(),
        UnitSpeed.metersPerSecond,
        speedRange
      )
    },
  )
  override val gear = FallbackStateProperty(
    displayName = NVhalKey.GEAR_SELECTION.name,
    requiredPermissions = NVhalKey.GEAR_SELECTION.permissions,
    initialValue = NCarGear.Park,
    subscribePrimaryReadings = { carService, rate, emit ->
      val provider = carService.propertyProviderOfOrNull(NVhalProvider::class)
      if (provider == null) {
        emit(NCarReading.Unavailable("Vehicle provider is unavailable"))
      } else {
        provider.subscribeResult<Int>(NVhalKey.GEAR_SELECTION, rate) { result ->
          emit(result.toCarReading { property -> rawGearToNCarGear(property.value) })
        }
      }
    },
    subscribePrimary = { carService, rate, emit ->
      carService.propertyProviderOfOrNull(NVhalProvider::class)?.let { provider ->
        provider.subscribe<Int>(NVhalKey.GEAR_SELECTION, rate) { property ->
          emit(rawGearToNCarGear(property.value))
        }
      }
    },
    subscribeFallback = { carService, _, emit ->
      val provider = carService.propertyProviderOf(DemoPropertyProvider::class)
      provider.subscribeGear(emit)
    },
    readPrimary = { carService ->
      val provider = carService.propertyProviderOfOrNull(NVhalProvider::class)
        ?: error("NVhalProvider is unavailable")
      val property = provider.getProperty<Int>(NVhalKey.GEAR_SELECTION)
      rawGearToNCarGear(property.value)
    },
    readFallback = { carService ->
      val provider = carService.propertyProviderOf(DemoPropertyProvider::class)
      provider.currentGear()
    },
  )

  enum class DrivingMode { ECO, COMFORT, SPORT, UNKNOWN }

  val drivingMode =
    NVhalProperty.int(VendorKeys.DRIVE_MODE_PROPERTY, DrivingMode.UNKNOWN) { raw: Int ->
      when (raw) {
        0 -> DrivingMode.ECO
        1 -> DrivingMode.COMFORT
        2 -> DrivingMode.SPORT
        else -> DrivingMode.UNKNOWN
      }
    }

  override val evChargingRate = NVhalProperty.measurement(
    NVhalKey.EV_BATTERY_INSTANTANEOUS_CHARGE_RATE,
    UnitPower.megawatts,
    MeasurementUnitRange(0f, 175000000f, UnitPower.megawatts),
    0f
  )
  override val hvacStatus = NVhalProperty.boolean(NVhalKey.HVAC_AC_ON)
  override val hvacDualStatus = NVhalProperty.boolean(NVhalKey.HVAC_DUAL_ON)
  override val hvacMaxStatus = NVhalProperty.boolean(NVhalKey.HVAC_MAX_AC_ON)
  override val hvacFanSpeed =
    NVhalProperty.measurement(
      NVhalKey.HVAC_FAN_SPEED,
      UnitRpm,
      MeasurementUnitRange(0f, 7f, UnitRpm)
    )
  override val hvacPassengerSpeed =
    NVhalProperty.measurement(
      NVhalKey.HVAC_FAN_SPEED,
      UnitRpm,
      MeasurementUnitRange(0f, 7f, UnitRpm)
    )
  override val hvacTemperature = NVhalProperty.rawReducer<Float, NCarHvacTemperatureState>(
    NVhalKey.HVAC_TEMPERATURE_SET,
    NCarHvacTemperatureState(
      driver = Measurement(0f, UnitTemperature.celsius),
      passenger = Measurement(0f, UnitTemperature.celsius)
    )
  ) { state, property ->
    when (property.areaId) {
      hvacTemperatureAreaIds.driver -> state.copy(
        driver = Measurement(
          property.value,
          UnitTemperature.celsius
        )
      )

      hvacTemperatureAreaIds.passenger -> state.copy(
        passenger = Measurement(
          property.value,
          UnitTemperature.celsius
        )
      )

      else -> state
    }
  }
  override val hvacInteriorTemperature =
    NVhalProperty.measurement(VendorKeys.CABIN_CURRENT_TEMP_DEG_PROPERTY, UnitTemperature.celsius)
  override val hvacExteriorTemperature =
    NVhalProperty.measurement(NVhalKey.ENV_OUTSIDE_TEMPERATURE, UnitTemperature.celsius)
  override val batteryCapacity = NVhalProperty.measurement(
    NVhalKey.INFO_EV_BATTERY_CAPACITY,
    UnitEnergy.wattHours,
    MeasurementUnitRange(0f, 88.5f, UnitEnergy.kilowattHours)
  )
  override val battery = NVhalProperty.float(NVhalKey.EV_BATTERY_LEVEL)
  override val engine = NVhalProperty.measurement(
    NVhalKey.ENGINE_RPM,
    UnitPower.kilowatts,
    MeasurementUnitRange(0f, 15_000f, UnitPower.kilowatts)
  )
  override val acceleration = NCarUnsupportedProperty(0f)
  override val seatOccupancy = NVhalProperty.rawReducer<Int, NCarSeatOccupancyState>(
    NVhalKey.SEAT_OCCUPANCY,
    NCarSeatOccupancyState()
  ) { state, property ->
    when (property.areaId) {
      seatOccupancyAreaIds.frontLeft -> state.copy(frontLeft = property.value == 1)
      seatOccupancyAreaIds.frontRight -> state.copy(frontRight = property.value == 1)
      seatOccupancyAreaIds.backLeft -> state.copy(backLeft = property.value == 1)
      seatOccupancyAreaIds.backRight -> state.copy(backRight = property.value == 1)
      else -> state
    }
  }
  override val steeringWheelAngle = NCarUnsupportedProperty(Measurement(0f, UnitAngle.degrees))

  override val doorState = FallbackStateProperty(
    displayName = NVhalKey.DOOR_POS.name,
    requiredPermissions = NVhalKey.DOOR_POS.permissions,
    initialValue = NCarDoorState(),
    subscribePrimaryReadings = { carService, rate, emit ->
      val provider = carService.propertyProviderOfOrNull(NVhalProvider::class)
      if (provider == null) {
        emit(NCarReading.Unavailable("Vehicle provider is unavailable"))
      } else {
        var current = NCarDoorState()
        val seen = mutableSetOf<Int>()
        val expected = setOf(doorAreaIds.frontLeft, doorAreaIds.frontRight,
          doorAreaIds.backLeft, doorAreaIds.backRight)
        provider.subscribeResult<Int>(NVhalKey.DOOR_POS, rate) { result ->
          val reading = result.toCarReading { property ->
            if (property.areaId in expected) {
              current = reduceDoorState(current, property)
              seen.add(property.areaId)
            }
            current
          }
          if (reading is NCarReading.Unavailable) seen.clear()
          emit(if (reading is NCarReading.Available && !seen.containsAll(expected))
            NCarReading.Unavailable("Waiting for all door areas") else reading)
        }
      }
    },
    subscribePrimary = { carService, rate, emit ->
      var current = NCarDoorState()
      carService.propertyProviderOfOrNull(NVhalProvider::class)?.let { provider ->
        provider.subscribe<Int>(NVhalKey.DOOR_POS, rate) { property ->
          current = reduceDoorState(current, property)
          emit(current)
        }
      }
    },
    subscribeFallback = { carService, _, emit ->
      val provider = carService.propertyProviderOf(DemoPropertyProvider::class)
      provider.subscribeDoorState(emit)
    },
    readPrimary = { carService ->
      val provider = carService.propertyProviderOfOrNull(NVhalProvider::class)
        ?: error("NVhalProvider is unavailable")
      val property = provider.getProperty<Int>(NVhalKey.DOOR_POS)
      reduceDoorState(NCarDoorState(), property)
    },
    readFallback = { carService ->
      val provider = carService.propertyProviderOf(DemoPropertyProvider::class)
      provider.currentDoorState()
    },
  )

  private const val TRUNK_AREA_ID = 536870912
  override val trunkState =
    NVhalProperty.rawReducer<Int, Boolean>(NVhalKey.DOOR_POS, false) { state, property ->
      if (property.areaId == TRUNK_AREA_ID) {
        property.value == 1
      } else {
        state
      }
    }

  override val trunkAngle =
    NVhalProperty.rawReducer<Int, _>(
      NVhalKey.DOOR_POS,
      Measurement(0f, UnitAngle.degrees)
    ) { state, property ->
      if (property.areaId == TRUNK_AREA_ID) {
        if (property.value == 1) {
          Measurement(180f, UnitAngle.degrees)
        } else {
          Measurement(0f, UnitAngle.degrees)
        }
      } else {
        state
      }
    }

  private const val FRUNK_AREA_ID = 268435456
  override val frunkState =
    NVhalProperty.rawReducer<Int, Boolean>(NVhalKey.DOOR_POS, false) { state, property ->
      if (property.areaId == FRUNK_AREA_ID) {
        property.value == 1
      } else {
        state
      }
    }

  override val frunkAngle = NVhalProperty.rawReducer<Int, Measurement<UnitAngle>>(
    NVhalKey.DOOR_POS,
    Measurement(0f, UnitAngle.degrees)
  ) { state, property ->
    if (property.areaId == FRUNK_AREA_ID) {
      if (property.value == 1) {
        Measurement(180f, UnitAngle.degrees)
      } else {
        Measurement(0f, UnitAngle.degrees)
      }
    } else {
      state
    }
  }

  private const val WINDOW_FRONT_LEFT_AREA_ID = 16
  private const val WINDOW_FRONT_RIGHT_AREA_ID = 64
  private const val WINDOW_BACK_LEFT_AREA_ID = 256
  private const val WINDOW_BACK_RIGHT_AREA_ID = 1024
  override val windowState = FallbackStateProperty(
    displayName = NVhalKey.WINDOW_POS.name,
    requiredPermissions = NVhalKey.WINDOW_POS.permissions,
    initialValue = NCarWindowState(),
    subscribePrimaryReadings = { carService, rate, emit ->
      val provider = carService.propertyProviderOfOrNull(NVhalProvider::class)
      if (provider == null) {
        emit(NCarReading.Unavailable("Vehicle provider is unavailable"))
      } else {
        var current = NCarWindowState()
        val seen = mutableSetOf<Int>()
        val expected = setOf(WINDOW_FRONT_LEFT_AREA_ID, WINDOW_FRONT_RIGHT_AREA_ID,
          WINDOW_BACK_LEFT_AREA_ID, WINDOW_BACK_RIGHT_AREA_ID)
        provider.subscribeResult<Float>(NVhalKey.WINDOW_POS, rate) { result ->
          val reading = result.toCarReading { property ->
            if (property.areaId in expected) {
              current = reduceWindowState(current, property)
              seen.add(property.areaId)
            }
            current
          }
          if (reading is NCarReading.Unavailable) seen.clear()
          emit(if (reading is NCarReading.Available && !seen.containsAll(expected))
            NCarReading.Unavailable("Waiting for all window areas") else reading)
        }
      }
    },
    subscribePrimary = { carService, rate, emit ->
      var current = NCarWindowState()
      carService.propertyProviderOfOrNull(NVhalProvider::class)?.let { provider ->
        provider.subscribe(NVhalKey.WINDOW_POS, rate) { property ->
          current = reduceWindowState(current, property)
          emit(current)
        }
      }
    },
    subscribeFallback = { carService, _, emit ->
      val provider = carService.propertyProviderOf(DemoPropertyProvider::class)
      provider.subscribeWindowState(emit)
    },
    readPrimary = { carService ->
      val provider = carService.propertyProviderOfOrNull(NVhalProvider::class)
        ?: error("NVhalProvider is unavailable")
      val property = provider.getProperty<Float>(NVhalKey.WINDOW_POS)
      reduceWindowState(NCarWindowState(), property)
    },
    readFallback = { carService ->
      val provider = carService.propertyProviderOf(DemoPropertyProvider::class)
      provider.currentWindowState()
    },
  )

  val demoSpeedControl = DemoWritableProperty<Float>("Demo Speed") { provider, value ->
    provider.setSpeedMetersPerSecond(value)
  }
  val demoGearControl = DemoWritableProperty<NCarGear>("Demo Gear") { provider, value ->
    provider.setGear(value)
  }
  val demoDoorControl = DemoWritableProperty<NCarDoorState>("Demo Doors") { provider, value ->
    provider.setDoorState(value)
  }
  val demoWindowControl = DemoWritableProperty<NCarWindowState>("Demo Windows") { provider, value ->
    provider.setWindowState(value)
  }

  override val ambientLightSupportedHexColors = NToggAmbientColor.entries.map { it.hex }
  override val ambientLight =
    NVhalProperty.int(VendorKeys.AMBIENT_LIGHT_READ, NCarAmbientColor.NONE) { raw ->
      NToggAmbientColor.fromCode(raw)?.color ?: NCarAmbientColor.NONE
    }

  val ambientLightColorControl =
    NVhalProperty.intOutput<NToggAmbientColor>(VendorKeys.AMBIENT_LIGHT_WRITE) { it.code }

  suspend fun setAmbientLight(carService: NCarServiceBase, color: NToggAmbientColor) {
    ambientLightColorControl.write(carService, color)
  }

  // Compatibility for callers already using raw hardware codes.
  val ambientLightCodeControl =
    NVhalProperty.intOutput<Int>(VendorKeys.AMBIENT_LIGHT_WRITE) { code ->
      requireNotNull(NToggAmbientColor.fromCode(code)) { "Unknown Togg ambient color code: $code" }.code
    }

  @Deprecated("Use the NToggAmbientColor overload")
  suspend fun setAmbientLight(carService: NCarServiceBase, colorCode: Int) {
    setAmbientLight(carService, requireNotNull(NToggAmbientColor.fromCode(colorCode)) {
      "Unknown Togg ambient color code: $colorCode"
    })
  }

  override suspend fun setAmbientLight(carService: NCarServiceBase, hex: String) {
    setAmbientLight(carService, nearestAmbientColor(hex))
  }

  // Retain the generic writable-property API for existing callers.
  override val ambientLightControl = object : NCarPropertyWritable<String> {
    override val displayName get() = ambientLightColorControl.displayName
    override val requiredPermissions get() = ambientLightColorControl.requiredPermissions
    override suspend fun write(carService: NCarServiceBase, value: String) {
      setAmbientLight(carService, value)
    }
  }
  override val currentAccountToken = TruIdTokenProperty
  val truIdToken get() =  currentAccountToken

  internal fun nearestAmbientColor(hex: String): NToggAmbientColor {
    val target = hexToRgbOrNull(hex) ?: return NToggAmbientColor.NO_COLOR
    return NToggAmbientColor.entries.minBy { entry ->
      colorDistanceSquared(target, requireNotNull(hexToRgbOrNull(entry.hex)))
    }
  }

  private fun hexToRgbOrNull(hex: String): Triple<Int, Int, Int>? {
    val cleaned = hex.trim().removePrefix("#")
    val normalized = when (cleaned.length) {
      3 -> cleaned.flatMap { listOf(it, it) }.joinToString("")
      4 -> cleaned.substring(1).flatMap { listOf(it, it) }.joinToString("")
      6 -> cleaned
      8 -> cleaned.substring(2)
      else -> return null
    }

    val colorInt = normalized.toIntOrNull(16) ?: return null
    return Triple(
      (colorInt shr 16) and 0xFF,
      (colorInt shr 8) and 0xFF,
      colorInt and 0xFF
    )
  }

  private fun colorDistanceSquared(c1: Triple<Int, Int, Int>, c2: Triple<Int, Int, Int>): Int {
    val dr = c1.first - c2.first
    val dg = c1.second - c2.second
    val db = c1.third - c2.third
    return dr * dr + dg * dg + db * db
  }

  private fun rawGearToNCarGear(rawGear: Int): NCarGear {
    return when (rawGear) {
      1 -> NCarGear.Neutral
      2 -> NCarGear.Reverse
      4 -> NCarGear.Park
      8 -> NCarGear.Drive
      else -> NCarGear.Park
    }
  }

  private fun reduceDoorState(
    state: NCarDoorState,
    property: CarPropertyValue<Int>
  ): NCarDoorState {
    return when (property.areaId) {
      doorAreaIds.frontLeft -> state.copy(frontLeft = property.value == 1)
      doorAreaIds.frontRight -> state.copy(frontRight = property.value == 1)
      doorAreaIds.backLeft -> state.copy(backLeft = property.value == 1)
      doorAreaIds.backRight -> state.copy(backRight = property.value == 1)
      else -> state
    }
  }

  private fun reduceWindowState(
    state: NCarWindowState,
    property: CarPropertyValue<Float>
  ): NCarWindowState {
    return when (property.areaId) {
      WINDOW_FRONT_LEFT_AREA_ID -> state.copy(frontLeft = property.value)
      WINDOW_FRONT_RIGHT_AREA_ID -> state.copy(frontRight = property.value)
      WINDOW_BACK_LEFT_AREA_ID -> state.copy(backLeft = property.value)
      WINDOW_BACK_RIGHT_AREA_ID -> state.copy(backRight = property.value)
      else -> state
    }
  }
}
