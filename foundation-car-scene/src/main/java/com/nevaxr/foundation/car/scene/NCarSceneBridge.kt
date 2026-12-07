package com.nevaxr.foundation.car.scene

import com.nevaxr.foundation.car.NCarSignalRegistry
import com.nevaxr.foundation.car.NCar
import com.nevaxr.foundation.car.NCarSpecGeneric
import com.nevaxr.foundation.car.NCarSignalValue
import com.nevaxr.nui.scene.NSceneValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The same selected signal snapshot can feed either content renderer. */
class NCarSceneBridge(registry: NCarSignalRegistry, keys: Set<String>) {
  private var commandFactory: (() -> NCarSceneCommands)? = null
  /** Commands are enabled explicitly by [forCar]; each content instance owns its sequence. */
  fun newCommandSession(): NCarSceneCommands? = commandFactory?.invoke()
  val keys = keys.toSet()
  val requiredVariables: Set<String> = this.keys + this.keys.map { "$it:AVAILABLE" }
  val initialVariables: Map<String, NSceneValue> = this.keys.associate {
    "$it:AVAILABLE" to NSceneValue.Boolean(false)
  }
  val variables: Flow<Map<String, NSceneValue>> = registry.variables(this.keys).map { snapshot ->
    snapshot.mapValues { (_, value) -> value.toSceneValue() }
  }

  companion object {
    fun <Spec : NCarSpecGeneric, State> forCar(
      car: NCar<Spec, State>,
      keys: Set<String>,
      enableAmbientCommands: Boolean = false,
    ) = NCarSceneBridge(car.signals, keys).apply {
      if (enableAmbientCommands) commandFactory = { NCarSceneCommands.forCar(car) }
    }
  }
}

internal fun NCarSignalValue.toSceneValue(): NSceneValue = when (this) {
  is NCarSignalValue.Number -> NSceneValue.Number(value)
  is NCarSignalValue.Boolean -> NSceneValue.Boolean(value)
  is NCarSignalValue.Text -> NSceneValue.Text(value)
  is NCarSignalValue.Numbers -> NSceneValue.Numbers(value.toList())
  is NCarSignalValue.Booleans -> NSceneValue.Booleans(value.toList())
}
