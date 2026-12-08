# Car ↔ content bridge

The optional `foundation-car-scene` module connects any `NCarSpecGeneric` to native
Rive or WebGL. The contract does not depend on a particular application or visual design.

- [Content creator guide](RIVE_CONTENT_CREATOR_GUIDE.md)
- [Complete keys, types, units, and directions](RIVE_CAR_KEYS.md)
- [Sensor catalog](SIGNALS.md)

`NCarSceneBridge(car.signals, keys)` is read-only. To enable the shared ambient command:

```kotlin
val bridge = remember(car) {
  NCarSceneBridge.forCar(car,
    keys = setOf(car.spec.signalKeys.speedGeneric, car.spec.signalKeys.ambientLight),
    enableAmbientCommands = true,
  )
}
NCarScene(content = content, bridge = bridge, onCommandResult = { result ->
  // APPLIED is provider acceptance. Observe sensors for physical feedback.
})
```

Import the car adapter from `com.nevaxr.foundation.car.scene` and the renderer types
from `com.nevaxr.nui.scene`. Use `NSceneType.RIVE` or `NSceneType.WEBGL` explicitly.
Rive accepts a bundled `NRiveSource.Asset` or an HTTPS `NRiveSource.Url` pointing at `.riv`.
WebGL accepts an HTTPS page or an app asset implementing the Foundation message bridge.

Selected sensor snapshots preserve their keys, values, and `:AVAILABLE` companions.
Native Rive maps top-level scalar View Model properties. WebGL also supports arrays.
Unavailable readings are omitted; real zero remains available. Commands use separate
`COMMAND:` keys, never sensor writes. The current shared allowlist only dispatches
ambient hex colors; unknown command names and malformed values are rejected.

`NCarScene` collects readings while resumed and passes enabled command output snapshots
to an instance-owned `NCarSceneCommands`. It replaces sessions on content/target changes
and reloads. Each sequence is attempted at most once. A failure requires a new sequence
to retry; cancellation is propagated. Commands disabled is the default. Permission and
hardware support are still the selected provider's responsibility.

Custom `NScene` hosts may use `bridge.newCommandSession()`, its `outputVariables`, and
`session.send(event.data)`. Create a fresh session for each content load and selected car,
and launch dispatch in the content's coroutine scope. Do not share sessions among
simultaneous content instances. Rive outputs default to 250 ms sampled latest snapshots,
not a reliable queue. WebGL can send the same map in a `scene.variables` event.

Foundation owns rendering and transport. `foundation-car` owns vehicle specs and sensors;
`foundation-car-scene` owns car command dispatch. Live and manual providers use the same
contract. No car-specific code belongs in `nui-scene`.

The sibling `nfoundation-android` checkout is selected automatically for local builds;
`nfoundationAndroidDir` overrides its location. An explicit `nfoundationVersion` selects
published artifacts. Validate the bridge with `:foundation-car-scene:testDebugUnitTest`.

## Reference behavior

UnityLibrary `UnityPlayerManager.unityEventListener.onAmbientSet` receives a hex string;
ModeArtInteractive `UnityPlayerView` maps it to a nearest Togg color when its lighting
option is enabled. This bridge exposes that supported vehicle write through keyed data.
Audio/lifecycle Unity callbacks are not part of the vehicle write contract.

## Setup and dependency selection

Use JDK 21, Android SDK platform 37.2, and the checked-in Gradle wrapper. The normal
layout is two sibling checkouts on `feature/rive-implementation`:

```text
Android/
  nfoundation-android/
  nfoundation-car/
```

The car settings include only `foundation-car` and `foundation-car-scene` plus the demo.
There is no Spline module or Spline runtime dependency. The local composite substitutes
`com.nevaxr:nui-scene:local` with the sibling's `:nui-scene` project. Override its location
with `-PnfoundationAndroidDir=/absolute/path/to/nfoundation-android`.

For an application using these sources directly, depend on `project(":foundation-car-scene")`.
If embedding the modules in another settings file, include `foundation-car` as well and
substitute `com.nevaxr:nui-scene` with the Foundation composite's `:nui-scene` project.
An explicit `-PnfoundationVersion=<version>` opts into published dependencies; use it only
once that version is confirmed to contain `nui-scene`. Publication is a separate manual main-only workflow; see [RELEASING.md](RELEASING.md).

## Content setup

Use a bundled file for offline content:

```kotlin
val content = NSceneContent.Rive(NRiveSource.Asset("content.riv"))
```

Place it at `app/src/main/assets/content.riv`. For downloaded content:

```kotlin
val content = NSceneContent.fromUrl(NSceneType.RIVE, "https://your-host/content.riv")
```

The URL must be HTTPS and return the exported `.riv` bytes, not an editor page. Declare
exact, case-sensitive top-level View Model names and types, a default instance, and a
default state machine/artboard. Use the creator guide to choose required inputs; no
particular animation or artboard name is hardcoded. Native Rive supports Number, String,
and Boolean bindings. An arbitrary file will not respond unless it declares the expected keys.

The application owns `NCarService` startup/stop/release and vehicle permissions. Reuse its
ready `NCar` when creating the bridge; the renderer does not create another vehicle service.
A manual spec and a live spec use identical keys, but should be selected as separate sources.

## Automated checks

From the car SDK root:

```sh
./gradlew :foundation-car:testDebugUnitTest :foundation-car-scene:testDebugUnitTest
./gradlew -PincludeDemo=true :foundation-car-scene:assembleDebug :app:assembleDebug
```

The core tests cover signal conversion, availability, lifecycle, fallback behavior, and
ambient palette mapping. Bridge tests cover snapshot types, disconnected readings, invalid
commands, sequence deduplication, concurrent delivery, failure retry, and cancellation.
They do not prove physical VHAL writes or native GPU compatibility. The SDK demo currently
reads local signing properties at configuration time; provide the team's development
`keystore.properties` and `platform.keystore` without committing either file.

From the Foundation SDK root:

```sh
./gradlew :nui-scene:assembleDebug :nui-scene:testDebugUnitTest
node --test nui-scene/web/nfoundation-scene.test.mjs
```

See the Foundation `nui-scene/README.md` for renderer integration and device-check steps.

## Manual acceptance test

1. Open **Scene** in NCarDemo, select **Rive**, and load an HTTPS export declaring
   generic speed, gear, ambient color, and the corresponding `:AVAILABLE` flags.
2. Check that unavailable readings use your authored fallback. A zero speed with
   availability true must remain distinguishable from an unavailable speed.
3. Supply known speed/gear values through a manual spec or a vehicle simulator. Confirm
   your authored visuals respond; generic speed remains 0..1 for both driving directions.
4. For a file that declares the command pair, enable **Allow content to change ambient
   light**. Set a valid hex and increment the sequence together. Check the displayed result
   and the resulting ambient sensor reading. Repeating a sequence must not repeat a write.
5. Try an invalid hex or unsupported command key; no vehicle write should occur. A sensor
   key sent back is not a writable control. Provider acceptance alone is not hardware feedback.
6. Background/resume, retry, unload, and switch sources. Check missing-property reporting,
   that playback pauses while backgrounded, and that disconnected data does not remain live.
7. Repeat with **WebGL** using an HTTPS page implementing the Foundation message bridge.

Use actual Togg hardware to test its vendor ambient property, permissions, and palette mapping.
A tablet emulator lacks those properties; an automotive emulator's generic VHAL also does
not establish Togg vendor support. Measure performance on-device with Settings closed and
the same scene workload; window frame statistics do not prove unique renderer FPS.
