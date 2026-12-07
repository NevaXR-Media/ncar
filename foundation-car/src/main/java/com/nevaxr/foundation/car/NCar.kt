package com.nevaxr.foundation.car

import kotlinx.coroutines.CoroutineScope
import timber.log.Timber

class NCar<BaseCarSpec: NCarSpec, CarState>(
    val scope: CoroutineScope,
    val spec: BaseCarSpec,
    private val service: NCarService<BaseCarSpec, CarState>,
    private val stateBuilder: (NCar<BaseCarSpec, CarState>) -> CarState
) {
    private var _requiredPermissions = mutableSetOf<String>()
    val requiredPermissions: Set<String> get() = _requiredPermissions
    val signals = NCarSignalRegistry(spec.signals, service, scope).also {
        _requiredPermissions.addAll(it.requiredPermissions)
    }
    val state = stateBuilder(this)

    fun <T> reader(property: NCarStateProperty<T>) = stateOf(property, NSensorRate.OnChange)

    suspend fun <T> setProperty(property: NCarPropertyWritable<T>, value: T) {
        property.write(service, value)
    }

    fun <T> stateOf(property: NCarStateProperty<T>, sensorRate: NSensorRate = NSensorRate.OnChange) =
        property.subscribeState(service, sensorRate).also {
          Timber.d("NCar state of property ${property.displayName} -> ${property.requiredPermissions}")
            property.requiredPermissions?.let(_requiredPermissions::addAll)
          Timber.d("NCar state of property _requiredPermissions $_requiredPermissions")
        }

    fun <T> stateFlowOf(property: NCarStateProperty<T>, sensorRate: NSensorRate = NSensorRate.OnChange) =
        property.subscribeStateFlow(service, sensorRate).also {
            property.requiredPermissions?.let(_requiredPermissions::addAll)
        }

    fun <T> flowOf(property: NCarProperty<T>, sensorRate: NSensorRate = NSensorRate.OnChange) =
        property.subscribe(service, sensorRate).also {
            property.requiredPermissions?.let(_requiredPermissions::addAll)
        }
}
/** Vehicle-independent ambient color API. Conversion belongs to the selected car spec. */
suspend fun <Spec : NCarSpecGeneric, State> NCar<Spec, State>.setAmbientLight(hex: String) {
    setProperty(spec.ambientLightControl, hex)
}

/** Sets an exact supported Togg color without exposing the service to callers. */
suspend fun <State> NCar<NCarSpecTogg, State>.setAmbientLight(color: NToggAmbientColor) {
    setProperty(spec.ambientLightColorControl, color)
}
