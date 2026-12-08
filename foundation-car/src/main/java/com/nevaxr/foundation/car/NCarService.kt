package com.nevaxr.foundation.car

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import timber.log.Timber
import kotlin.reflect.KClass

interface NCarServiceBase {

  fun <T : NCarPropertyProvider> propertyProviderOf(klass: KClass<T>): T
  fun <T : NCarPropertyProvider> propertyProviderOfOrNull(klass: KClass<T>): T?
}

class NCarService<BaseCarSpec : NCarSpec, CarState>(
  private val scope: CoroutineScope,
  private val specs: List<BaseCarSpec>,
  private val providerLoaders: Map<KClass<*>, suspend () -> NCarPropertyProvider>,
  private val carStateBuilder: (NCar<BaseCarSpec, CarState>) -> CarState
) : NCarServiceBase {

  private val _state = MutableStateFlow<State<BaseCarSpec, CarState>>(Loading())
  val state get() = _state.asStateFlow()

  val car get() = (state.value as? Ready)?.car
  val isReady get() = state.value is Ready
  val isLoading get() = state.value is Loading

  suspend fun awaitReady() = _state.mapNotNull { state ->
    when (state) {
      is Ready -> Result.success(state.car)
      is Unavailable -> Result.failure(Exception("CarService is not available"))
      else -> null
    }
  }.first()

  private var propertyProviders = mapOf<KClass<*>, NCarPropertyProvider>()
  override fun <T : NCarPropertyProvider> propertyProviderOf(klass: KClass<T>): T {
    return propertyProviders[klass] as T
  }

  override fun <T : NCarPropertyProvider> propertyProviderOfOrNull(klass: KClass<T>): T? {
    return propertyProviders[klass] as? T
  }

  private var loadJob: Job? = null

  fun loadCar() {
    if (isReady || loadJob?.isActive == true) {
      return
    }

    Timber.d("Loading car...")

    loadJob = scope.launch {
      val pending = java.util.concurrent.ConcurrentHashMap<KClass<*>, NCarPropertyProvider>()
      try {
        coroutineScope {
          providerLoaders.map { (key, load) ->
            launch {
              try {
                pending[key] = load()
              } catch (cancelled: CancellationException) {
                throw cancelled
              } catch (error: Exception) {
                Timber.e(error, "Property provider %s loading failed", key.simpleName)
              }
            }
          }.joinAll()
        }
        ensureActive()
        propertyProviders = pending.toMap()
        pending.clear()
      } finally {
        pending.values.forEach { it.release() }
      }

      val foundSpec = specs.firstOrNull { spec ->
        val result = runCatching { spec.identify(this@NCarService) }
        result.getOrNull() == true
      }

      ensureActive()
      if (foundSpec != null) {
        Timber.d("Car spec identified: ${foundSpec.specName}")

        val car = NCar(scope, foundSpec, this@NCarService, carStateBuilder)
        Timber.d("Car state is ready")

        _state.value = Ready(car)
      } else {
        Timber.w("None of car specs matched the current device, Car service is unavailable")
        _state.value = Unavailable()
      }
    }
  }

  private var isProvidersRunning = false
  private var startJob: Job? = null
  private var startGeneration = 0
  fun start() {
    if (startJob?.isActive == true || isProvidersRunning) return
    val generation = ++startGeneration
    startJob = scope.launch {
      val activeCar = awaitReady().getOrThrow()
      activeCar.signals.setActive(true)
      try {
        activeCar.spec.providers(this@NCarService).forEach { it.start() }
        ensureActive()
        if (generation == startGeneration) isProvidersRunning = true
      } catch (error: Exception) {
        if (generation == startGeneration) {
          activeCar.signals.setActive(false)
          activeCar.spec.providers(this@NCarService).forEach { it.stop() }
        }
        if (error is CancellationException) throw error
        Timber.e(error, "Car providers failed to start")
      }
    }
  }

  fun stop() {
    startGeneration++
    startJob?.cancel()
    startJob = null
    car?.signals?.setActive(false)
    car?.spec?.providers(this)?.forEach { it.stop() }
    isProvidersRunning = false
  }

  fun releaseCar() {
    loadJob?.cancel()
    loadJob = null
    stop()
    car?.signals?.close()
    propertyProviders.values.forEach { it.release() }
    propertyProviders = emptyMap()
    _state.tryEmit(Loading())
  }

  sealed interface State<BaseCarSpec : NCarSpec, CarState>
  class Loading<BaseCarSpec : NCarSpec, CarState> : State<BaseCarSpec, CarState>
  class Unavailable<BaseCarSpec : NCarSpec, CarState> : State<BaseCarSpec, CarState>
  data class Ready<BaseCarSpec : NCarSpec, CarState>(val car: NCar<BaseCarSpec, CarState>) :
    State<BaseCarSpec, CarState>

  class Builder<BaseCarSpec : NCarSpec, CarState>(private val scope: CoroutineScope) {

    val providerLoaders = mutableMapOf<KClass<*>, suspend () -> NCarPropertyProvider>()
    val specs = mutableListOf<BaseCarSpec>()

    inline fun <reified T : NCarPropertyProvider> addProvider(noinline provider: suspend () -> T): Builder<BaseCarSpec, CarState> {
      providerLoaders[T::class] = provider
      return this
    }

    fun addCarSpec(spec: BaseCarSpec): Builder<BaseCarSpec, CarState> {
      specs.add(spec)
      return this
    }

    fun build(carStateBuilder: (NCar<BaseCarSpec, CarState>) -> CarState) =
      NCarService(scope, specs, providerLoaders, carStateBuilder)
  }

  companion object {

    fun <CarState> buildAndroidAutoGeneric(
      context: Context,
      scope: CoroutineScope,
      forceInitialPropertyRead: Boolean = false,
      carStateBuilder: (NCar<NCarSpecGeneric, CarState>) -> CarState
    ): NCarService<NCarSpecGeneric, CarState> =
      buildAndroidAutoGeneric(context, scope, forceInitialPropertyRead, selectedSignals = null, carStateBuilder = carStateBuilder)

    fun <CarState> buildAndroidAutoGeneric(
      context: Context,
      scope: CoroutineScope,
      forceInitialPropertyRead: Boolean = false,
      selectedSignals: Set<String>?,
      ddsTransport: NCarDdsTransport? = null,
      carStateBuilder: (NCar<NCarSpecGeneric, CarState>) -> CarState
    ): NCarService<NCarSpecGeneric, CarState> {
      val spec = if (selectedSignals == null) NCarSpecTogg else object : NCarSpecGeneric by NCarSpecTogg {
        override val signals = NCarSpecTogg.signals.filter { it.key in selectedSignals }
      }
      return Builder<NCarSpecGeneric, CarState>(scope)
        .addCarSpec(spec)
        .apply {
          val ddsFields = requestedDdsFields(selectedSignals)
          if (ddsFields.isNotEmpty()) {
            if (ddsTransport != null) addProvider { NCarDdsProvider(scope, ddsFields, ddsTransport) }
            else Timber.w("DDS signals requested without foundation-car-dds transport; they stay unavailable")
          }
          if (selectedSignals == null || spec.signalKeys.courseDegrees in selectedSignals)
            addProvider { NCarCourseProvider(context, scope) }
        }
        .addProvider { NVhalProvider(context, scope, forceInitialPropertyRead) }
        .addProvider { TruIdAccountManagerProvider(context, scope) }
        .build(carStateBuilder)
    }

    fun <CarState> buildTogg(
      context: Context,
      scope: CoroutineScope,
      carStateBuilder: (NCar<NCarSpecTogg, CarState>) -> CarState
    ): NCarService<NCarSpecTogg, CarState> {
      return Builder<NCarSpecTogg, CarState>(scope)
        .addCarSpec(NCarSpecTogg)
        .addProvider { NVhalProvider(context, scope, true) }
        .addProvider { NCarCourseProvider(context, scope) }
        .addProvider { DemoPropertyProvider() }
        .addProvider { TruIdAccountManagerProvider(context, scope) }
        .build(carStateBuilder)
    }
  }
}

/** Null preserves the legacy VHAL/GNSS service. DDS is enabled only by explicit signal keys. */
internal fun requestedDdsFields(selectedSignals: Set<String>?): List<NCarDdsField> =
    NCarDdsField.entries.filter { selectedSignals?.contains(it.descriptor.key) == true }
