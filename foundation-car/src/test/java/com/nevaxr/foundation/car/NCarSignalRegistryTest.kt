package com.nevaxr.foundation.car

import androidx.compose.runtime.mutableStateOf
import kotlin.reflect.KClass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class NCarSignalRegistryTest {
  private val service = object : NCarServiceBase {
    override fun <T : NCarPropertyProvider> propertyProviderOf(klass: KClass<T>): T =
      error("No providers")
    override fun <T : NCarPropertyProvider> propertyProviderOfOrNull(klass: KClass<T>): T? = null
  }

  @Test fun speedProjectionsShareObservationAndResetOppositeDirection() {
    val property = TestProperty(speed(0f))
    val spec = SpeedSpec(property)
    val scope = testScope()
    val registry = NCarSignalRegistry(spec.signals, service, scope)
    try {
      assertEquals(1, property.subscriptions)
      assertEquals(NSensorRate.UI, property.rate)
      assertEquals(NCarSignalStatus.UNAVAILABLE, registry.current(spec.signalKeys.speed).status)
      registry.setActive(true)
      property.emit(speed(-20f))
      assertEquals(0f, registry.number(spec.signalKeys.speed), 0.001f)
      assertEquals(72f, registry.number(spec.signalKeys.reverseSpeed), 0.001f)
      assertEquals(0.4f, registry.number(spec.signalKeys.reverseSpeedNormalized), 0.001f)
      property.emit(speed(10f))
      assertEquals(36f, registry.number(spec.signalKeys.speed), 0.001f)
      assertEquals(0f, registry.number(spec.signalKeys.reverseSpeed), 0.001f)
      assertEquals(0f, registry.number(spec.signalKeys.reverseSpeedNormalized), 0.001f)
      property.emit(speed(100f))
      assertEquals(1f, registry.number(spec.signalKeys.speedNormalized), 0f)
    } finally { registry.close(); scope.cancel() }
  }

  @Test fun unsupportedSensorsAndOverriddenKeysAreVisibleToScene() = runBlocking {
    val property = TestProperty(speed(0f))
    val spec = SpeedSpec(property, object : NCarSignalKeys {
      override val speed = "CUSTOM:SPEED"
    })
    val scope = testScope()
    val registry = NCarSignalRegistry(spec.signals, service, scope)
    try {
      assertFalse(registry.supports(spec.signalKeys.gear))
      assertEquals(NCarSignalStatus.UNSUPPORTED, registry.current(spec.signalKeys.gear).status)
      assertEquals(NCarSignalStatus.UNSUPPORTED, registry.current("SENSOR:SPEED:RAW").status)
      val requested = setOf("CUSTOM:SPEED", spec.signalKeys.gear)
      val initial = registry.variables(requested).first()
      assertEquals(NCarSignalValue.Boolean(false), initial["CUSTOM:SPEED:AVAILABLE"])
      assertFalse(initial.containsKey("CUSTOM:SPEED"))
      registry.setActive(true)
      property.emit(speed(0f), NCarReadingSource.DEMO)
      val values = registry.variables(requested).first()
      assertEquals(NCarSignalValue.Number(0f), values["CUSTOM:SPEED"])
      assertEquals(NCarSignalValue.Boolean(true), values["CUSTOM:SPEED:AVAILABLE"])
      assertEquals(NCarSignalValue.Boolean(false), values["${spec.signalKeys.gear}:AVAILABLE"])
      assertEquals(NCarReadingSource.DEMO, registry.current("CUSTOM:SPEED").source)
    } finally { registry.close(); scope.cancel() }
  }

  @Test fun stopErrorAndReleaseClearValuesWithoutReplayingOldData() {
    val property = TestProperty(speed(0f))
    val spec = SpeedSpec(property)
    val scope = testScope()
    val registry = NCarSignalRegistry(spec.signals, service, scope)
    try {
      registry.setActive(true)
      property.emit(speed(10f))
      property.readings.value = NCarReading.Unavailable("Permission revoked")
      assertNull(registry.current(spec.signalKeys.speed).value)
      assertEquals("Permission revoked", registry.current(spec.signalKeys.speed).reason)
      property.emit(speed(12f))
      registry.setActive(false)
      assertNull(registry.current(spec.signalKeys.speed).value)
      property.emit(speed(25f))
      assertNull(registry.current(spec.signalKeys.speed).value)
      registry.setActive(true)
      assertNull(registry.current(spec.signalKeys.speed).value)
      property.emit(speed(30f))
      assertEquals(NCarSignalStatus.AVAILABLE, registry.current(spec.signalKeys.speed).status)
      registry.close()
      property.emit(speed(40f))
      assertNull(registry.current(spec.signalKeys.speed).value)
    } finally { registry.close(); scope.cancel() }
  }

  @Test fun invalidValuesAndMismatchedTypesBecomeUnavailable() {
    val property = TestProperty(speed(0f))
    val spec = SpeedSpec(property)
    val scope = testScope()
    val registry = NCarSignalRegistry(spec.signals, service, scope)
    try {
      registry.setActive(true)
      property.emit(speed(Float.NaN))
      assertEquals(NCarSignalStatus.UNAVAILABLE, registry.current(spec.signalKeys.speed).status)
      val bad = NCarSignal(NCarSignalDescriptor("BAD", NCarSignalType.BOOLEAN), property) {
        NCarSignalValue.Text("wrong type")
      }
      assertEquals(NCarSignalStatus.UNAVAILABLE,
        bad.project(NCarReading.Available(speed(10f), NCarReadingSource.VEHICLE)).status)
    } finally { registry.close(); scope.cancel() }
  }

  @Test fun duplicateKeysFailBeforeSubscribing() {
    val property = TestProperty(speed(0f))
    val definitions = SpeedSpec(property).signals
    val scope = testScope()
    try {
      assertThrows(IllegalArgumentException::class.java) {
        NCarSignalRegistry(definitions + definitions.first(), service, scope)
      }
      assertEquals(0, property.subscriptions)
    } finally { scope.cancel() }
  }

  @Test fun differentCarsHaveDifferentCatalogsWithoutJson() {
    val property = TestProperty(speed(0f))
    val electric = object : NCarSpecGeneric by SpeedSpec(property) {
      override val battery = TestProperty(30000f)
      override val signals get() = standardSignals()
    }
    val petrol = SpeedSpec(property)
    assertTrue(electric.signals.any { it.key == electric.signalKeys.batteryEnergy })
    assertFalse(petrol.signals.any { it.key == petrol.signalKeys.batteryEnergy })
    assertFalse(petrol.signals.any { it.key == petrol.signalKeys.steeringWheelAngle })
    val descriptor = electric.signals.first { it.key == electric.signalKeys.batteryEnergy }.descriptor
    assertEquals("WH", descriptor.unit)
  }

  @Test fun carKeyTypeCanAddSignalsOverrideNamesAndOmitStandardOutputs() = runBlocking {
    val speedProperty = TestProperty(speed(0f))
    val customMode = TestProperty("ECO")
    val spec = object : NCarSpecGeneric by SpeedSpec(speedProperty) {
      override val signalKeys = CustomCarKeys
      override val signals: List<NCarSignal<*>> by lazy {
        standardSignals().filterNot { it.key == signalKeys.speedGeneric } + NCarSignal(
          descriptor = NCarSignalDescriptor(
            signalKeys.customMode, NCarSignalType.TEXT, choices = listOf("ECO", "SPORT")
          ),
          property = customMode,
        ) { NCarSignalValue.Text(it) }
      }
    }
    val scope = testScope()
    val registry = NCarSignalRegistry(spec.signals, service, scope)
    try {
      assertTrue(registry.supports(CustomCarKeys.speed))
      assertTrue(registry.supports(CustomCarKeys.customMode))
      assertFalse(registry.supports(NCarDefaultSignalKeys.speed))
      assertFalse(registry.supports(CustomCarKeys.speedGeneric))
      assertFalse(registry.supports(CustomCarKeys.gear))
      assertTrue(registry.supports(NCarDefaultSignalKeys.speedNormalized))
      assertEquals(1, speedProperty.subscriptions)
      assertEquals(1, customMode.subscriptions)
      registry.setActive(true)
      speedProperty.emit(speed(10f))
      customMode.emit("SPORT")
      val values = registry.variables(setOf(CustomCarKeys.speed, CustomCarKeys.customMode)).first()
      assertEquals(36f, (values[CustomCarKeys.speed] as NCarSignalValue.Number).value, 0.001f)
      assertEquals(NCarSignalValue.Text("SPORT"), values[CustomCarKeys.customMode])
      assertEquals(NCarSignalValue.Boolean(true), values["${CustomCarKeys.customMode}:AVAILABLE"])
      customMode.readings.value = NCarReading.Unavailable("Sensor disconnected")
      assertNull(registry.current(CustomCarKeys.customMode).value)
    } finally { registry.close(); scope.cancel() }
  }

  private object CustomCarKeys : NCarSignalKeys {
    override val speed = "CUSTOM_CAR:SPEED"
    val customMode = "CUSTOM_CAR:MODE"
  }

  @Test fun metadataRejectsReservedNamesAndInvalidRanges() {
    assertThrows(IllegalArgumentException::class.java) {
      NCarSignalDescriptor("SPEED:AVAILABLE", NCarSignalType.NUMBER)
    }
    assertThrows(IllegalArgumentException::class.java) {
      NCarSignalDescriptor("SPEED", NCarSignalType.NUMBER, range = 1f..1f)
    }
  }

  private class SpeedSpec(
    override val speed: NCarStateProperty<MeasurementRanged<UnitSpeed>>,
    override val signalKeys: NCarSignalKeys = NCarDefaultSignalKeys,
  ) : NCarSpecGeneric {
    override val specName = "Test vehicle"
    // Explicit fixture configuration; production specs provide their own vehicle mappings.
    override val hvacTemperatureAreaIds = NCarHvacTemperatureAreaIds(driver = 49, passenger = 68)
    override val seatOccupancyAreaIds = NCarQuadAreaIds(1, 4, 16, 64)
    override val doorAreaIds = NCarQuadAreaIds(1, 4, 16, 64)
    override val speedRange = MeasurementUnitRange(0f, 50f, UnitSpeed.metersPerSecond)
    override fun providers(carService: NCarServiceBase) = emptyList<NCarPropertyProvider>()
    override suspend fun identify(carService: NCarServiceBase) = true
  }

  private class TestProperty<T>(private val initial: T) : NCarStateProperty<T> {
    override val displayName = "Test sensor"
    override val requiredPermissions: Set<String>? = null
    val readings = MutableStateFlow<NCarReading<T>>(NCarReading.Unavailable("No reading"))
    var subscriptions = 0
    var rate: NSensorRate? = null
    private var sequence = 0L
    fun emit(value: T, source: NCarReadingSource = NCarReadingSource.VEHICLE) {
      readings.value = NCarReading.Available(value, source, ++sequence)
    }
    override fun subscribeReadings(carService: NCarServiceBase, rate: NSensorRate) = readings.also {
      subscriptions++
      this.rate = rate
    }
    override fun subscribeState(carService: NCarServiceBase, rate: NSensorRate) =
      mutableStateOf(initial)
    override fun subscribeStateFlow(carService: NCarServiceBase, rate: NSensorRate) =
      MutableStateFlow(initial)
    override fun subscribe(carService: NCarServiceBase, rate: NSensorRate) = MutableSharedFlow<T>()
    override suspend fun getProperty(carService: NCarServiceBase) = initial
  }

  private fun NCarSignalRegistry.number(key: String) =
    (current(key).value as NCarSignalValue.Number).value
  private fun testScope() = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
  private fun speed(value: Float) = MeasurementRanged(
    value, UnitSpeed.metersPerSecond, MeasurementUnitRange(0f, 50f, UnitSpeed.metersPerSecond)
  )
}
