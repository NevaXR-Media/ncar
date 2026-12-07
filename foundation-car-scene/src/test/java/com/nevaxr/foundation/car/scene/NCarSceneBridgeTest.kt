package com.nevaxr.foundation.car.scene

import com.nevaxr.foundation.car.*
import com.nevaxr.nui.scene.NSceneValue
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

class NCarSceneBridgeTest {
  @Test fun scalarTypesRetainValues() {
    assertEquals(NSceneValue.Number(42f), NCarSignalValue.Number(42f).toSceneValue())
    assertEquals(NSceneValue.Boolean(true), NCarSignalValue.Boolean(true).toSceneValue())
    assertEquals(NSceneValue.Text("SPORT"), NCarSignalValue.Text("SPORT").toSceneValue())
    assertEquals(NSceneValue.Numbers(listOf(1f)), NCarSignalValue.Numbers(listOf(1f)).toSceneValue())
    assertEquals(NSceneValue.Booleans(listOf(true)),
      NCarSignalValue.Booleans(listOf(true)).toSceneValue())
  }

  @Test fun customKeysMissingSensorsAndStopAreForwardedWithoutStaleValues() = runBlocking {
    val fixture = Fixture()
    try {
      val keys = mutableSetOf("CUSTOM:SPEED", "MISSING")
      val bridge = NCarSceneBridge(fixture.registry, keys)
      keys += "MUTATED"
      assertFalse("MUTATED" in bridge.keys)
      assertEquals(setOf("CUSTOM:SPEED", "CUSTOM:SPEED:AVAILABLE", "MISSING",
        "MISSING:AVAILABLE"), bridge.requiredVariables)
      assertEquals(bridge.initialVariables, bridge.variables.first())
      fixture.service.start()
      fixture.readings.value = NCarReading.Available(0f, NCarReadingSource.VEHICLE)
      assertEquals(mapOf(
        "CUSTOM:SPEED" to NSceneValue.Number(0f),
        "CUSTOM:SPEED:AVAILABLE" to NSceneValue.Boolean(true),
        "MISSING:AVAILABLE" to NSceneValue.Boolean(false),
      ), bridge.variables.first())
      fixture.readings.value = NCarReading.Unavailable("Disconnected")
      assertEquals(bridge.initialVariables, bridge.variables.first())
      fixture.readings.value = NCarReading.Available(40f, NCarReadingSource.VEHICLE)
      fixture.service.stop()
      assertEquals(bridge.initialVariables, bridge.variables.first())
      fixture.service.start()
      assertEquals(bridge.initialVariables, bridge.variables.first())
    } finally { fixture.close() }
  }

  @Test fun arraysAreSupportedAndAvailabilityKeysAreRejected() {
    val fixture = Fixture()
    try {
      assertTrue("ARRAY" in NCarSceneBridge(fixture.registry, setOf("ARRAY")).keys)
      assertThrows(IllegalArgumentException::class.java) {
        NCarSceneBridge(fixture.registry, setOf("CUSTOM:SPEED:AVAILABLE"))
      }
    } finally { fixture.close() }
  }

  @Test fun differentCarsStartWithTheirOwnAvailabilitySnapshot() = runBlocking {
    val first = Fixture()
    val second = Fixture()
    try {
      val firstBridge = NCarSceneBridge(first.registry, setOf("CUSTOM:SPEED"))
      first.service.start()
      first.readings.value = NCarReading.Available(90f, NCarReadingSource.VEHICLE)
      assertEquals(NSceneValue.Number(90f), firstBridge.variables.first()["CUSTOM:SPEED"])
      val secondBridge = NCarSceneBridge(second.registry, firstBridge.keys)
      assertEquals(secondBridge.initialVariables, secondBridge.variables.first())
      first.service.releaseCar()
      assertEquals(firstBridge.initialVariables, firstBridge.variables.first())
    } finally { first.close(); second.close() }
  }

  private class Fixture {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    val readings = MutableStateFlow<NCarReading<Float>>(NCarReading.Unavailable("No reading"))
    private val property = object : NCarProperty<Float> {
      override val displayName = "Speed"
      override val requiredPermissions: Set<String>? = null
      override fun subscribeReadings(carService: NCarServiceBase, rate: NSensorRate) = readings
      override fun subscribe(carService: NCarServiceBase, rate: NSensorRate) = MutableSharedFlow<Float>()
      override suspend fun getProperty(carService: NCarServiceBase) = 0f
    }
    private val spec = object : NCarSpec {
      override val specName = "Fixture"
      override val signals = listOf(
        NCarSignal(NCarSignalDescriptor("CUSTOM:SPEED", NCarSignalType.NUMBER), property) {
          NCarSignalValue.Number(it)
        },
        NCarSignal(NCarSignalDescriptor("ARRAY", NCarSignalType.NUMBERS), property) {
          NCarSignalValue.Numbers(listOf(it))
        },
      )
      override fun providers(carService: NCarServiceBase) = emptyList<NCarPropertyProvider>()
      override suspend fun identify(carService: NCarServiceBase) = true
    }
    val service = NCarService<NCarSpec, Unit>(scope, listOf(spec), emptyMap()) {}
    init { service.loadCar() }
    val registry = requireNotNull(service.car).signals
    fun close() { service.releaseCar(); scope.cancel() }
  }
}
