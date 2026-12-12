# Vehicle simulator

A vehicle and an ELM327 adapter for the app to connect to, so screens, live data and guided tests can be tried without a car. One model drives a scenario and feeds every sensor from the same state, so speed, revs, gear, load, fuel use and temperatures agree with each other. The adapter listens on the network, and the app reaches it as a Wi-Fi adapter.

It needs Python 3 and nothing else.

```bash
python3 tools/sim city --style clumsy --fault P0301
```

Then press Connect in the app. The Android emulator reaches the computer through its Wi-Fi gateway, so nothing has to be configured. The car waits parked for 20 seconds (`--wait`) before setting off.

## Scenarios and styles

| Scenario | What it is | What it exercises in the app |
| --- | --- | --- |
| `city` | Streets at 30 to 50 km/h with turns and stops | Idling, low gears, short bursts of load |
| `commute` | 9 km of town, road and motorway with traffic lights | A usual trip: warm-up, every speed band, fuel use |
| `road` | A mountain road with bends, hairpins and a climb | Load and manifold pressure changing with the slope |
| `highway` | 12 km at 120 km/h, enough to reach top gear | Steady cruising, the long readings some guided tests need |

| Style | Accelerating | Braking | Cornering |
| --- | --- | --- | --- |
| `smooth` | 0.15 g | 0.18 g | 0.25 g |
| `brisk` | 0.28 g | 0.35 g | 0.45 g |
| `clumsy` | 0.35 g, with an unsteady pedal and late downshifts | 0.5 g | 0.5 g |
| `race` | All the vehicle has | 0.95 g | 1.05 g |

The vehicle caps every style: a van never corners at 1 g. Braking and cornering share the same grip, so the driver brakes less while turning, and lifting off in gear cuts the fuel as a real engine does.

`--shuttle 30` turns a drive into going there and back for as long as it runs, waiting 30 seconds at each end, and with `--hop` the vehicle is put back on the start instead of driving back; `--reach 3000` drives only the first 3 km of a scenario.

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

`--automatic` gives any of them a converter that slips when setting off, `--mass 1650` changes the weight on board and `--speedo 1.04` makes the vehicle report its speed 4 % high.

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

Make the computer the phone's Wi-Fi gateway, for example by sharing a hotspot from the computer: the app looks for the adapter at the gateway on port 35000.

## Limits

It checks that the app reacts well to data, not that the app's thresholds are right for a real vehicle: the figures are plausible, not measured from one. It is one well-behaved adapter: it does not imitate the quirks of cheap clones, and Bluetooth and USB links are not simulated.

## Checking the simulator itself

```bash
python3 tools/sim/check.py
```

It drives every vehicle through every scenario without the app and fails if one stalls, over-revs, corners or brakes beyond its grip, never arrives or burns an absurd amount of fuel.
