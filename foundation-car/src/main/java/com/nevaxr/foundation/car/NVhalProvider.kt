package com.nevaxr.foundation.car

import android.car.Car
import android.car.hardware.CarPropertyValue
import android.car.hardware.property.CarPropertyManager
import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/** Shares one VHAL subscription per key between typed UI state and keyed signals. */
class NVhalProvider(
  context: Context,
  private val scope: CoroutineScope,
  val forceInitialRead: Boolean,
) : NCarPropertyProvider {
  private val car = Car.createCar(context)
  private val propertyManager = car.getCarManager(Car.PROPERTY_SERVICE) as CarPropertyManager
  private val subscriptions = mutableMapOf<NVhalKey, VhalPropertySubscription<*>>()
  private var isRunning = false

  override fun release() {
    stop()
    car.disconnect()
    subscriptions.clear()
  }

  fun <Raw> subscribe(
    key: NVhalKey,
    rate: NSensorRate,
    handler: suspend (CarPropertyValue<Raw>) -> Unit,
  ) {
    subscribeResult<Raw>(key, rate) { result ->
      val property = result.getOrNull()
      @Suppress("DEPRECATION")
      if (property != null && property.status == CarPropertyValue.STATUS_AVAILABLE) {
        handler(property)
      }
    }
  }

  /** Includes registration, permission, lifecycle, and sensor callback failures. */
  @Suppress("UNCHECKED_CAST")
  fun <Raw> subscribeResult(
    key: NVhalKey,
    rate: NSensorRate,
    handler: suspend (Result<CarPropertyValue<Raw>>) -> Unit,
  ) {
    val subscription = subscriptions.getOrPut(key) {
      VhalPropertySubscription<Raw>(key, scope, forceInitialRead)
    } as VhalPropertySubscription<Raw>
    val rateChanged = subscription.addHandler(rate, handler)
    if (isRunning) scope.launch {
      if (!isRunning) return@launch
      if (rateChanged) subscription.stop(propertyManager)
      subscription.start(propertyManager)
    }
  }

  suspend fun <Raw> getProperty(key: NVhalKey) = withContext(Dispatchers.IO) {
    propertyManager.getProperty<Raw>(key.id, key.areaId)
  }

  suspend fun setIntProperty(key: NVhalKey, value: Int) = withContext(Dispatchers.IO) {
    propertyManager.setIntProperty(key.id, key.areaId, value)
  }

  suspend fun setFloatProperty(key: NVhalKey, value: Float) = withContext(Dispatchers.IO) {
    propertyManager.setFloatProperty(key.id, key.areaId, value)
  }

  override suspend fun start() {
    if (isRunning) return
    isRunning = true
    coroutineScope {
      subscriptions.values.toList().map { async { it.start(propertyManager) } }.awaitAll()
    }
  }

  override fun stop() {
    isRunning = false
    subscriptions.values.forEach { it.stop(propertyManager) }
  }
}

private class VhalPropertySubscription<Raw>(
  val key: NVhalKey,
  val scope: CoroutineScope,
  val forceInitialRead: Boolean,
) {
  private var rate = NSensorRate.OnChange
  private var generation = 0
  private var running = false
  private var callback: CarPropertyManager.CarPropertyEventCallback? = null
  private var latest: Result<CarPropertyValue<Raw>>? = null
  private val handlers = mutableListOf<suspend (Result<CarPropertyValue<Raw>>) -> Unit>()

  fun addHandler(
    rate: NSensorRate,
    handler: suspend (Result<CarPropertyValue<Raw>>) -> Unit,
  ): Boolean {
    handlers.add(handler)
    val changed = rate > this.rate
    if (changed) this.rate = rate
    val epoch = generation
    latest?.let { result -> scope.launch {
      if (generation == epoch) handler(result)
    } }
    return changed
  }

  private fun publish(result: Result<CarPropertyValue<Raw>>, epoch: Int) {
    scope.launch {
      if (generation != epoch) return@launch
      latest = result
      handlers.toList().forEach { handler ->
        if (generation != epoch) return@launch
        try {
          handler(result)
        } catch (error: Exception) {
          if (error is CancellationException) throw error
          Timber.e(error, "Car property handler failed for %s", key.name)
        }
      }
    }
  }

  @Suppress("DEPRECATION", "UNCHECKED_CAST")
  suspend fun start(manager: CarPropertyManager) = withContext(Dispatchers.Main) {
    if (running) return@withContext
    running = true
    val epoch = ++generation
    val listener = object : CarPropertyManager.CarPropertyEventCallback {
      override fun onChangeEvent(value: CarPropertyValue<*>?) {
        value?.takeIf { key.areaId == 0 || key.areaId == it.areaId }?.let { publish(Result.success(it as CarPropertyValue<Raw>), epoch) }
      }
      override fun onErrorEvent(propertyId: Int, areaId: Int) {
        if (key.areaId != 0 && areaId != key.areaId) return
        publish(Result.failure(IllegalStateException(
          "Vehicle property unavailable: $propertyId, area $areaId"
        )), epoch)
      }
    }
    callback = listener
    try {
      if (forceInitialRead) {
        val initial = try {
          Result.success(withContext(Dispatchers.IO) {
            manager.getProperty<Raw>(key.id, key.areaId)
          })
        } catch (error: Exception) {
          if (error is CancellationException) throw error
          Result.failure(error)
        }
        if (generation != epoch) return@withContext
        publish(initial, epoch)
      }
      check(manager.registerCallback(listener, key.id, rate.raw)) {
        "Vehicle property subscription was rejected: ${key.name}"
      }
    } catch (error: Exception) {
      if (error is CancellationException) {
        if (generation == epoch) stop(manager)
        throw error
      }
      if (generation == epoch) {
        running = false
        publish(Result.failure(error), epoch)
      }
    }
  }

  fun stop(manager: CarPropertyManager) {
    running = false
    val epoch = ++generation
    latest = null
    callback?.let {
      try {
        manager.unregisterCallback(it, key.id)
      } catch (error: Exception) {
        Timber.e(error, "Vehicle property unsubscribe failed: %s", key.name)
      }
    }
    callback = null
    publish(Result.failure(IllegalStateException("Car providers are stopped")), epoch)
  }
}
