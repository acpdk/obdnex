import json
import pathlib
import argparse
import asyncio
import math

from car import SCENARIOS, STYLES, SURFACES, VEHICLES, Drive
from elm import Adapter
from emulator import Console

TICK = 0.05
PLACE_EVERY = 4
SHOWN_EVERY = 40


async def run(options):
    vehicle = VEHICLES[options.vehicle]()
    vehicle.codes = options.fault or []
    if options.atmospheric:
        vehicle.turbo = False
    if options.automatic:
        vehicle.automatic = True
    if options.mass:
        vehicle.kilograms = options.mass
    if options.gears:
        vehicle.ratios = tuple(float(ratio) for ratio in options.gears.split(','))
    drive = Drive(options.scenario, options.style, vehicle, noise=options.gps_noise, surface=options.surface, outside=options.outside, shuttle=options.shuttle, reach=options.reach, hop=options.hop)
    adapter = Adapter(drive, options.silent or (), options.lag / 1000, options.outage, options.speedo, options.chip, bus(options.bus), options.refuse_clear)
    server = await asyncio.start_server(adapter.serve, options.listen, options.port)
    console = None
    if not options.no_emulator:
        console = Console(options.console)
        await console.open()
    print(f'{options.vehicle}, {options.scenario}, {options.style}: {drive.length:.0f} m. OBD on {options.listen}:{options.port}' + ('' if console else ', no emulator'))
    for _ in range(int(options.wait / TICK)):
        if console:
            console.motion(drive)
            console.place(drive)
        await asyncio.sleep(TICK)
    tick = 0
    async with server:
        while not drive.finished and (options.laps == 0 or drive.laps < options.laps):
            drive.advance(TICK * options.speed)
            if console:
                console.motion(drive)
                if tick % PLACE_EVERY == 0:
                    console.place(drive)
            if tick % SHOWN_EVERY == 0:
                print(f'{drive.seconds:6.0f} s  {drive.speed * 3.6:5.0f} km/h  gear {drive.gear}  {drive.rpm:5.0f} rpm  {drive.forward:+.2f} g  {drive.lateral:+.2f} g  {drive.kilowatts:4.0f} kW  {drive.rate:5.1f} L/h  lean {math.degrees(drive.lean):+3.0f}  lap {drive.laps + 1}')
            tick += 1
            await asyncio.sleep(TICK)
        print('drive finished; the adapter stays up until you stop it')
        await asyncio.sleep(options.linger)


def bus(name):
    if not name:
        return []
    catalogue = json.loads((pathlib.Path(__file__).parents[2] / 'app/src/main/assets/can.json').read_text())
    return next((entry['signals'] for entry in catalogue if entry['name'] == name), [])


parser = argparse.ArgumentParser(prog='sim', description='A vehicle for the app to connect to: an ELM327 adapter on the network and, for the emulator, its GPS and motion sensors.')
parser.add_argument('scenario', choices=sorted(SCENARIOS))
parser.add_argument('--vehicle', choices=sorted(VEHICLES), default='hatch')
parser.add_argument('--automatic', action='store_true', help='a torque converter that slips when setting off')
parser.add_argument('--mass', type=float, help='kilograms with whoever is on board')
parser.add_argument('--gps-noise', type=float, default=0.0, help='meters the position wanders, as a phone receiver does')
parser.add_argument('--speedo', type=float, default=1.0, help='how much the speed the vehicle reports reads high, such as 1.04')
parser.add_argument('--shuttle', type=float, default=0.0, metavar='SECONDS', help='at the end, wait this long, drive back to the start, wait again and set off once more, over and over')
parser.add_argument('--hop', action='store_true', help='with --shuttle, put the vehicle back on the start instead of driving it back')
parser.add_argument('--reach', type=float, default=0.0, metavar='METERS', help='drive only this much of the scenario')
parser.add_argument('--surface', choices=sorted(SURFACES), default='tarmac')
parser.add_argument('--outside', type=float, default=18.0, help='air temperature, which the engine starts from')
parser.add_argument('--style', choices=sorted(STYLES), default='smooth')
parser.add_argument('--listen', default='0.0.0.0')
parser.add_argument('--port', type=int, default=35000)
parser.add_argument('--console', type=int, default=5554, help='the emulator console port')
parser.add_argument('--no-emulator', action='store_true', help='only the adapter, for a real phone')
parser.add_argument('--wait', type=float, default=20, help='seconds parked before setting off')
parser.add_argument('--linger', type=float, default=120, help='seconds the adapter stays up after the drive')
parser.add_argument('--laps', type=int, default=0, help='stop a circuit after this many laps')
parser.add_argument('--speed', type=float, default=1, help='run time faster than real')
parser.add_argument('--gears', help='rpm per km/h of each gear, first gear first')
parser.add_argument('--atmospheric', action='store_true', help='no turbo')
parser.add_argument('--fault', action='append', help='a stored fault code, such as P0301; repeat for more')
parser.add_argument('--refuse-clear', action='store_true', help='turn down every request to clear the codes, as a car does with the engine running')
parser.add_argument('--silent', action='append', help='a sensor the car claims but never answers, such as 5C')
parser.add_argument('--chip', help='answer as an STN adapter with this identity, such as "STN1110 v4.2.0"; a plain ELM327 otherwise')
parser.add_argument('--bus', help='broadcast wheel speeds, steering, brake and revs as this entry of can.json does, such as vw_mqb; nothing is broadcast otherwise, as behind a gateway')
parser.add_argument('--lag', type=float, default=25, help='milliseconds the car takes to answer')
parser.add_argument('--outage', type=float, nargs=2, metavar=('EVERY', 'FOR'), help='stop answering FOR seconds EVERY so many seconds')
asyncio.run(run(parser.parse_args()))
