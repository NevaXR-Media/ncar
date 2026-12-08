# NCar

## Purpose

`NCar` is an Android Automotive library and demo application for reading and, where supported, writing vehicle data through the Android Car API and Vehicle HAL (VHAL).

This repository currently focuses on a TOGG implementation. The codebase defines a normalized application-facing data layer on top of raw vehicle properties so that downstream features can consume consistent state objects instead of vendor-specific payloads.

## Scope

The current implementation covers four responsibilities:

1. Identify the connected vehicle profile.
2. Read raw values from Android Automotive car properties.
3. Transform raw values into normalized domain models.
4. Expose those models as observable state and limited writable controls.

## Data Acquisition Flow

Vehicle data is collected through the following flow:

1. `NCarService` initializes the configured property providers and attempts to identify the active vehicle spec.
2. `NCarSpecTogg` identifies TOGG by reading standard car info fields such as make and model.
3. Once the TOGG spec is selected, the service creates an `NCar` instance that exposes the supported properties.
4. Each property is backed by `NVhalProvider`, which uses Android's `CarPropertyManager` to read values and subscribe to updates.
5. Raw VHAL values are mapped into typed application models such as `Measurement`, `MeasurementRanged`, `NCarDoorState`, `NCarWindowState`, and `NCarHvacTemperatureState`.

For TOGG, `NVhalProvider` is built with `forceInitialRead = true`. This is an implementation detail added because some vendors do not immediately emit the current value for `ON_CHANGE` subscriptions. In this repository, TOGG is explicitly treated as one of those cases.

## How Data Is Formatted

The library does not expose raw `CarPropertyValue` objects to the rest of the app. Instead, it formats data into a small set of stable domain types.

### Primitive and Enumerated Values

- Boolean flags are exposed as `Boolean`.
- Numeric scalar values are exposed as `Float` or `Int` only when no richer model is required.
- Discrete vehicle states are mapped into enums such as `NCarGear` and `NCarAmbientColor`.

### Measured Values

Measured values are wrapped in typed units:

- `Measurement<U>`: value plus unit.
- `MeasurementRanged<U>`: value plus unit and expected operating range.
- `MeasurementUnitRange<U>`: declared min/max interval for normalization and UI scaling.

This allows the application to:

- keep source units explicit,
- convert units safely when required,
- format values for display with unit symbols,
- normalize ranged values for charts, sliders, and dashboards.

### Composite Vehicle State

Some VHAL properties arrive as repeated events scoped by area ID. Those are reduced into application-level objects:

- HVAC temperatures become `NCarHvacTemperatureState`.
- Seat occupancy becomes `NCarSeatOccupancyState`.
- Door positions become `NCarDoorState`.
- Window positions become `NCarWindowState`.

This means the application consumes one coherent state object per feature area instead of manually combining multiple area-specific events.

## Current TOGG Data Model

The TOGG spec currently implements the following data categories.

| Category | Application Field | Source Type | Notes |
| --- | --- | --- | --- |
| Vehicle identity | `deviceId`, `brand`, `model` | Standard Android car properties | Used for identification and diagnostics |
| Motion | `speed`, `gear` | Standard Android car properties | Speed is wrapped as `MeasurementRanged<UnitSpeed>` |
| Energy | `battery`, `batteryCapacity`, `evChargingRate` | Standard Android car properties | EV-oriented read access |
| Climate | `hvacStatus`, `hvacDualStatus`, `hvacMaxStatus`, `hvacFanSpeed`, `hvacPassengerSpeed`, `hvacTemperature`, `hvacExteriorTemperature` | Standard Android car properties | Mixed boolean, ranged, and composite state |
| Climate | `hvacInteriorTemperature` | TOGG vendor property | Vendor-specific cabin temperature source |
| Seating | `seatOccupancy` | Standard Android car properties | Reduced by seat area IDs |
| Closures | `doorState`, `trunkState`, `trunkAngle`, `frunkState`, `frunkAngle`, `windowState` | Standard Android car properties | Reduced from door/window area-based updates |
| Powertrain proxy | `engine` | Standard Android car property | Present in API surface, even if not meaningful for all EV contexts |
| Steering | `steeringWheelAngle` | Constant placeholder | Not yet backed by an actual TOGG property in current code |
| Acceleration | `acceleration` | Constant placeholder | Not yet backed by an actual TOGG property in current code |
| Driving mode | `drivingMode` | TOGG vendor property | Mapped to `ECO`, `COMFORT`, `SPORT`, `UNKNOWN` |
| Ambient light read | `ambientLight` | TOGG vendor property | Mapped to `NCarAmbientColor` |
| Ambient light write | `ambientLightControl` | TOGG vendor property | Writable hex input (`String`) converted to nearest supported car ambient color |

## Source and Transformation Rules

The current transformation strategy in the repository is:

- Standard Android Automotive properties are referenced through `NVhalKey`.
- TOGG vendor-only properties are declared in `NCarSpecTogg` with explicit property IDs and `android.car.permission.CAR_VENDOR_EXTENSION`.
- Raw values are transformed close to the source definition so the mapping remains local to the property declaration.
- Area-based values are reduced into multi-field state objects.
- UI-facing formatting is handled by measurement format helpers instead of duplicating string formatting logic in screens.

This keeps the source-of-truth for each field close to its property declaration and reduces ambiguity about where a displayed value came from.

## How To Set Ambient Lights

Ambient light control is currently implemented only through the TOGG vendor property write path.

The writable property is exposed as `ambientLightControl`, and the input type is hex color string (`String`), for example:

- `#0000FF`
- `#40E0D0`
- `#FF0000`

The spec also exposes `ambientLightSupportedHexColors`, which lists the palette supported by the active car spec.

Call `setAmbientLight` on the active car. No service argument or demo state wrapper is needed:

```kotlin
import com.nevaxr.foundation.car.setAmbientLight

car.setAmbientLight("#1E90FF") // Any generic car spec; Togg selects its nearest color.
car.setAmbientLight(NToggAmbientColor.BLUE) // Exact color on NCar<NCarSpecTogg, …>.
```

The enum overload is available only for a Togg-typed car, preventing Togg hardware
colors from being passed to another car spec. Hardware conversion remains in the spec.

`NToggAmbientColor` defines explicit hardware codes: NO_COLOR/off (0), TURQUOISE (1), ORANGE (2), YELLOW (3),
PURPLE (4), RED (5), BLUE (6), GREEN (7), WHITE (8). Use `ambientLightColorControl` for enum-valued property writes. The previous integer
setter is deprecated; raw codes outside 0..8 are rejected.
`ambientLightControl` retains the generic hex property for existing callers.
Hex matching uses squared RGB distance. Existing short/ARGB formats and the
invalid-hex-to-off fallback are preserved.

Technical mapping details:

- Read source: `VendorKeys.AMBIENT_LIGHT_READ`
- Write source: `VendorKeys.AMBIENT_LIGHT_WRITE`
- Permission: `android.car.permission.CAR_VENDOR_EXTENSION`
- Read output type: `NCarAmbientColor`
- Generic input: `String` (hex color); Togg hardware write: `Int` (0..8)
- Conversion rule: input hex is mapped to the nearest supported car palette color before writing vendor order ID

Operational note:

- Ambient light control should be treated as vendor-restricted functionality.
- Even if the permission is declared in the manifest, successful write access may still require a TOGG-approved signed APK or platform-level privilege grant.

## How To Get Tru.ID Token

The library exposes Tru.ID AccountManager access as a normal car state property. Prefer this path when working with an `NCar` instance because it participates in the same permission discovery and provider lifecycle as the other car fields.

Example:

```kotlin
class CarState(private val car: NCar<NCarSpecTogg, CarState>) {
    val currentAccountToken by car.stateOf(car.spec.currentAccountToken)
    val truIdToken by car.stateOf(car.spec.truIdToken)
}
```

`currentAccountToken` is the generic account token field available through `NCarSpecGeneric`. `truIdToken` is the TOGG-specific alias for the same AccountManager-backed token. Both start as `null`, then update to `TruIdAuthResult.Success` or `TruIdAuthResult.Error` after the provider reads from Android `AccountManager`.

Example result handling:

```kotlin
when (val result = state.currentAccountToken) {
    is TruIdAuthResult.Success -> {
        val token = result.token
    }
    is TruIdAuthResult.Error -> {
        Timber.w("Tru.ID token unavailable: %s", result.message)
    }
    null -> {
        // Token read has not completed yet.
    }
}
```

For one-off reads outside an `NCar` state object, `getTruIdToken(context)` is still available:

```kotlin
lifecycleScope.launch {
    getTruIdToken(context).collect { result ->
        if (result is TruIdAuthResult.Success) {
            val token = result.token
        }
    }
}
```

The AccountManager integration uses:

- account type: `Tru.ID`
- auth type: `bearer`
- authenticator package: `tr.com.togg.idcc.core.togg_toggid_account_authenticator_service`

The library manifest declares the required `GET_ACCOUNTS` permission and the package visibility query for the TOGG ID authenticator service. The demo app manifest declares them explicitly as well, so the demo remains runnable and self-documenting even without relying on manifest merge behavior:

```xml
<uses-permission android:name="android.permission.GET_ACCOUNTS"/>

<queries>
    <package android:name="tr.com.togg.idcc.core.togg_toggid_account_authenticator_service"/>
</queries>
```

Operational notes:

- `TruIdAuthResult.Success` contains the token.
- `TruIdAuthResult.Error.NoAccount` means no active Tru.ID account was found.
- `TruIdAuthResult.Error.EmptyToken` means AccountManager returned success without a token.
- `TruIdAuthResult.Error.AccountManagerError` wraps authenticator or platform failures.
- To access the Tru.ID AccountManager authenticator, the APK must be signed with the specific TOGG-approved keystore. Declaring `GET_ACCOUNTS` and adding the package query is required, but it is not enough by itself.

## Permissions Model

Access is permission-driven at two levels:

1. The application manifest declares the Android Automotive permissions that may be needed.
2. Each subscribed property contributes its own required permission set through `requiredPermissions`.

At runtime, the demo app gathers the permissions required by the actively used properties and requests any missing permissions before starting subscriptions.

This is an important distinction:

- Declaring a permission in the manifest does not guarantee that the vehicle platform will grant access.
- Access to some properties, especially vendor extensions, may depend on platform signature, OEM privilege configuration, or both.
- Access to the Tru.ID AccountManager authenticator also depends on signing the APK with the specific TOGG-approved keystore.

## Signed APK and TOGG Access Boundary

The repository already separates unsigned and signed application variants:

- Debug build: unsigned test variant with application ID suffix `.unsigned`
- Release build: signed variant with application ID suffix `.signed`

Current confirmed status for the unsigned application:

- `gear` is available.
- `hvacExteriorTemperature` is available.
- All other currently defined TOGG signals should be treated as unavailable on the unsigned app until proven otherwise.

Current confirmed status for the signed application:

- All other currently defined TOGG signals in this repository are accessible with the signed APK.
- This includes both standard Android Automotive properties that are blocked on the unsigned build and the TOGG vendor-specific properties currently mapped in `NCarSpecTogg`.

The signed release variant is the correct place to validate privileged or vendor-restricted TOGG properties. However, this repository does not yet contain the final verified matrix of what is readable or writable on TOGG when the APK is signed with the required key.

Use the following section as the project record for that validation.

### TOGG Signed APK Validation Matrix

This section is intentionally prepared for later completion.

| Data / Capability | Source Class | Access with Unsigned APK | Access with Signed APK | Notes / Evidence |
| --- | --- | --- | --- | --- |
| Gear | `NVhalKey.GEAR_SELECTION` | Available | Available | Confirmed on both unsigned and signed app |
| Exterior temperature | `NVhalKey.ENV_OUTSIDE_TEMPERATURE` | Available | Available | Exposed as `hvacExteriorTemperature` |
| Speed | `NVhalKey.PERF_VEHICLE_SPEED` | Unavailable | Available | Not available on unsigned app, available on signed app |
| Battery level | `NVhalKey.EV_BATTERY_LEVEL` | Unavailable | Available | Not available on unsigned app, available on signed app |
| Battery capacity | `NVhalKey.INFO_EV_BATTERY_CAPACITY` | Unavailable | Available | Not available on unsigned app, available on signed app |
| EV charging rate | `NVhalKey.EV_BATTERY_INSTANTANEOUS_CHARGE_RATE` | Unavailable | Available | Not available on unsigned app, available on signed app |
| HVAC state and fan controls | Standard HVAC `NVhalKey` based properties | Unavailable | Available | Only exterior temperature is available on unsigned app |
| Seat occupancy | `NVhalKey.SEAT_OCCUPANCY` | Unavailable | Available | Not available on unsigned app, available on signed app |
| Doors, trunk, frunk, windows | `NVhalKey.DOOR_POS` / `NVhalKey.WINDOW_POS` | Unavailable | Available | Not available on unsigned app, available on signed app |
| TOGG vendor drive mode | `VendorKeys.DRIVE_MODE_PROPERTY` | Unavailable | Available | Requires vendor extension permission |
| TOGG cabin current temperature | `VendorKeys.CABIN_CURRENT_TEMP_DEG_PROPERTY` | Unavailable | Available | Requires vendor extension permission |
| TOGG ambient light read | `VendorKeys.AMBIENT_LIGHT_READ` | Unavailable | Available | Requires vendor extension permission |
| TOGG ambient light write | `VendorKeys.AMBIENT_LIGHT_WRITE` | Unavailable | Available | Requires vendor extension permission and signed write access |
| Tru.ID AccountManager token | `NCarSpecGeneric.currentAccountToken` / `NCarSpecTogg.truIdToken` / `getTruIdToken(context)` | Unavailable | Available | Requires `GET_ACCOUNTS`, TOGG ID authenticator package visibility, and the specific TOGG-approved signing keystore |

Recommended completion rule for this table:

- mark each row as `Available`, `Unavailable`, or `Not yet tested`,
- state the exact build used,
- record whether the result was observed on emulator, bench device, or production head unit,
- include log evidence or a reproducible test note.

## What Each Team Member Needs

The documentation should be used differently depending on the reader.

### Android Developers

Need to know:

- which spec defines each field,
- which Android or vendor permission protects the field,
- the exact normalized output type,
- whether the field is read-only or writable,
- whether the field is confirmed on unsigned builds, signed builds, or both.

### QA and Validation

Need to know:

- which build variant was tested,
- on which vehicle or hardware image the test was executed,
- expected value ranges and enum outputs,
- what failure looks like when permission or property access is missing.

### Product and Integration Stakeholders

Need to know:

- which business-visible signals are already available,
- which signals are vendor-specific and therefore higher risk,
- which controls are writable,
- which items are still blocked pending signature or OEM enablement.

## Known Gaps in the Current Codebase

The current implementation still contains a few areas that should be documented as provisional:

- `acceleration` is currently a constant placeholder.
- `steeringWheelAngle` is currently a constant placeholder.
- A vendor battery property is declared in code but not yet surfaced as a public field in the TOGG spec output model.
- The signed APK access matrix is not yet filled with validated TOGG hardware results.

## Recommended Documentation Update Process

When new TOGG findings are available, update this README using the following order:

1. Record the tested build variant and signing status.
2. Record the tested vehicle, software version, or head unit environment.
3. Update the signed APK validation matrix.
4. Update the current TOGG data model if a new property becomes supported.
5. Mark provisional fields as confirmed, blocked, or removed.

## Reference Implementation Files

The main implementation points for this document are:

- [`NCarService.kt`](foundation-car/src/main/java/com/nevaxr/foundation/car/NCarService.kt)
- [`NVhalProvider.kt`](foundation-car/src/main/java/com/nevaxr/foundation/car/NVhalProvider.kt)
- [`NVhalProperty.kt`](foundation-car/src/main/java/com/nevaxr/foundation/car/NVhalProperty.kt)
- [`NCarSpecTogg.kt`](foundation-car/src/main/java/com/nevaxr/foundation/car/NCarSpecTogg.kt)
- [`TruIdAccountManager.kt`](foundation-car/src/main/java/com/nevaxr/foundation/car/TruIdAccountManager.kt)
- [`MainActivity.kt`](app/src/main/java/com/nevaxr/foundation/car/demo/MainActivity.kt)
- [`app/src/main/AndroidManifest.xml`](app/src/main/AndroidManifest.xml)


## Kotlin signal catalog and framework bridges

Car specs now declare `signals: List<NCarSignal<*>>`. Definitions bind existing typed properties
and conversions to stable external keys, output types, units, ranges, enum choices, and array
ordering. No JSON configuration, reflection, renderer dependency, or new vehicle service is required.
See [SIGNALS.md](SIGNALS.md) for the contract and integration examples.

`NCarSpecGeneric` supplies standard definitions and unsupported defaults for optional properties.
Each concrete spec implements its real properties and may supply an object implementing
`NCarSignalKeys` to override common names and add extra keys, then replace/extend `signals`.
`NCarDefaultSignalKeys` provides shared defaults; TOGG adds driving mode in `NCarToggSignalKeys`. The active car exposes `car.signals.catalog`, `observe(key)`, and `variables(keys)`.
The latter sends values under the exact key and boolean `<key>:AVAILABLE` companions, including
false for keys missing from that car. TOGG acceleration and steering placeholders are explicitly
unsupported and excluded. Battery energy is exported as `SENSOR:BATTERY_ENERGY:RAW` in Wh;
it is not relabeled as the legacy percentage signal.

## Rive and WebGL content

The optional `:foundation-car-scene` connects `NCarSpecGeneric` car data to native Rive
or WebGL. The core `:foundation-car` has no rendering dependency. Spline is removed.

Vehicle DDS signals are also optional: add `:foundation-car-dds` and pass
`NCarToggDdsTransport` to `buildAndroidAutoGeneric` (see [NATIVE_RUNTIME.md](NATIVE_RUNTIME.md)).
The core module ships no native libraries. Without a sibling `nfoundation-android` checkout
the core and DDS modules still build; only `:foundation-car-scene` is skipped.

- [Usage and testing](SCENES.md): local SDK setup, Compose integration, commands, and demo checks.
- [Module README](foundation-car-scene/README.md): a minimal integration example.
- [Content creator guide](RIVE_CONTENT_CREATOR_GUIDE.md): how to author a compatible `.riv`.
- [Complete key reference](RIVE_CAR_KEYS.md): names, types, availability, and supported outputs.

Inputs use keys such as `SENSOR:SPEED:GENERIC` and `SENSOR:GEAR:NORMALIZED`. Content
can request ambient color with `COMMAND:AMBIENT_LIGHT:HEX` and a new
`COMMAND:AMBIENT_LIGHT:SEQUENCE`. Commands are disabled by default. Togg maps arbitrary
hex to its supported `NToggAmbientColor` palette; other specs own their own conversion.
Live and manual sources can both implement `NCarSpecGeneric` and use the same contract.

### Build and test locally

Check out `nfoundation-android` beside this repository, using its matching
`feature/rive-implementation` branch. The scene adapter automatically uses that checkout:

```sh
./gradlew :foundation-car:testDebugUnitTest :foundation-car-scene:testDebugUnitTest
./gradlew -PincludeDemo=true :foundation-car-scene:assembleDebug :app:assembleDebug
```

Use JDK 21 and Android SDK platform 37.2. The demo's existing build configuration reads
local `keystore.properties` and `platform.keystore`; obtain the development signing files
from your team and keep them out of Git. For a different Foundation checkout, pass
`-PnfoundationAndroidDir=/absolute/path/to/nfoundation-android`.

Open **Scene** from NCarDemo, select **Rive**, and load an HTTPS `.riv` URL. The URL
starts empty; no particular content is required. The demo forwards generic speed, gear,
and ambient state with their availability flags. Enable **Allow content to change ambient
light** only when the file declares the command pair. Events, missing properties, and
command results are shown beneath the content. Use **WebGL** for a compatible HTTPS page.

A plain emulator may not provide vehicle sensors or Togg vendor properties. Use a manual
`NCarSpecGeneric` provider to exercise content deterministically; validate physical writes
and performance separately on the actual vehicle. The integration and test matrix are in
[SCENES.md](SCENES.md).

Local composite builds remain supported. Maven consumption requires a successful Foundation
release containing `nui-scene`, followed by the three ncar modules at one version. Publication
is manual and main-only; see [RELEASING.md](RELEASING.md).


## Native runtime and production checks

See [NATIVE_RUNTIME.md](NATIVE_RUNTIME.md) for the explicit shared C++ provider, the
Rive-free smoke test, current 4 KB/arm64 DDS support and the outstanding 16 KB vendor
requirement. SDK checks do not require the signed demo or a platform keystore.
`-PincludeDemo=true` explicitly enables the existing demo; `-PincludeNativeSmoke=true`
enables the unsigned JNI smoke test app.

`selectedSignals=null` retains legacy VHAL/GNSS setup. DDS is opt-in through explicit
signal keys; an empty set enables no DDS reader. Modeart always provides its scene's
selected key set. See [RELEASING.md](RELEASING.md) for package and CI setup.
