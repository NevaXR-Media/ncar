# Car ↔ Rive communication guide

For content creators. This contract is independent of any particular design, animation,
artboard name, or application. Use the same keys for every content project.

Updated 25 November 2026. This guide describes the implemented generic bridge.
All input/output property names use the colon-separated key contract.

## How communication works

```text
Car or manual source → NCarSpecGeneric → car bridge → Rive View Model
Rive command properties → car bridge → selected NCarSpecGeneric → car or manual source
```

The app chooses the data source. Content uses the same keys for a live Togg and a manual
source. Content does not connect to vehicle hardware, call Android functions, or choose
which car to control. The host app owns permissions, connection, and command enablement.

All keys are case-sensitive, uppercase, colon-separated names. Copy them exactly.
Read the [complete key reference](RIVE_CAR_KEYS.md) for types, values, and availability.

| Direction | Example | Purpose |
| --- | --- | --- |
| App → content | `SENSOR:SPEED:GENERIC` | Current normalized speed, Number 0..1. |
| App → content | `SENSOR:SPEED:GENERIC:AVAILABLE` | Boolean; whether that reading is current. |
| App → content | `SENSOR:AMBIENT_LIGHT:RAW` | Current ambient palette name, String. |
| Content → app | `COMMAND:AMBIENT_LIGHT:HEX` | Requested ambient color, String #RRGGBB. |
| Content → app | `COMMAND:AMBIENT_LIGHT:SEQUENCE` | Number; increments for each new request. |

## Receiving car data in Rive

1. Attach a View Model and default View Model instance to the default artboard. Configure
   its default state machine. The Android runtime loads those defaults.
2. Add top-level properties with the exact keys and types needed by your content. The
   current bridge supports Number, String, and Boolean. Use scalar position keys for
   doors and windows; native Rive array properties are not mapped by this bridge.
3. Add the matching Boolean `:AVAILABLE` property for every sensor you use. Default it
   to false. Give the value property a sensible visual fallback, such as speed zero.
4. Bind those properties to your animation or logic. The content decides what speed,
   temperature, door state, and other readings do visually.
5. Open the export in Modeart testing or staging. **Eserin kullandıkları** lists the
   signals discovered in the active artboard. Correct any unknown key or type mismatch
   shown above the controls. Toggle **Veri var** off and on to test the visual fallback.

Generic speed is a magnitude from 0 to 1, not km/h. To distinguish forward/reverse,
use `SENSOR:GEAR:NORMALIZED` alongside it. Animation rate and behavior belong to content.

When `:AVAILABLE` is false, do not display the fallback as a measured value. The bridge
omits unavailable data; if it previously supplied a value, the Rive wrapper restores the
property's authored default. Unsupported hardware, missing permissions, disconnection,
and a reading that has not arrived can all produce false.

## Sending a car command from Rive

Ambient light is currently the only supported vehicle write in this contract. This
matches the vehicle-control path inspected in UnityLibrary and ModeArtInteractive.
Unity's audio, lifecycle, and content callbacks are not vehicle commands.

Create these output properties in the View Model:

| Property | Type | Authored default |
| --- | --- | --- |
| `COMMAND:AMBIENT_LIGHT:HEX` | String | Empty string |
| `COMMAND:AMBIENT_LIGHT:SEQUENCE` | Number | 0 |

To request a color, set the hex and increment the sequence **together in one content
update**. For example:

```text
COMMAND:AMBIENT_LIGHT:HEX      = "#43A8F5"
COMMAND:AMBIENT_LIGHT:SEQUENCE = 1
```

For the next request use sequence 2, then 3, etc., even if requesting the same color.
Use integers 1..16777215, starting again only when a new content session is loaded.
Leave the sequence at zero during initialization. Do not increment it merely because
an input sensor changed: that would echo car feedback into another command.

Use exactly six hex digits after #; upper/lowercase are accepted. Named colors, alpha,
and three-digit shorthand are rejected. The bridge passes the hex to the selected car
spec. Togg chooses its nearest supported palette color; another spec may support the
exact requested color. Content never needs to send a Togg integer or call `setAmbientLight`.

The current Togg palette is NO_COLOR(0), TURQUOISE(1), ORANGE(2), YELLOW(3), PURPLE(4),
RED(5), BLUE(6), GREEN(7), WHITE(8). Incoming sensor names use `NONE` for no color.
Read `SENSOR:AMBIENT_LIGHT:RAW` to observe actual reported state rather than assuming
the car accepted the exact requested hex.

Rive outputs are sampled every 250 ms by default. Hold the latest hex/sequence pair;
this is latest-state delivery, not a reliable queue for every frame's command. Sequence
gaps are allowed. A repeated or older sequence is ignored. A failed provider write is
not automatically retried; increment the sequence for an intentional retry. Do not reuse
one command session across different content instances or different cars.

Unknown `COMMAND:` keys are rejected. Sending `SENSOR:SPEED:GENERIC` or another sensor
key back does not write the car. Window, HVAC, door, speed, and gear writes are not enabled.
Custom content telemetry can use its own colon-separated keys but is not a car command.

## Minimal property setup

For content that reacts to speed and can request ambient colors, create:

| Exact property name | Type | Default | Owner |
| --- | --- | --- | --- |
| `SENSOR:SPEED:GENERIC` | Number | 0 | App writes; content reads. |
| `SENSOR:SPEED:GENERIC:AVAILABLE` | Boolean | false | App writes; content reads. |
| `SENSOR:AMBIENT_LIGHT:RAW` | String | NONE | App writes; content reads. |
| `SENSOR:AMBIENT_LIGHT:RAW:AVAILABLE` | Boolean | false | App writes; content reads. |
| `COMMAND:AMBIENT_LIGHT:HEX` | String | Empty string | Content writes; app reads. |
| `COMMAND:AMBIENT_LIGHT:SEQUENCE` | Number | 0 | Content writes; app reads. |

No particular object, animation name, or timer is required. Use the sensor values in
whatever visual behavior your project needs. A button, state transition, or other
content action can publish the command pair; there is no per-content Android function
to call. The host subscribes to these properties once through the shared bridge.

## Hand-off to the app developer

For Modeart, deliver a ZIP with one runtime `.riv` at its root and select
`ASSET_TYPE=RIVE`. Modeart discovers inputs from the default artboard. Other hosts
can explicitly choose their own subscriptions. The bridge does not require any
particular visual object. Declare outputs only if your content uses them, and ask the
host to enable ambient commands only for such content.

Before delivery, check unavailable inputs, speed zero and one, all needed gear states,
color feedback, and initialization with sequence zero. A command should not continuously
repeat when its output values remain unchanged.

## Android integration

The shared implementation lives in `foundation-car-scene`, not in the content or a demo.
Both a live spec and a manual spec implement `NCarSpecGeneric`.

```kotlin
val bridge = remember(car) {
  NCarSceneBridge.forCar(
    car = car,
    keys = setOf(car.spec.signalKeys.speedGeneric, car.spec.signalKeys.ambientLight),
    enableAmbientCommands = true,
  )
}
NCarScene(content = content, bridge = bridge, onCommandResult = { result ->
  // Display/log rejected or failed requests as appropriate for this app.
})
```

`NCarScene` subscribes to the selected sensors and enabled outputs and routes keyed
output snapshots through the shared dispatcher. With commands disabled (the default),
it only reads car data. `APPLIED` means the provider accepted the write, not a physical
hardware acknowledgement. Watch sensor feedback for the resulting reported state.

For a custom host built directly with `NScene`, create one `bridge.newCommandSession()`
per content load/target, pass its `outputVariables` to `NScene`, and send each event's
`data` to `session.send(data)` in the content-owned coroutine scope. Replace that session
on reload or source change; cancel work when the content is disposed. Keep input and
output properties separate. The same dispatcher accepts WebGL `scene.variables` data
maps with the identical keys and value types.


## Adding a new observation to Modeart

1. Define a scalar descriptor in the ncar catalog with a unique `SENSOR:` key, type,
   unit and optional numeric range or text choices. Empty text choices permit free text.
2. Reuse that descriptor when binding the live vehicle property in the car spec.
   Declare the provider's permissions and availability behavior. A simulator can exercise
   the contract before hardware is available.
3. Add the exact property to the default Rive View Model and bind the visual response.
   The device panel builds an editor from the catalog. Test valid values, boundary values
   and missing data. Test the live provider separately on the vehicle.
