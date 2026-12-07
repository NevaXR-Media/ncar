package com.nevaxr.foundation.car.scene

import com.nevaxr.nui.scene.NSceneValue
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class NCarSceneCommandsTest {
  private fun command(sequence: Float, hex: String = "#12abEF") = mapOf(
    NCarCommandKeys.ambientLightHex to NSceneValue.Text(hex),
    NCarCommandKeys.ambientLightSequence to NSceneValue.Number(sequence),
  )

  @Test fun defaultsDuplicatesAndOldSnapshotsNeverWrite() = runBlocking {
    val writes = mutableListOf<String>()
    val session = NCarSceneCommands { writes += it }
    assertEquals(NCarCommandStatus.IGNORED, session.send(command(0f)).status)
    assertEquals(NCarCommandStatus.APPLIED, session.send(command(2f)).status)
    session.send(command(2f, "#FFFFFF"))
    session.send(command(1f))
    assertEquals(listOf("#12ABEF"), writes)
    assertEquals(NCarCommandStatus.APPLIED, session.send(command(3f)).status)
    assertEquals(2, writes.size)
  }

  @Test fun invalidOrUnknownCommandsAndSensorDataCannotWrite() = runBlocking {
    val session = NCarSceneCommands { fail("Unexpected car write") }
    for (data in listOf(command(1.5f), command(-1f), command(16777216f), command(1f, "RED"),
      command(1f, "#FFFFFFFF"), mapOf(NCarCommandKeys.ambientLightHex to NSceneValue.Text("#000000")),
      command(1f) + ("COMMAND:SPEED:GENERIC" to NSceneValue.Number(1f)))) {
      assertEquals(NCarCommandStatus.REJECTED, session.send(data).status)
    }
    assertEquals(NCarCommandStatus.IGNORED, session.send(mapOf(
      "SENSOR:SPEED:GENERIC" to NSceneValue.Number(1f))).status)
  }

  @Test fun concurrentSamplesWriteOnceAndFreshSessionsHaveIndependentSequences() = runBlocking {
    var writes = 0
    val session = NCarSceneCommands { delay(5); writes++ }
    coroutineScope { repeat(10) { launch { session.send(command(1f)) } } }
    assertEquals(1, writes)
    val next = NCarSceneCommands { writes++ }
    next.send(command(1f))
    assertEquals(2, writes)
  }

  @Test fun failureRequiresNewSequenceAndCancellationPropagates() = runBlocking {
    var attempts = 0
    val session = NCarSceneCommands { attempts++; error("Unavailable") }
    assertEquals(NCarCommandStatus.FAILED, session.send(command(1f)).status)
    assertEquals(NCarCommandStatus.IGNORED, session.send(command(1f)).status)
    session.send(command(2f))
    assertEquals(2, attempts)
    try {
      NCarSceneCommands { throw CancellationException("Stopped") }.send(command(1f))
      fail("Must propagate cancellation")
    } catch (_: CancellationException) { }
  }
}
