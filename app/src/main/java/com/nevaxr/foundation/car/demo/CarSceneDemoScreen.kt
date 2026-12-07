package com.nevaxr.foundation.car.demo

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nevaxr.foundation.car.scene.NCarScene
import com.nevaxr.nui.scene.NSceneContent
import com.nevaxr.nui.scene.NSceneType
import com.nevaxr.nui.scene.NSceneState
import com.nevaxr.nui.scene.rememberNSceneController

@Composable
fun CarSceneDemoScreen(state: CarState, onBack: () -> Unit, modifier: Modifier = Modifier) {
  // Intentionally empty; the caller supplies content type and its scene URL.
  var url by rememberSaveable { mutableStateOf("") }
  var type by rememberSaveable { mutableStateOf(NSceneType.RIVE) }
  var loadedType by rememberSaveable { mutableStateOf(NSceneType.RIVE) }
  var loadedUrl by rememberSaveable { mutableStateOf<String?>(null) }
  var error by remember { mutableStateOf<String?>(null) }
  var lastEvent by remember { mutableStateOf<String?>(null) }
  var ambientCommands by rememberSaveable { mutableStateOf(false) }
  var lastCommand by remember { mutableStateOf<String?>(null) }
  val controller = rememberNSceneController()
  val sceneState by controller.state.collectAsState()
  val bridge = remember(state, ambientCommands) {
    state.sceneBridge(ambientCommands)
  }
  Column(modifier.padding(24.dp).verticalScroll(rememberScrollState())) {
    TextButton(onClick = onBack) { Text("Back to dashboard") }
    Text("Scene", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      NSceneType.entries.forEach { option ->
        FilterChip(
          selected = type == option,
          onClick = { type = option },
          label = { Text(if (option == NSceneType.RIVE) "Rive" else "WebGL") },
        )
      }
    }
    Row {
      Text("Allow content to change ambient light", Modifier.weight(1f))
      Switch(checked = ambientCommands, onCheckedChange = {
        ambientCommands = it
        lastCommand = null
      })
    }
    OutlinedTextField(
      value = url,
      onValueChange = { url = it; error = null },
      label = { Text(if (type == NSceneType.RIVE) "Rive .riv URL (HTTPS)" else "WebGL page URL (HTTPS)") },
      placeholder = { Text("Add a URL for the selected content type") },
      modifier = Modifier.fillMaxWidth(),
      singleLine = true,
      isError = error != null,
    )
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(enabled = url.isNotBlank(), onClick = {
        runCatching { NSceneContent.fromUrl(type, url.trim()) }.fold(
          onSuccess = { loadedUrl = url.trim(); loadedType = type; controller.reload(); lastEvent = null },
          onFailure = { error = "Enter a valid HTTPS URL" },
        )
      }) { Text("Load scene") }
      if (loadedUrl != null) TextButton(onClick = { loadedUrl = null }) { Text("Unload") }
    }
    Text("Scene variables: " + bridge.requiredVariables.joinToString())
    Text("Generic speed input: 0..1 · Gear: " + state.gear)
    Spacer(Modifier.height(12.dp))
    val source = loadedUrl
    if (source == null) {
      Text("Add a scene URL to connect the car signals.")
    } else {
      NCarScene(
        content = NSceneContent.fromUrl(loadedType, source),
        bridge = bridge,
        controller = controller,
        modifier = Modifier.fillMaxWidth().height(360.dp),
        onEvent = { lastEvent = it.name + ": " + it.data.toString() },
        onCommandResult = { lastCommand = "${it.status}: ${it.message}" },
        loading = { CircularProgressIndicator() },
        failure = { failure ->
          Column {
            Text(failure.message, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = controller::reload) { Text("Retry") }
          }
        },
      )
      (sceneState as? NSceneState.Ready)?.missingVariables?.takeIf { it.isNotEmpty() }?.let {
        Text("Missing scene variables: " + it.joinToString())
      }
      lastEvent?.let { Text("Last scene event: $it") }
      lastCommand?.let { Text("Last car command: $it") }
    }
  }
}
