# foundation-car-scene

Optional car adapter for native Rive and WebGL. It shares `NCarSpecGeneric` signal keys
between content renderers and dispatches explicitly enabled ambient-color commands.

```kotlin
val bridge = remember(car) {
  NCarSceneBridge.forCar(
    car = car,
    keys = setOf(car.spec.signalKeys.speedGeneric, car.spec.signalKeys.ambientLight),
    enableAmbientCommands = true,
  )
}
NCarScene(
  content = NSceneContent.Rive(NRiveSource.Asset("content.riv")),
  bridge = bridge,
  onCommandResult = { result -> /* display failures or provider acceptance */ },
)
```

Import the adapter from `com.nevaxr.foundation.car.scene` and scene models from
`com.nevaxr.nui.scene`. Use an existing ready car and remember the bridge. Put the export
in your application's assets folder. Commands are disabled when the option is omitted.
Readings use `SENSOR:` keys and `:AVAILABLE` companions; the only supported vehicle write
is `COMMAND:AMBIENT_LIGHT:HEX` together with `COMMAND:AMBIENT_LIGHT:SEQUENCE`.

From the repository root, with the sibling Foundation SDK checked out:

```sh
./gradlew :foundation-car:testDebugUnitTest :foundation-car-scene:testDebugUnitTest
./gradlew -PincludeDemo=true :foundation-car-scene:assembleDebug :app:assembleDebug
```

- [Setup, integration, and manual test procedure](../SCENES.md)
- [Content creator guide](../RIVE_CONTENT_CREATOR_GUIDE.md)
- [Complete key reference](../RIVE_CAR_KEYS.md)
- [Core sensor registry](../SIGNALS.md)

The renderer belongs to Foundation's `nui-scene`; this module owns car-specific mapping
and commands. No particular design or animation is required. Do not infer real hardware
availability from the value of a default property or a passing JVM test.
