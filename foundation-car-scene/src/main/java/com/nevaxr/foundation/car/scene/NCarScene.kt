package com.nevaxr.foundation.car.scene

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nevaxr.nui.scene.NSceneController
import com.nevaxr.nui.scene.NSceneEvent
import com.nevaxr.nui.scene.NSceneState
import com.nevaxr.nui.scene.NScene
import com.nevaxr.nui.scene.NSceneContent
import com.nevaxr.nui.scene.rememberNSceneController

@Composable
fun NCarScene(
  content: NSceneContent,
  bridge: NCarSceneBridge,
  modifier: Modifier = Modifier,
  controller: NSceneController = rememberNSceneController(),
  playing: Boolean = true,
  onEvent: (NSceneEvent) -> Unit = {},
  loading: @Composable () -> Unit = {},
  failure: @Composable (NSceneState.Failed) -> Unit = {},
  onCommandResult: (NCarCommandResult) -> Unit = {},
) {
  // Switching cars discards both the old collector snapshot and its native scene bindings.
  key(bridge, content) {
    var commands by remember { mutableStateOf(bridge.newCommandSession()) }
    val scope = key(commands) { rememberCoroutineScope() }
    val sceneState by controller.state.collectAsState()
    LaunchedEffect(sceneState) {
      if (sceneState == NSceneState.Loading) commands = bridge.newCommandSession()
    }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    // A resumed collector must start unavailable, never with its previous session's reading.
    val variables by key(resumed) {
      bridge.variables.collectAsStateWithLifecycle(
        initialValue = bridge.initialVariables,
        minActiveState = Lifecycle.State.RESUMED,
      )
    }
    NScene(
      content = content,
      variables = variables,
      modifier = modifier,
      controller = controller,
      requiredVariables = bridge.requiredVariables,
      playing = playing,
      outputVariables = commands?.outputVariables.orEmpty(),
      onEvent = { event ->
        val session = commands
        if (session != null) scope.launch {
          val result = session.send(event.data)
          if (result.status != NCarCommandStatus.IGNORED) onCommandResult(result)
        }
        onEvent(event)
      },
      loading = loading,
      failure = failure,
    )
  }
}
