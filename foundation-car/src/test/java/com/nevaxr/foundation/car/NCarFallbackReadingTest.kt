package com.nevaxr.foundation.car

import kotlin.reflect.KClass
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class NCarFallbackReadingTest {
  @Test fun demoIsNotInitialStateAndVehicleFailuresDoNotRestoreDemo() = runBlocking {
    val demo = DemoPropertyProvider()
    val service = object : NCarServiceBase {
      @Suppress("UNCHECKED_CAST")
      override fun <T : NCarPropertyProvider> propertyProviderOfOrNull(klass: KClass<T>): T? =
        if (klass == DemoPropertyProvider::class) demo as T else null
      override fun <T : NCarPropertyProvider> propertyProviderOf(klass: KClass<T>): T =
        requireNotNull(propertyProviderOfOrNull(klass))
    }
    var primary: ((NCarReading<Float>) -> Unit)? = null
    val property = FallbackStateProperty(
      displayName = "Speed",
      requiredPermissions = null,
      initialValue = 0f,
      subscribePrimary = { _, _, _ -> },
      subscribeFallback = { _, _, emit -> demo.subscribeSpeed(emit) },
      readPrimary = { 1f },
      readFallback = { demo.currentSpeedMetersPerSecond() },
      subscribePrimaryReadings = { _, _, emit -> primary = emit },
    )
    val readings = property.subscribeReadings(service, NSensorRate.UI)
    assertTrue(readings.value is NCarReading.Unavailable)
    demo.start()
    assertEquals(NCarReadingSource.DEMO,
      (readings.value as NCarReading.Available).source)
    assertEquals(0f, (readings.value as NCarReading.Available).value, 0f)
    primary!!(NCarReading.Available(10f, NCarReadingSource.VEHICLE))
    demo.setSpeedMetersPerSecond(20f)
    assertEquals(10f, (readings.value as NCarReading.Available).value, 0f)
    primary!!(NCarReading.Unavailable("Permission denied"))
    demo.setSpeedMetersPerSecond(30f)
    assertTrue(readings.value is NCarReading.Unavailable)
    demo.release()
  }
}
