# Vehicle simulator

A vehicle for the app to connect to, so screens and algorithms can be tried without a car. One model drives a scenario and feeds everything from the same state, so speed, revs, gear, forces and position agree with each other:

- an ELM327 adapter on the network, which the app reaches as a Wi-Fi adapter;
- for the Android emulator, its GPS position and its accelerometer and gyroscope.

It needs Python 3 and nothing else.

```bash
python3 tools/sim city --style clumsy --fault P0301
```

Then press Connect in the app. The emulator reaches the computer through its Wi-Fi gateway, so nothing has to be configured. The car waits parked for 20 seconds (`--wait`) before setting off.

## Scenarios and styles

One scenario for each thing the app does, so every screen has something to react to.

| Scenario | What it is | What it exercises in the app |
| --- | --- | --- |
| `city` | Streets at 30 to 50 km/h with right-angle turns and stops | Drive scores, gears, idling, the trip record |
| `commute` | 9 km of town, road and motorway with traffic lights | The usual trip, fuel use by speed band, the week's summary |
| `road` | A mountain road with bends, hairpins and a climb | Recording and following a route, bend and slope warnings |
| `highway` | 12 km at 120 km/h, enough to reach top gear | Top gear, cruising fuel use, drag and weight learning |
| `track` | A closed circuit, lap after lap; `--laps 3` stops it | Race circuit: laps, sectors, delta, ideal lap. Every lap is driven a little differently |
| `stage` | A 4 km point-to-point stage with crests and tightening bends | Race stage: reconnaissance, pace notes, splits |
| `hill` | A 3 km climb at 8 % with hairpins | Race hill climb: gap to the best run, distance to the finish |
| `raid` | 12 km of open track with changes of heading | Race roadbook: boxes, odometer, heading, speed zones |
| `tests` | Standing start to 130, stop, 80 to 135, stop, 402 m flat out, stop | Race tests and the road test report: 0–100, 80–120, braking, quarter mile |

| Style | Accelerating | Braking | Cornering |
| --- | --- | --- | --- |
| `smooth` | 0.15 g | 0.18 g | 0.25 g |
| `brisk` | 0.28 g | 0.35 g | 0.45 g |
| `clumsy` | 0.35 g, with an unsteady pedal and late downshifts | 0.5 g | 0.5 g |
| `race` | All the vehicle has | 0.95 g | 1.05 g |

The vehicle caps every style: a van never corners at 1 g. Braking and cornering share the same grip, so the driver brakes less while turning, and lifting off in gear cuts the fuel as a real engine does.

`--shuttle 30` turns a point-to-point drive into going there and back for as long as it runs, waiting 30 seconds at each end, and with `--hop` the vehicle is put back on the start instead of driving back; `--reach 3000` drives only the first 3 km of a scenario.

`--surface wet`, `gravel` or `snow` lowers the grip and, off tarmac, raises the rolling drag. `--outside 2` sets the air temperature the engine starts from; a cold engine takes longer to warm up.

## Vehicles

`--vehicle` picks what is driven. Each one has its own weight, air and rolling drag, power curve, gearbox, rev range, grip and fuel, so acceleration, revs, fuel use and temperatures come out of the physics instead of being scripted.

| Vehicle | What it is | 0–100 km/h flat out |
| --- | --- | --- |
| `hatch` | 1.4 turbo gasoline, 110 kW, 1,400 kg, seven gears | 8.2 s |
| `diesel` | 2.0 turbo diesel, 110 kW, 1,550 kg, six gears | 8.6 s |
| `sport` | 2.0 naturally aspirated, 147 kW, 1,320 kg, revs to 7,400 | 6.8 s |
| `automatic` | 2.0 turbo, 140 kW, eight gears and a torque converter | 7.1 s |
| `van` | 2.0 diesel, 96 kW, 2,300 kg | 15 s |
| `offroad` | 2.8 diesel 4x4, 130 kW, 2,300 kg, torque converter | 9.9 s |
| `ev` | Electric, 150 kW, 1,800 kg, one gear; reports no engine sensors | 6.8 s |
| `moto` | 600 cc sport bike, 88 kW, 280 kg with rider, revs to 15,500 | 3.1 s |
| `adventure` | 1,250 cc twin, 100 kW, 340 kg with rider | about 4 s |

The two motorcycles lean: the phone's sensors are fed as a phone on the handlebar feels them, with no sideways force and the turn rate split by the lean angle.

`--automatic` gives any of them a converter that slips when setting off, `--mass 1650` changes the weight on board, `--gps-noise 3` makes the position wander by that many meters as a phone receiver does, and `--speedo 1.04` makes the vehicle report its speed 4 % high.

## Making things go wrong

- `--fault P0301` stores a fault and lights the engine light; repeat it for more.
- `--silent 5C` makes the car claim a sensor and never answer it.
- `--chip "STN1110 v4.2.0"` makes the adapter answer as an STN chip (OBDLink) and take `STPX` requests; without it, it is a plain ELM327 that refuses them.
- `--bus vw_mqb` makes the vehicle broadcast wheel speeds, steering, brake and revs the way that entry of `can.json` lays them out, and the adapter monitor them (`ATMA`, or `STM` with `--chip`) through its filters. Without it nothing is broadcast, as behind a gateway.
- `--lag 150` makes every answer take that many milliseconds.
- `--outage 60 5` stops answering for 5 seconds every 60.
- `--gears 130,75,50,37,29,24,20` sets the gearbox, as engine revs per km/h in each gear; `--atmospheric` removes the turbo.
- `--speed 4` runs time four times faster.

## A real phone

Run it with `--no-emulator` and make the computer the phone's Wi-Fi gateway, for example by sharing a hotspot from the computer: the app looks for the adapter at the gateway on port 35000. The phone then uses its own GPS and sensors, so only the vehicle is simulated.

## Limits

It checks that the app reacts well to data, not that the app's thresholds are right for a real vehicle: the figures are plausible, not measured from one. The emulator does not report a heading from an injected position, so the compass stays at 0°. Bluetooth LE devices (tire sensors, GPS receivers, heart rate monitors, cameras) are not simulated.

## Checking the simulator itself

```bash
python3 tools/sim/check.py
```

It drives every vehicle through every scenario without the app and fails if one stalls, over-revs, corners or brakes beyond its grip, never arrives or burns an absurd amount of fuel.
