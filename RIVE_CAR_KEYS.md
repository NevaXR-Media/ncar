# Car ↔ content key reference

Updated 25 November 2026. The generic communication contract for Rive and WebGL.
Names are case-sensitive.
This is a catalog, not a promise that every vehicle implements every sensor. The host
selects input keys; the chosen spec provides supported readings. See the
[creator guide](RIVE_CONTENT_CREATOR_GUIDE.md) for setup and delivery rules.

## Standard scalar inputs: app → content

All `SENSOR:` keys are read-only observations. Number, String, and Boolean below are
Rive View Model types.

| Exact key | View Model type | Values / meaning |
| --- | --- | --- |
| `SENSOR:SPEED:GENERIC` | Number | 0..1; normalized speed magnitude, independent of direction. |
| `SENSOR:GEAR:NORMALIZED` | String | PARK, REVERSE, NEUTRAL, DRIVE. |
| `SENSOR:DOORS_STATE:RAW:FRONT_LEFT` | Boolean | true = open; false = closed. |
| `SENSOR:DOORS_STATE:RAW:FRONT_RIGHT` | Boolean | true = open; false = closed. |
| `SENSOR:DOORS_STATE:RAW:BACK_LEFT` | Boolean | true = open; false = closed. |
| `SENSOR:DOORS_STATE:RAW:BACK_RIGHT` | Boolean | true = open; false = closed. |
| `SENSOR:WINDOWS_STATE:RAW:FRONT_LEFT` | Number | 0..100 percent; open/closed orientation depends on the provider. |
| `SENSOR:WINDOWS_STATE:RAW:FRONT_RIGHT` | Number | 0..100 percent; open/closed orientation depends on the provider. |
| `SENSOR:WINDOWS_STATE:RAW:BACK_LEFT` | Number | 0..100 percent; open/closed orientation depends on the provider. |
| `SENSOR:WINDOWS_STATE:RAW:BACK_RIGHT` | Number | 0..100 percent; open/closed orientation depends on the provider. |
| `SENSOR:BATTERY_ENERGY:RAW` | Number | Remaining energy in Wh; not a percentage. |
| `SENSOR:BATTERY_CAPACITY:STATIC` | Number | Capacity in kWh; not the same unit as remaining energy. |
| `SENSOR:HVAC_STATUS:RAW` | Boolean | HVAC on/off. |
| `SENSOR:HVAC_DUAL_STATUS:RAW` | Boolean | Dual-zone HVAC enabled/disabled. |
| `SENSOR:HVAC_MAX:RAW` | Boolean | Maximum HVAC mode enabled/disabled. |
| `SENSOR:HVAC_INTERIOR_TEMPERATURE:RAW` | Number | Interior temperature in degrees Celsius. |
| `SENSOR:HVAC_EXTERIOR_TEMPERATURE:RAW` | Number | Exterior temperature in degrees Celsius. |
| `SENSOR:STEERING_WHEEL_ANGLE:RAW` | Number | Steering-wheel angle in degrees; not a road-wheel angle. |
| `SENSOR:ACCELERATION:RAW` | Number | Provider value; the current descriptor declares no unit or range. Agree its meaning before binding. |
| `SENSOR:AMBIENT_LIGHT:RAW` | String | NONE, TURQUOISE, ORANGE, YELLOW, PURPLE, RED, BLUE, GREEN, WHITE. |
| `SENSOR:DRIVING_MODE:NORMALIZED` | String | ECO, COMFORT, SPORT, UNKNOWN; Togg-specific extension. |

`SENSOR:DRIVING_MODE:NORMALIZED` is the Togg extension; other vehicles may omit it.
Window range is 0..100; verify the selected provider's open/closed convention for a
new vehicle. Generic speed is
normalized against the chosen spec's speed range; it is never a speed unit.
For battery percent, use `energyWh / (capacityKWh × 1000) × 100` only when both inputs
are available and capacity is positive. Acceleration units are not defined by the
current descriptor; agree on the provider's meaning before binding it.

## Availability inputs

Every selected sensor gets a Boolean `<exact key>:AVAILABLE`. It is false until a
current reading exists. Unavailable values are omitted and previously supplied Rive
values revert to their authored defaults. True plus zero is a real zero reading.

```text
SENSOR:SPEED:GENERIC:AVAILABLE
SENSOR:GEAR:NORMALIZED:AVAILABLE
SENSOR:DOORS_STATE:RAW:FRONT_LEFT:AVAILABLE
SENSOR:DOORS_STATE:RAW:FRONT_RIGHT:AVAILABLE
SENSOR:DOORS_STATE:RAW:BACK_LEFT:AVAILABLE
SENSOR:DOORS_STATE:RAW:BACK_RIGHT:AVAILABLE
SENSOR:WINDOWS_STATE:RAW:FRONT_LEFT:AVAILABLE
SENSOR:WINDOWS_STATE:RAW:FRONT_RIGHT:AVAILABLE
SENSOR:WINDOWS_STATE:RAW:BACK_LEFT:AVAILABLE
SENSOR:WINDOWS_STATE:RAW:BACK_RIGHT:AVAILABLE
SENSOR:BATTERY_ENERGY:RAW:AVAILABLE
SENSOR:BATTERY_CAPACITY:STATIC:AVAILABLE
SENSOR:HVAC_STATUS:RAW:AVAILABLE
SENSOR:HVAC_DUAL_STATUS:RAW:AVAILABLE
SENSOR:HVAC_MAX:RAW:AVAILABLE
SENSOR:HVAC_INTERIOR_TEMPERATURE:RAW:AVAILABLE
SENSOR:HVAC_EXTERIOR_TEMPERATURE:RAW:AVAILABLE
SENSOR:STEERING_WHEEL_ANGLE:RAW:AVAILABLE
SENSOR:ACCELERATION:RAW:AVAILABLE
SENSOR:AMBIENT_LIGHT:RAW:AVAILABLE
SENSOR:DRIVING_MODE:NORMALIZED:AVAILABLE
```

The additional SDK projections have these availability keys:

```text
SENSOR:SPEED:RAW:AVAILABLE
SENSOR:REVERSE_SPEED:RAW:AVAILABLE
SENSOR:SPEED:NORMALIZED:AVAILABLE
SENSOR:REVERSE_SPEED:NORMALIZED:AVAILABLE
SENSOR:DOORS_STATE:RAW:AVAILABLE
SENSOR:WINDOWS_STATE:RAW:AVAILABLE
```

Availability flags are supplied only for selected keys, not for arbitrary content properties.

## Additional SDK projections

Prefer generic speed for new content. The directional projections remain available
when explicitly selected and supported by the spec.

| Exact key | SDK value type | Meaning |
| --- | --- | --- |
| `SENSOR:SPEED:RAW` | Number | Forward-only km/h projection, zero for negative sensor speed. |
| `SENSOR:REVERSE_SPEED:RAW` | Number | Reverse-only km/h magnitude, zero for positive sensor speed. |
| `SENSOR:SPEED:NORMALIZED` | Number | Forward-only normalized speed, 0..1. |
| `SENSOR:REVERSE_SPEED:NORMALIZED` | Number | Reverse-only normalized speed, 0..1. |
| `SENSOR:DOORS_STATE:RAW` | Boolean array | Four elements: FRONT_LEFT, FRONT_RIGHT, BACK_LEFT, BACK_RIGHT. |
| `SENSOR:WINDOWS_STATE:RAW` | Number array | Four window percentages in the same position order. |

The two array types are supported by WebGL, not by the current native Rive property
adapter. Rive content should use the individual door/window position keys above.

## Supported outputs: content → car

| Exact key | Rive type | Default | Meaning |
| --- | --- | --- | --- |
| `COMMAND:AMBIENT_LIGHT:HEX` | String | Empty | Requested #RRGGBB color. |
| `COMMAND:AMBIENT_LIGHT:SEQUENCE` | Number | 0 | New request counter, integer 1..16777215. |

Set the pair in one update. Zero sends nothing; duplicate/older sequence values do
not repeat a write. The host must enable ambient commands. Invalid values and unknown
command keys are rejected. There are no supported write keys for other vehicle controls.
A fresh content session starts a fresh counter. Output sampling defaults to 250 ms;
hold the latest pair. For errors and retry semantics, see the creator guide.

Togg converts arbitrary hex to its nearest supported palette. Its hardware enum uses
NO_COLOR=0, TURQUOISE=1, ORANGE=2, YELLOW=3, PURPLE=4, RED=5, BLUE=6, GREEN=7, WHITE=8.
These numeric codes are not the bridge payload. Incoming ambient state is a String,
including `NONE` for no color; outgoing requests are hex Strings.

## Naming and extensions

`SENSOR:<name>:<representation>` identifies observed state; `COMMAND:<name>:<field>`
identifies a supported request. The `scene.variables` event is the transport envelope,
not another View Model property. Content-defined input and telemetry keys are separate
from this car contract and must be agreed with the host. Their declaration never grants
hardware access. New car commands require an explicit shared dispatcher implementation.

### Course over ground

`SENSOR:COURSE:DEGREES` is a Number measuring direction of travel clockwise from true north (0 inclusive, 360 exclusive). Bind `SENSOR:COURSE:DEGREES:AVAILABLE` as a Boolean to distinguish north from a missing reading. The TOGG provider needs precise location, a GPS provider and a fix with bearing less than five seconds old. It never substitutes screen rotation or compass heading.

## TOGG motion inputs for native Rive

Declare each input as a Number in the artboard view model. Its optional Boolean companion
uses the same name followed by `:AVAILABLE`. The native Modeart player subscribes to
the fields declared by the running artwork. Multiple inputs on one DDS topic share a reader.

| Input | Source | Interpretation |
| --- | --- | --- |
| `SENSOR:YAW_RATE:RAW`, `SENSOR:ROLL_RATE:RAW`, `SENSOR:PITCH_RATE:RAW` | ACM IMU | Angular rates in vendor units |
| `SENSOR:LATERAL_ACCELERATION:RAW`, `SENSOR:LONGITUDINAL_ACCELERATION:RAW`, `SENSOR:VERTICAL_ACCELERATION:RAW` | ACM IMU | Acceleration in vendor units |
| `SENSOR:ACCELERATOR_PEDAL:NORMALIZED` | VCU pedal position | Released = 0, full pedal = 1 |
| `SENSOR:BRAKE_PEDAL_TRAVEL:RAW` | IBB pedal travel | Vendor units |
| `SENSOR:AMBIENT_BRIGHTNESS:RAW` | BCM rain/light sensor | Vendor units |
| `SENSOR:BATTERY_NET_POWER:KW` | Android EV instantaneous charge rate | Signed kW, preserving Android polarity |
| `SENSOR:WHEEL_SPEED_FRONT_LEFT:RAW`, `SENSOR:WHEEL_SPEED_FRONT_RIGHT:RAW`, `SENSOR:WHEEL_SPEED_REAR_LEFT:RAW`, `SENSOR:WHEEL_SPEED_REAR_RIGHT:RAW` | IBB wheel speed | Individual wheel readings at about 1 Hz, vendor units. Each wheel has its own quality flag. |
| `SENSOR:MOTOR_1_TORQUE:RAW` | INV1 output torque | Signed vendor units, about 0.5 Hz |
| `SENSOR:BATTERY_SOC:PERCENT` | BMS_SoC | BMS state of charge, 0..100 |
| `SENSOR:BATTERY_USABLE_SOC:PERCENT` | BMS_UseableSoC | Usable state of charge, 0..100 |

The vehicle session delivered each IMU axis about once every two seconds. Animate between
observations in Rive where appropriate. Use availability for the idle transition.
The host accepts only the quality states seen in the vehicle recording and expires the
pedal after 1.5 seconds and the other DDS inputs after 5 seconds. Angular rate is not
an absolute orientation. Modeart supplies the arm64 shared C++ runtime for the TOGG JNI
libraries. Apps integrating this provider separately must also package a compatible
`libc++_shared.so`. The DDS libraries are from NevaXR-Media/rnd-jdds at `35b8931`.

## TOGG charging, tires and lighting

Each key supports a Boolean companion with the suffix `:AVAILABLE`. When unavailable, the signal carries no value. Gate the authored Rive Boolean with its availability companion.

| Exact key | Rive type | Source |
| --- | --- | --- |
| `SENSOR:CHARGE_PORT_CONNECTED:RAW` | Boolean | Android EV_CHARGE_PORT_CONNECTED |
| `SENSOR:CHARGING_ACTIVE:RAW` | Boolean | Android EV_CHARGE_STATE |
| `SENSOR:TIRE_PRESSURE_FRONT_LEFT:RAW` | Number | BCM_Tyre_Pres.TPMSFtLtPres |
| `SENSOR:TIRE_TEMPERATURE_FRONT_LEFT:RAW` | Number | BCM_Tyre_Temp.TPMSFtLtTemp |
| `SENSOR:DOOR_AJAR_FRONT_LEFT:RAW` | Number | BCM_02.DoorFtLtAjarStat |
| `SENSOR:TIRE_PRESSURE_FRONT_RIGHT:RAW` | Number | BCM_Tyre_Pres.TPMSFtRtPres |
| `SENSOR:TIRE_TEMPERATURE_FRONT_RIGHT:RAW` | Number | BCM_Tyre_Temp.TPMSFtRtTemp |
| `SENSOR:DOOR_AJAR_FRONT_RIGHT:RAW` | Number | BCM_02.DoorFtRtAjarStat |
| `SENSOR:TIRE_PRESSURE_REAR_LEFT:RAW` | Number | BCM_Tyre_Pres.TPMSRrLtPres |
| `SENSOR:TIRE_TEMPERATURE_REAR_LEFT:RAW` | Number | BCM_Tyre_Temp.TPMSRrLtTemp |
| `SENSOR:DOOR_AJAR_REAR_LEFT:RAW` | Number | BCM_02.DoorRrLtAjarStat |
| `SENSOR:TIRE_PRESSURE_REAR_RIGHT:RAW` | Number | BCM_Tyre_Pres.TPMSRrRtPres |
| `SENSOR:TIRE_TEMPERATURE_REAR_RIGHT:RAW` | Number | BCM_Tyre_Temp.TPMSRrRtTemp |
| `SENSOR:DOOR_AJAR_REAR_RIGHT:RAW` | Number | BCM_02.DoorRrRtAjarStat |
| `SENSOR:LOW_BEAM:RAW` | Number | BCM_Extr_Li_Stat.LoBmStat |
| `SENSOR:HIGH_BEAM:RAW` | Number | BCM_Extr_Li_Stat.HiBmStat |
| `SENSOR:AUTO_LIGHT:RAW` | Number | BCM_Extr_Li_Stat.AutLiStat |
| `SENSOR:TURN_SIGNAL_LEFT:RAW` | Number | BCM_Extr_Li_Stat.TrngLiLtStat |
| `SENSOR:TURN_SIGNAL_RIGHT:RAW` | Number | BCM_Extr_Li_Stat.TrngLiRtStat |
| `SENSOR:HAZARD_LIGHT:RAW` | Number | BCM_Extr_Li_Stat.HzrdLiStat |
| `SENSOR:CABIN_AMBIENT_COLOR:RAW` | Number | BCM_01.AmbtLiColNoHmiStat |
| `SENSOR:CABIN_AMBIENT_INTENSITY:RAW` | Number | BCM_01.AmbtLiIntHmiStat |
| `SENSOR:CABIN_AMBIENT_SWITCH:RAW` | Number | BCM_01.AmbtLiSwtHmiStat |
| `SENSOR:CABIN_DIM_LEVEL:RAW` | Number | BCM_Dim_Lvl.DimLvl |

Active charging is true for CHARGING, false for FULLY_CHARGED, NOT_CHARGING and a reported charging fault (STATE_ERROR). Unknown state, missing permission and failed reads yield unavailable. The driving session captured an unplugged snapshot. Charging transitions await a plugged-in test. Tire units and BCM codes are raw. Door signals were steady in the recording.

### TOGG VHAL cabin observations

`SENSOR:SEAT_OCCUPANCY:RAW:<position>` is a Number carrying the seat's raw occupancy code. Use FRONT_LEFT, FRONT_RIGHT, BACK_LEFT or BACK_RIGHT. `SENSOR:FRUNK_STATE:RAW` is a Boolean from the front trunk door position. `SENSOR:HVAC_FAN_SPEED:RAW` and `SENSOR:HVAC_PASSENGER_FAN_SPEED:RAW` are numeric fan levels. The current TOGG spec binds both to the same VHAL fan property. All require a permitted and available property.
