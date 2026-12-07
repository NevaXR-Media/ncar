# Car signals

The Kotlin car spec is the source of truth. `NCarSpec.signals` is an explicit catalog of portable
signals; `NCarSpecGeneric.standardSignals()` binds the standard catalog to that spec's properties.
A signal describes a stable key, output type, unit, optional range/choices/element order, source
property, acquisition rate, and conversion. No JSON config or renderer is involved.

## Reading and scene integration

Create and start the car through the existing `NCarService` lifecycle. `NCar` creates its registry
before returning from construction, so signal permissions participate in the existing permission
request and provider handlers are registered before provider startup. Registry APIs and provider
lifecycle calls belong on the car's main dispatcher. Collectors may cancel without stopping other
consumers or creating new provider subscriptions.

```kotlin
val keys = car.spec.signalKeys
val descriptor = car.signals.catalog.firstOrNull { it.key == keys.speed }

scope.launch {
  car.signals.observe(keys.speed).collect { sample ->
    when (sample.status) {
      NCarSignalStatus.AVAILABLE -> {
        val speedKmh = (sample.value as NCarSignalValue.Number).value
        // Forward sample.key and speedKmh to the framework.
      }
      NCarSignalStatus.UNAVAILABLE -> { /* Temporarily hide/disable the visualization. */ }
      NCarSignalStatus.UNSUPPORTED -> { /* This car does not declare the signal. */ }
    }
  }
}
```

A scene declares the keys it expects. Collect a full snapshot including availability:

```kotlin
scope.launch {
  car.signals.variables(
    setOf(keys.speed, "SENSOR:BATTERY:RAW", "${keys.doors}:FRONT_LEFT")
  ).collect { variables ->
    // Exact signal key = scene variable name. No alias map is necessary.
    // Dispatch Number / Boolean / Text to the renderer's corresponding setter.
  }
}
```

`variables` includes a boolean `<key>:AVAILABLE` for EVERY requested key, including unsupported
ones. The value itself is included only while available. Scene logic must honor the flag (hide or
disable dependent visuals); it must not interpret a retained renderer variable as a current value.
On a car switch, cancel the old collection and collect the new registry with the SAME scene key
set, which resets unsupported flags. Do not derive this set only from the current car catalog.
Do not use an availability companion name as a signal key. Duplicate keys fail during construction.
The core signal registry only reads vehicle state. Optional `foundation-car-scene` renders
Rive/WebGL and routes explicitly enabled command keys through a separate dispatcher.

## Different cars and optional features

`NCarSpecGeneric` optional sensor properties default to `NCarUnsupportedProperty`, which retains a neutral value
for legacy UI state but exposes no real reading and is omitted from the standard catalog. Implement
only supported properties. An unsupported property's direct `getProperty` throws. Existing
property overrides remain source-compatible. Capabilities are described by `car.signals.catalog`
or `supports(key)`, not by inspecting a default zero/false or treating permission denial as lack of
hardware. Catalog support describes the spec; runtime device/permission failures are UNAVAILABLE.

Area configuration remains explicit: `hvacTemperatureAreaIds`, `seatOccupancyAreaIds`, and
`doorAreaIds` have no default implementation. Concrete car specs must supply their actual mappings;
shared signal-name defaults must never manufacture hardware area IDs. The current interface still
requires these mappings; an absent capability must not be represented by a made-up zero mapping.


`NCarSignalKeys` is an extensible interface with defaults, not a fixed data class or a capability
list. `NCarSpecGeneric.signalKeys` returns the shared `NCarDefaultSignalKeys` singleton unless a
car supplies its own implementation. A key name alone does not create a sensor or subscription.

Define a car's keys in its own Kotlin object. Override any common name and add arbitrary extra keys
without modifying the shared interface:

```kotlin
object MyCarSignalKeys : NCarSignalKeys {
  override val speed = "MY_CAR:SPEED"
  val customMode = "MY_CAR:CUSTOM_MODE"
}

// Inside the concrete car spec; inferred type preserves access to customMode.
override val signalKeys = MyCarSignalKeys

override val signals: List<NCarSignal<*>> by lazy {
  standardSignals() + NCarSignal(
    descriptor = NCarSignalDescriptor(
      key = signalKeys.customMode,
      type = NCarSignalType.TEXT,
      choices = listOf("ECO", "SPORT"),
    ),
    property = customModeProperty,
  ) { mode -> NCarSignalValue.Text(mode.bridgeName) }
}
```

`standardSignals()` already omits unsupported properties. To omit an otherwise supported output,
filter its definition (for example, `standardSignals().filterNot { it.key == signalKeys.speedGeneric }`).
To expose only custom signals, return those definitions without calling `standardSignals()`.
Custom definitions use the same validation, observation sharing, availability, and scene snapshot
path as standard ones. Duplicates remain errors rather than silently replacing a definition.

TOGG demonstrates this through `NCarToggSignalKeys`: it inherits the common keys and adds
`drivingMode`, whose existing external name remains `SENSOR:DRIVING_MODE:NORMALIZED`. That extra
property is owned by the TOGG key object; it does not expand the base interface for every car.
Another car may declare the same shared-meaning key in its own key type.

Prefer the shared key when the meaning is shared. Scenes using an override must declare that same
variable name. Units and ranges may differ at acquisition but standard speed output is always KMH.
For code using the initial unreleased data-class API, replace `NCarSignalKeys()` with
`NCarDefaultSignalKeys`, or use an object implementing `NCarSignalKeys` for overrides.

New property implementations must override `subscribeReadings` and return actual observations,
not initial UI state. Its conservative default stays unavailable. `NCarReading.Available` includes
VEHICLE, DEMO, or CONSTANT origin and `receivedAtMillis` (receipt time in Unix epoch milliseconds,
not VHAL's monotonic nanosecond timestamp). `Unavailable` carries a reason and no usable payload.
The registry preserves cancellation, isolates bad conversions, rejects non-finite numeric outputs,
and marks type/array-shape mismatches unavailable.

## Acquisition and lifecycle

Derived signals referencing the SAME property instance share one reading subscription at the
fastest declared rate. Keep supported property instances stable (`override val`, not a getter that
constructs a new property). The existing VHAL provider shares a hardware subscription with legacy
UI consumers, whose handlers remain separate. Repeated registry observations attach no new
property handlers. All projections of one reading are published together.

Readings begin UNAVAILABLE even when the UI property's initial value is zero. A genuine zero is
AVAILABLE after a provider event. VHAL registration errors, permission failures, callback errors,
and non-available property status produce unavailable readings before payload conversion. Demo
fallback is explicitly marked DEMO. Once a vehicle reading has arrived, failures do not silently
restore demo data. Provider stop clears registry values; restart waits for fresh observations.
Release cancels registry collectors and invalidates the old registry. Acquisition callbacks from
previous VHAL start/stop generations are ignored.

An ON_CHANGE signal remains current until an explicit error or lifecycle boundary; the registry
does not invent a freshness timeout. Missing callbacks without an error cannot be distinguished
from unchanged sensor state. Custom sources must report their own connection/availability loss.

## Standard outputs

- Forward and reverse speed RAW values are nonnegative KMH. Both update on each observation; the
  inactive direction becomes zero. NORMALIZED outputs are clamped to 0..1 using the spec's speed
  range with consistent source units. GENERIC is normalized absolute speed. Descriptor RAW ranges
  describe the expected operating range; raw values are not silently clamped.
- Gear uses explicit PARK, REVERSE, NEUTRAL, DRIVE strings.
- Doors and windows retain the legacy array keys and ordering FRONT_LEFT, FRONT_RIGHT, BACK_LEFT,
  BACK_RIGHT. Scalar companions append that position (for example
  `SENSOR:DOORS_STATE:RAW:FRONT_LEFT`). Each scalar has its own `:AVAILABLE` flag.
  TOGG vehicle composites wait for all four areas before declaring availability, including after
  a reported error. Demo composites are complete snapshots. Use scalar keys for native Rive
  that accept only numbers, booleans, and strings.
- Battery energy uses the NEW `SENSOR:BATTERY_ENERGY:RAW` key in WH. The existing battery property
  is EV_BATTERY_LEVEL, not percentage. `SENSOR:BATTERY:RAW` remains unsupported until a percentage
  source/derivation is implemented. Battery capacity is KWH under its existing STATIC key.
- HVAC status/dual/max, interior/exterior temperatures, ambient light, and real steering/acceleration
  properties have standard definitions. TOGG adds driving mode; its constant steering/acceleration
  placeholders were replaced with unsupported properties.
- Fields with unverified unit semantics or incomplete per-area readiness (including the existing
  charge-rate/engine proxies, HVAC multi-area state, and trunk/frunk angle approximations) are not
  exported by the initial catalog. Add definitions when their contracts are established; absence
  never manufactures a false sensor reading. Weather/location keys can be added by an appropriate
  source; the vehicle registry does not claim those sensors merely because old JSON listed them.

## Validation

Run `./gradlew :foundation-car:testDebugUnitTest :app:assembleDebug`. Regression tests cover shared
subscriptions, key overrides, optional capabilities, zero versus unavailable, reverse-speed resets,
normalization, stop/restart/release, scene availability snapshots, conversion errors, duplicate keys,
and real/demo fallback precedence. Physical VHAL and native renderer behavior require device testing.

Android's [VehiclePropertyIds reference](https://developer.android.com/reference/android/car/VehiclePropertyIds#EV_BATTERY_LEVEL)
defines EV_BATTERY_LEVEL in watt-hours. The
[CarPropertyValue reference](https://developer.android.com/reference/android/car/hardware/CarPropertyValue)
requires checking availability before interpreting its payload.

## Rive and WebGL adapter

The optional `:foundation-car-scene` provides `NCarSceneBridge` and `NCarScene`. Selected
keys, units, and availability flags are preserved. Rive supports scalar properties;
WebGL also supports arrays. Use `NCarSceneBridge.forCar(..., enableAmbientCommands = true)`
to enable `COMMAND:AMBIENT_LIGHT:HEX` plus `COMMAND:AMBIENT_LIGHT:SEQUENCE` outputs.
Sensor keys remain read-only. See [SCENES.md](SCENES.md) for setup and testing.
