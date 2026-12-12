import sys

from car import SCENARIOS, STYLES, SURFACES, VEHICLES, Drive

TICK = 0.05
LONGEST = 3600
G = 9.80665


def run(vehicle, scenario, style, surface='tarmac'):
    car = VEHICLES[vehicle]()
    drive = Drive(scenario, style, car, surface=surface)
    worst = {}
    liters = top = 0.0
    while not drive.finished and drive.seconds < LONGEST:
        drive.advance(TICK)
        top = max(top, drive.speed * 3.6)
        liters += drive.rate / 3600 * TICK
        if drive.rpm > car.redline * 1.06:
            worst['revs'] = f'over-revs to {drive.rpm:.0f}'
        if not car.electric and drive.rpm < car.idle - 60:
            worst['stall'] = f'stalls at {drive.rpm:.0f}'
        if abs(drive.lateral) > car.grip * 1.08:
            worst['corner'] = f'corners at {max(abs(drive.lateral), float(worst.get("corner", "0 0 0").split()[2])):.2f} g'
        if drive.forward > car.launch * 1.05 or drive.forward < -car.stop * 1.05:
            worst['pull'] = f'pulls {drive.forward:.2f} g'
        if not 0 <= drive.load <= 100 or not 0 <= drive.pedal <= 100:
            worst['range'] = 'load or pedal out of range'
    km = drive.at / 1000
    use = liters / km * 100 if km else 0.0
    if drive.seconds >= LONGEST:
        worst['long'] = 'never finishes'
    if not car.electric and not 2 <= use <= 45:
        worst['fuel'] = f'burns {use:.1f} L/100 km'
    if drive.coolant > 95 or drive.oil > 125:
        worst['heat'] = 'overheats'
    return top, use, drive.seconds, sorted(worst.values())


failed = 0
for vehicle in VEHICLES:
    for scenario in SCENARIOS:
        top, use, seconds, worst = run(vehicle, scenario, 'brisk')
        failed += bool(worst)
        print(f'{vehicle:10} {scenario:8} brisk  tarmac  top {top:4.0f} km/h  {use:5.1f} L/100  {seconds:5.0f} s  {"; ".join(worst) or "ok"}')
for surface in SURFACES:
    for style in STYLES:
        top, use, seconds, worst = run('hatch', 'road', style, surface)
        failed += bool(worst)
        print(f'hatch      road     {style:6} {surface:7} top {top:4.0f} km/h  {use:5.1f} L/100  {seconds:5.0f} s  {"; ".join(worst) or "ok"}')
for hop in (False, True):
    drive = Drive('city', 'brisk', VEHICLES['hatch'](), shuttle=5, hop=hop)
    one_way = Drive('city', 'brisk', VEHICLES['hatch']()).length
    meters = 0.0
    while drive.seconds < LONGEST:
        drive.advance(TICK)
        meters += drive.speed * TICK
    worst = [] if meters > 3 * one_way and not drive.finished else [f'drives {meters:.0f} m of {3 * one_way:.0f} m']
    if not 0 <= drive.load <= 100 or not 0 <= drive.pedal <= 100:
        worst.append('load or pedal out of range')
    failed += bool(worst)
    print(f'hatch      city     shuttle{" hop" if hop else ""}  {meters:7.0f} m in {LONGEST} s  {"; ".join(worst) or "ok"}')
sys.exit(1 if failed else 0)
