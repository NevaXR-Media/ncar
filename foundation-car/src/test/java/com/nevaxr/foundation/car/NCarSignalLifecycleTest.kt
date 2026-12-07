package com.nevaxr.foundation.car

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test

class NCarSignalLifecycleTest {
  @Test fun stateBuilderCanUseRegistryAndServiceOwnsItsLifecycle() {
    val source = ReadingProvider()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    val spec = Spec(source)
    val service = NCarService<NCarSpec, NCarSignalRegistry>(
      scope, listOf(spec), mapOf(ReadingProvider::class to { source }), { it.signals }
    )
    try {
      service.loadCar()
      val car = requireNotNull(service.car)
      assertSame(car.signals, car.state)
      assertTrue("custom.permission" in car.requiredPermissions)
      assertEquals(NCarSignalStatus.UNAVAILABLE, car.signals.current("VALUE").status)
      service.start()
      assertEquals(NCarSignalValue.Number(1f), car.signals.current("VALUE").value)
      service.stop()
      assertNull(car.signals.current("VALUE").value)
      service.start()
      assertEquals(NCarSignalValue.Number(2f), car.signals.current("VALUE").value)
      service.releaseCar()
      assertNull(car.signals.current("VALUE").value)
      service.loadCar()
      service.start()
      assertNotSame(car.signals, service.car?.signals)
      assertNull(car.signals.current("VALUE").value)
      assertEquals(NCarSignalStatus.AVAILABLE, service.car?.signals?.current("VALUE")?.status)
    } finally { service.releaseCar(); scope.cancel() }
  }

  @Test fun stoppingWhileProviderStartsDoesNotPublishLateValues() {
    val source = ReadingProvider().apply { gate = CompletableDeferred() }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    val service = NCarService<NCarSpec, Unit>(
      scope, listOf(Spec(source)), mapOf(ReadingProvider::class to { source }), {}
    )
    try {
      service.loadCar()
      service.start()
      val registry = requireNotNull(service.car).signals
      service.stop()
      source.gate!!.complete(Unit)
      assertNull(registry.current("VALUE").value)
      source.gate = null
      service.start()
      assertEquals(NCarSignalStatus.AVAILABLE, registry.current("VALUE").status)
    } finally { service.releaseCar(); scope.cancel() }
  }

  private class Spec(private val source: ReadingProvider) : NCarSpec {
    override val specName = "Custom car"
    override val signals = listOf(NCarSignal(
      NCarSignalDescriptor("VALUE", NCarSignalType.NUMBER), source.property,
    ) { NCarSignalValue.Number(it) })
    override fun providers(carService: NCarServiceBase) = listOf(source)
    override suspend fun identify(carService: NCarServiceBase) = true
  }

  private class ReadingProvider : NCarPropertyProvider {
    val readings = MutableStateFlow<NCarReading<Float>>(NCarReading.Unavailable("Not started"))
    var gate: CompletableDeferred<Unit>? = null
    var starts = 0
    val property = object : NCarProperty<Float> {
      override val displayName = "Custom reading"
      override val requiredPermissions = setOf("custom.permission")
      override fun subscribeReadings(carService: NCarServiceBase, rate: NSensorRate) = readings
      override fun subscribe(carService: NCarServiceBase, rate: NSensorRate) = MutableSharedFlow<Float>()
      override suspend fun getProperty(carService: NCarServiceBase) = starts.toFloat()
    }
    override suspend fun start() {
      gate?.await()
      starts++
      readings.value = NCarReading.Available(starts.toFloat(), NCarReadingSource.VEHICLE)
    }
    override fun stop() {
      readings.value = NCarReading.Unavailable("Stopped")
    }
  }
}
