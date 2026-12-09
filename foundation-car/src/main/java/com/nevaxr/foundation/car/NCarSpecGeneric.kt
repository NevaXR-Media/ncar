package com.nevaxr.foundation.car

import com.nevaxr.foundation.car.device.NCarDoorState

interface NCarSpecGeneric : NCarSpec {
    val signalKeys: NCarSignalKeys get() = NCarDefaultSignalKeys
    override val signals: List<NCarSignal<*>> get() = standardSignals()

    val deviceId: NCarStateProperty<String?>
        get() = NCarUnsupportedProperty(null)
    val model: NCarStateProperty<String?>
        get() = NCarUnsupportedProperty(null)
    val brand: NCarStateProperty<String?>
        get() = NCarUnsupportedProperty(null)

    val hvacTemperatureAreaIds: NCarHvacTemperatureAreaIds
    val seatOccupancyAreaIds: NCarQuadAreaIds
    val doorAreaIds: NCarQuadAreaIds

    val speedRange: MeasurementUnitRange<UnitSpeed>
        get() = MeasurementUnitRange(0f, 1f, UnitSpeed.metersPerSecond)
    val speed: NCarStateProperty<MeasurementRanged<UnitSpeed>>
        get() = NCarUnsupportedProperty(MeasurementRanged(0f, speedRange.unit, speedRange))
    val gear: NCarStateProperty<NCarGear>
        get() = NCarUnsupportedProperty(NCarGear.Park)
    val evChargingRate: NCarStateProperty<MeasurementRanged<UnitPower>>
        get() = unsupportedMeasurement(UnitPower.megawatts)
    val hvacStatus: NCarStateProperty<Boolean>
        get() = NCarUnsupportedProperty(false)
    val hvacDualStatus: NCarStateProperty<Boolean>
        get() = NCarUnsupportedProperty(false)
    val hvacMaxStatus: NCarStateProperty<Boolean>
        get() = NCarUnsupportedProperty(false)
    val hvacFanSpeed: NCarStateProperty<MeasurementRanged<UnitRpm>>
        get() = unsupportedMeasurement(UnitRpm)
    val hvacPassengerSpeed: NCarStateProperty<MeasurementRanged<UnitRpm>>
        get() = unsupportedMeasurement(UnitRpm)
    val hvacTemperature: NCarStateProperty<NCarHvacTemperatureState>
        get() = NCarUnsupportedProperty(
            NCarHvacTemperatureState(
                driver = Measurement(0f, UnitTemperature.celsius),
                passenger = Measurement(0f, UnitTemperature.celsius),
            )
        )
    val hvacInteriorTemperature: NCarStateProperty<Measurement<UnitTemperature>>
        get() = NCarUnsupportedProperty(Measurement(0f, UnitTemperature.celsius))
    val hvacExteriorTemperature: NCarStateProperty<Measurement<UnitTemperature>>
        get() = NCarUnsupportedProperty(Measurement(0f, UnitTemperature.celsius))
    val seatOccupancy: NCarStateProperty<NCarSeatOccupancyState>
        get() = NCarUnsupportedProperty(NCarSeatOccupancyState())
    val batteryCapacity: NCarStateProperty<MeasurementRanged<UnitEnergy>>
        get() = unsupportedMeasurement(UnitEnergy.wattHours)
    val battery: NCarStateProperty<Float>
        get() = NCarUnsupportedProperty(0f)
    val engine: NCarStateProperty<MeasurementRanged<UnitPower>>
        get() = unsupportedMeasurement(UnitPower.kilowatts)
    val acceleration: NCarStateProperty<Float>
        get() = NCarUnsupportedProperty(0f)
    val steeringWheelAngle: NCarStateProperty<Measurement<UnitAngle>>
        get() = NCarUnsupportedProperty(Measurement(0f, UnitAngle.degrees))
    val doorState: NCarStateProperty<NCarDoorState>
        get() = NCarUnsupportedProperty(NCarDoorState())
    val trunkState: NCarStateProperty<Boolean>
        get() = NCarUnsupportedProperty(false)
    val trunkAngle: NCarStateProperty<Measurement<UnitAngle>>
        get() = NCarUnsupportedProperty(Measurement(0f, UnitAngle.degrees))
    val frunkState: NCarStateProperty<Boolean>
        get() = NCarUnsupportedProperty(false)
    val frunkAngle: NCarStateProperty<Measurement<UnitAngle>>
        get() = NCarUnsupportedProperty(Measurement(0f, UnitAngle.degrees))
    val windowState: NCarStateProperty<NCarWindowState>
        get() = NCarUnsupportedProperty(NCarWindowState())
    val ambientLight: NCarStateProperty<NCarAmbientColor>
        get() = NCarUnsupportedProperty(NCarAmbientColor.NONE)
    val ambientLightSupportedHexColors: List<String> get() = emptyList()
    /** Accepts a hex color; each vehicle spec maps it to its supported hardware palette. */
    suspend fun setAmbientLight(carService: NCarServiceBase, hex: String) {
        ambientLightControl.write(carService, hex)
    }

    val ambientLightControl: NCarPropertyWritable<String>
        get() = object : NCarPropertyWritable<String> {
            override val displayName: String? = null
            override val requiredPermissions: Set<String>? = null
            override suspend fun write(carService: NCarServiceBase, value: String) {
                throw UnsupportedOperationException("Ambient light control is unsupported")
            }
        }
    val currentAccountToken: NCarStateProperty<TruIdAuthResult?>
        get() = NCarUnsupportedProperty(null)
}

private fun <U : MeasurementUnit> unsupportedMeasurement(unit: U) =
    NCarUnsupportedProperty(
        MeasurementRanged(0f, unit, MeasurementUnitRange(0f, 1f, unit))
    )
