package com.nevaxr.foundation.car.scene

import com.nevaxr.foundation.car.NCar
import com.nevaxr.foundation.car.NCarSpecGeneric
import com.nevaxr.foundation.car.setAmbientLight
import com.nevaxr.nui.scene.NSceneValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Content-to-car keys. Sensor keys are observations, never write destinations. */
object NCarCommandKeys {
  const val ambientLightHex = "COMMAND:AMBIENT_LIGHT:HEX"
  const val ambientLightSequence = "COMMAND:AMBIENT_LIGHT:SEQUENCE"
}

enum class NCarCommandStatus { APPLIED, IGNORED, REJECTED, FAILED }

/** APPLIED means the provider accepted the write, not confirmed physical hardware feedback. */
data class NCarCommandResult(val status: NCarCommandStatus, val message: String)

/** One content instance and one car target. Create a new session when either changes/reloads. */
class NCarSceneCommands internal constructor(private val writeAmbientHex: suspend (String) -> Unit) {
  val outputVariables: Map<String, NSceneValue> = mapOf(
    NCarCommandKeys.ambientLightHex to NSceneValue.Text(""),
    NCarCommandKeys.ambientLightSequence to NSceneValue.Number(0f),
  )
  private val mutex = Mutex()
  private var baselinePending = false
  private var lastSequence = 0f

  /** Accepts the same keyed snapshot from native Rive or WebGL. No content-specific callback. */
  suspend fun send(data: Map<String, NSceneValue>): NCarCommandResult = mutex.withLock {
    val unknown = data.keys.filter { it.startsWith("COMMAND:") && it !in outputVariables }
    if (unknown.isNotEmpty()) return@withLock NCarCommandResult(
      NCarCommandStatus.REJECTED, "Unsupported commands: ${unknown.joinToString()}")
    if (data.keys.none { it in outputVariables }) return@withLock NCarCommandResult(
      NCarCommandStatus.IGNORED, "No car command")
    val sequence = (data[NCarCommandKeys.ambientLightSequence] as? NSceneValue.Number)?.value
      ?: return@withLock NCarCommandResult(NCarCommandStatus.REJECTED, "Sequence must be a Number")
    // Integers are exact within this Float range. Default zero is deliberately inert.
    if (sequence < 0f || sequence > 16_777_215f || sequence % 1f != 0f)
      return@withLock NCarCommandResult(NCarCommandStatus.REJECTED, "Sequence must be an integer in 0..16777215")
    if (baselinePending) {
      baselinePending = false
      lastSequence = sequence
      return@withLock NCarCommandResult(NCarCommandStatus.IGNORED, "Current snapshot recorded")
    }
    if (sequence <= lastSequence) return@withLock NCarCommandResult(
      NCarCommandStatus.IGNORED, "Initial, repeated, or older command")
    val hex = (data[NCarCommandKeys.ambientLightHex] as? NSceneValue.Text)?.value
    if (hex == null || !hex.matches(Regex("#[0-9a-fA-F]{6}")))
      return@withLock NCarCommandResult(NCarCommandStatus.REJECTED, "Color must be #RRGGBB")
    // At most one attempt per sequence, including errors. A new sequence explicitly retries.
    lastSequence = sequence
    try {
      writeAmbientHex(hex.uppercase())
      NCarCommandResult(NCarCommandStatus.APPLIED, "Ambient color request accepted")
    } catch (error: CancellationException) {
      throw error
    } catch (error: Exception) {
      NCarCommandResult(NCarCommandStatus.FAILED, error.message ?: "Car command failed")
    }
  }

  companion object {
    /** Explicitly enables the supported ambient command for this selected generic car. */
    fun <Spec : NCarSpecGeneric, State> forCar(car: NCar<Spec, State>) =
      NCarSceneCommands { hex -> car.setAmbientLight(hex) }

    fun <Spec : NCarSpecGeneric, State> forCar(car: NCar<Spec, State>, ignoreInitialSnapshot: Boolean) =
      forCar(car).apply { baselinePending = ignoreInitialSnapshot }
  }
}
