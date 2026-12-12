import math
import random
from dataclasses import dataclass, field

G = 9.80665
PETROL = (1.0, 1.0, 1.0)
DIESEL = (0.87, 1.13, 1.0)
FLAT = (2.0, 0.0, 1.0)
DRIVELINE = 0.88
SHIFT = 0.25
STALL = 2300.0
LOCKED = 45.0
SURFACES = {'tarmac': (1.0, 1.0), 'wet': (0.7, 1.0), 'gravel': (0.6, 2.0), 'snow': (0.3, 1.6)}
CUT = 1.6
RUNOFF = 75
RUNOFF_SPEED = 300 / 3.6
STOICH = 14.7
DENSITY = {'petrol': 745.0, 'diesel': 832.0, 'electric': 1.0}
FILLING = 0.85
GAS = 0.287
STEP = 2.0


@dataclass
class Style:
    push: float
    brake: float
    grip: float
    shift: float
    wobble: float = 0.0


STYLES = {
    'smooth': Style(push=0.15, brake=0.18, grip=0.25, shift=2400),
    'brisk': Style(push=0.28, brake=0.35, grip=0.45, shift=3800),
    'clumsy': Style(push=0.35, brake=0.5, grip=0.5, shift=3200, wobble=0.35),
    'race': Style(push=1.0, brake=0.95, grip=1.05, shift=6200),
}


@dataclass
class Leg:
    meters: float = 0.0
    radius: float = 0.0
    degrees: float = 0.0
    limit: float = 50.0
    climb: float = 0.0
    wait: float = 0.0


def straight(meters, limit, climb=0.0, wait=0.0):
    return Leg(meters=meters, limit=limit, climb=climb, wait=wait)


def bend(radius, degrees, limit=200.0, climb=0.0):
    return Leg(radius=radius, degrees=degrees, limit=limit, climb=climb)


SCENARIOS = {
    'city': [
        straight(220, 50, wait=12), bend(12, 90), straight(180, 50), bend(12, -90), straight(300, 50, wait=25),
        bend(14, 90), straight(260, 30), bend(12, 90), straight(400, 50, wait=8), bend(15, -90), straight(350, 50, wait=40),
    ],
    'road': [
        straight(600, 90), bend(120, 60, climb=6), straight(250, 90, climb=10), bend(40, -130, climb=8), straight(180, 70, climb=12),
        bend(25, 170, climb=6), straight(220, 70, climb=14), bend(60, -90, climb=8), straight(400, 90, climb=10), bend(30, 150, climb=5),
        straight(300, 80, climb=-6), bend(80, -70, climb=-8), straight(700, 90, climb=-20),
    ],
    'highway': [
        straight(3000, 120), bend(900, 25, limit=120), straight(4000, 120), bend(700, -30, limit=120), straight(5000, 120),
    ],
    'commute': [
        straight(180, 30, wait=6), bend(10, 90), straight(420, 50, wait=20), bend(14, -90), straight(650, 50, wait=35), bend(30, 60, limit=70),
        straight(900, 90), bend(200, -40, limit=90), straight(2600, 120), bend(300, 50, limit=100), straight(700, 90, wait=15), bend(15, 90),
        straight(380, 50, wait=25), bend(12, -90), straight(240, 30),
    ],
}


@dataclass
class Vehicle:
    ratios: tuple = (130.0, 75.0, 50.0, 37.0, 29.0, 24.0, 20.0)
    kilograms: float = 1400.0
    kilowatts: float = 110.0
    peak: float = 5500.0
    curve: tuple = PETROL
    idle: float = 800.0
    redline: float = 6500.0
    turbo: bool = True
    liters: float = 1.4
    tank: float = 50.0
    drag: float = 0.40
    rolling: float = 0.011
    grip: float = 1.0
    launch: float = 0.55
    stop: float = 1.0
    fuel: str = 'petrol'
    burn: float = 255.0
    automatic: bool = False
    vin: str = 'WVWZZZAUZHW000001'
    calibration: str = 'SIM-04E906-0001'
    module: str = 'ECM-EngineControl'
    codes: list = field(default_factory=list)

    @property
    def electric(self):
        return self.fuel == 'electric'

    def power(self, rpm):
        low, mid, high = self.curve
        turn = rpm / self.peak
        return max(0.0, self.kilowatts * (low * turn + mid * turn ** 2 - high * turn ** 3) / (low + mid - high))


VEHICLES = {
    'hatch': lambda: Vehicle(),
    'diesel': lambda: Vehicle(
        ratios=(118.0, 62.0, 39.0, 28.0, 22.0, 18.5), kilograms=1550, kilowatts=110, peak=3800, curve=DIESEL, redline=4800, liters=2.0, tank=55,
        drag=0.42, fuel='diesel', burn=215, vin='WVWZZZ3CZJE000002', calibration='SIM-04L906-0002',
    ),
    'sport': lambda: Vehicle(
        ratios=(128.0, 76.0, 54.0, 42.0, 33.0, 27.0), kilograms=1320, kilowatts=147, peak=7000, redline=7400, turbo=False, liters=2.0,
        drag=0.36, grip=1.15, launch=0.6, stop=1.1, burn=265, vin='JF1ZC6K72HG000003', calibration='SIM-FA20-0003',
    ),
    'van': lambda: Vehicle(
        ratios=(150.0, 80.0, 50.0, 35.0, 27.0, 22.0), kilograms=2300, kilowatts=96, peak=3500, curve=DIESEL, redline=4500, liters=2.0, tank=80,
        drag=0.78, rolling=0.013, grip=0.8, launch=0.4, stop=0.85, fuel='diesel', burn=225, vin='WV1ZZZ7HZJH000004', calibration='SIM-04L906-0004',
    ),
    'offroad': lambda: Vehicle(
        ratios=(160.0, 88.0, 55.0, 39.0, 30.0, 25.0), kilograms=2300, kilowatts=130, peak=3400, curve=DIESEL, redline=4400, liters=2.8, tank=87,
        drag=0.72, rolling=0.02, grip=0.75, launch=0.6, stop=0.85, fuel='diesel', burn=230, automatic=True, vin='JTEBR3FJ70K000005', calibration='SIM-1GD-0005',
    ),
    'automatic': lambda: Vehicle(
        ratios=(118.0, 72.0, 48.0, 36.0, 28.0, 22.0, 18.0, 15.0), kilograms=1700, kilowatts=140, peak=5200, liters=2.0, tank=60, drag=0.41,
        automatic=True, vin='WBA8E9G50GNU00006', calibration='SIM-B48-0006',
    ),
    'ev': lambda: Vehicle(
        ratios=(80.0,), kilograms=1800, kilowatts=150, peak=4000, curve=FLAT, idle=0, redline=16000, turbo=False, liters=0.0, tank=60,
        drag=0.33, rolling=0.009, launch=0.6, fuel='electric', burn=0, vin='5YJ3E7EA7KF000007', calibration='SIM-EV-0007',
    ),
    'moto': lambda: Vehicle(
        ratios=(132.0, 100.0, 84.0, 73.0, 66.0, 61.0), kilograms=280, kilowatts=88, peak=14000, redline=15500, idle=1300, turbo=False, liters=0.6, tank=17,
        drag=0.21, rolling=0.014, grip=1.2, launch=0.9, stop=1.0, burn=290, vin='JYARJ16E4GA000008', calibration='SIM-R6-0008',
    ),
    'adventure': lambda: Vehicle(
        ratios=(95.0, 68.0, 53.0, 44.0, 38.0, 33.0), kilograms=340, kilowatts=100, peak=7750, redline=9000, idle=1150, turbo=False, liters=1.25, tank=20,
        drag=0.36, rolling=0.016, grip=0.95, launch=0.8, stop=0.9, burn=280, vin='WB10A1203KZ000009', calibration='SIM-R125-0009',
    ),
}


class Drive:

    def __init__(self, scenario, style, vehicle, seed=1, surface='tarmac', outside=18.0, shuttle=0.0, reach=0.0, hop=False):
        legs = SCENARIOS[scenario]
        self.shuttle = shuttle
        self.hop = hop and self.shuttle > 0
        self.rest = 0.0
        self.reach = reach
        self.vehicle = vehicle
        base = STYLES[style]
        hold, drag = SURFACES[surface]
        vehicle.grip *= hold
        vehicle.stop *= hold
        vehicle.launch *= hold
        vehicle.rolling *= drag
        self.outside = outside
        self.form = 1.0
        self.style = Style(base.push, min(base.brake, vehicle.stop), min(base.grip, vehicle.grip), vehicle.redline * 0.93 if base.shift > 6000 else base.shift * vehicle.peak / 5500, base.wobble)
        self.clutch = 0.0
        self.volts = 14.1
        self.closed = self.shuttle > 0 and not self.hop
        self.random = random.Random(seed)
        self._lay(legs)
        self.at = 0.0
        self.speed = 0.0
        self.gear = 1
        self.rpm = vehicle.idle
        self.pedal = 0.0
        self.load = 20.0
        self.forward = 0.0
        self.lateral = 0.0
        self.coolant = outside + 5
        self.oil = outside + 2
        self.fuel = 65.0
        self.seconds = 0.0
        self.waiting = 0.0
        self.laps = 0
        self.kilowatts = 0.0
        self.air = 2.5
        self.grams = 0.17
        self.manifold = 35.0

    def _lay(self, legs):
        x = y = height = 0.0
        heading = 0.0
        self.points = []
        stops = {}
        for leg in legs:
            length = leg.meters if leg.radius == 0 else abs(math.radians(leg.degrees)) * leg.radius
            steps = max(1, round(length / STEP))
            turn = 0.0 if leg.radius == 0 else math.radians(leg.degrees) / steps
            curve = 0.0 if leg.radius == 0 else math.copysign(1 / leg.radius, leg.degrees)
            limit = leg.limit / 3.6 if leg.radius == 0 else min(leg.limit / 3.6, math.sqrt(self.style.grip * G * leg.radius))
            for _ in range(steps):
                heading += turn
                x += math.sin(heading) * length / steps
                y += math.cos(heading) * length / steps
                height += leg.climb / steps
                self.points.append((x, y, height, heading, curve, limit))
            if leg.wait:
                stops[len(self.points) - 1] = leg.wait
        if self.reach:
            self.points = self.points[:max(2, int(self.reach / STEP))]
            stops = {index: wait for index, wait in stops.items() if index < len(self.points) - 1}
        self.rests = {}
        if self.shuttle:
            line = len(self.points) - 1
            x, y, height, heading, _, _ = self.points[line]
            self.points += [(x + math.sin(heading) * STEP * step, y + math.cos(heading) * STEP * step, height, heading, 0.0, RUNOFF_SPEED) for step in range(1, RUNOFF + 1)]
            stops[line] = self.shuttle
            if not self.hop:
                out = len(self.points)
                self.points += [(x, y, height, heading + math.pi, -curve, limit) for x, y, height, heading, curve, limit in reversed(self.points)]
                self.rests = {out - 1: self.shuttle, 2 * out - 1: self.shuttle}
                stops.update(self.rests)
        self.step = STEP
        self.length = len(self.points) * STEP
        self.stops = stops
        allowed = [point[5] for point in self.points]
        for index in stops:
            allowed[index] = 0.0
        if not self.closed:
            allowed[-1] = 0.0
        passes = 2 if self.closed else 1
        for _ in range(passes):
            for index in range(len(allowed) - 2, -1, -1):
                used = min(1.0, allowed[index + 1] ** 2 * abs(self.points[index][4]) / G / self.style.grip)
                allowed[index] = min(allowed[index], math.sqrt(allowed[index + 1] ** 2 + 2 * self.style.brake * G * 0.9 * max(math.sqrt(1 - used ** 2), 0.35) * STEP))
            if self.closed:
                allowed[-1] = min(allowed[-1], math.sqrt(allowed[0] ** 2 + 2 * self.style.brake * G * STEP))
        self.allowed = allowed

    def _point(self, at):
        return self.points[min(int(at / STEP), len(self.points) - 1)]

    @property
    def finished(self):
        return not self.closed and not self.hop and self.at >= self.length - 3 * STEP and self.speed < 0.3

    def advance(self, seconds):
        car = self.vehicle
        self.seconds += seconds
        if self.hop and self.at >= self.length - 3 * STEP and self.speed < 0.3:
            self.rest += seconds
            if self.rest >= self.shuttle:
                self.rest = 0.0
                self.at = 0.0
                self.laps += 1
                self.gear = 1
                self.waiting = self.shuttle
        index = min(int(self.at / STEP), len(self.points) - 1)
        if self.waiting > 0:
            self.waiting -= seconds
            target = 0.0
        else:
            target = self.allowed[index] * self.form
            near = next((spot for spot in (index, index + 1, index + 2) if self.stops.get(spot, 0) > 0), None)
            if near is not None and self.speed < 0.3:
                self.waiting = self.stops[near]
                self.stops[near] = -1
                self.allowed[near] = self.points[near][5]
        ahead = self.allowed[min(index + 1, len(self.allowed) - 1)] if not self.closed else self.allowed[(index + 1) % len(self.allowed)]
        wanted = min(target, ahead) if self.waiting <= 0 else 0.0
        wobble = self.style.wobble * math.sin(self.seconds * 2.2) if self.speed > 8 else 0.0
        _, _, _, _, curve, _ = self._point(self.at)
        slope = 0.0
        if index + 1 < len(self.points):
            slope = (self.points[index + 1][2] - self.points[index][2]) / STEP
        resist = car.rolling * G + car.drag * self.speed ** 2 / car.kilograms + slope * G
        self.clutch = max(0.0, self.clutch - seconds)
        if car.electric:
            able = car.kilowatts * 1000 * DRIVELINE / max(self.speed, car.peak / car.ratios[0] / 3.6) / car.kilograms
        else:
            able = 0.0 if self.clutch > 0 else car.power(self.rpm) * 1000 * DRIVELINE / max(self.speed, 3.0) / car.kilograms
        if self.rpm >= car.redline:
            able = 0.0
        spare = math.sqrt(max(0.0, 1 - min(1.0, abs(self.lateral) / self.style.grip) ** 2))
        top = min(able - resist, car.launch * G * max(spare, 0.15))
        if wanted > self.speed + 0.2:
            pull = min(self.style.push * G * (1 + wobble), top)
        elif wanted < self.speed - 0.1:
            pull = -min(self.style.brake * G * max(spare, 0.35), (self.speed - wanted) / seconds)
        else:
            pull = min((wanted - self.speed) / seconds, top)
        before = self.speed
        self.speed = max(0.0, self.speed + pull * seconds)
        self.forward = (self.speed - before) / seconds / G
        self.at += (before + self.speed) / 2 * seconds
        if self.at >= self.length:
            if self.closed:
                self.at -= self.length
                self.laps += 1
                for spot, wait in self.rests.items():
                    self.stops[spot] = wait
                    self.allowed[spot] = 0.0
                self.form = self.random.uniform(0.965, 1.0)
            else:
                self.at = self.length - 0.01
        self.lateral = self.speed * self.speed * curve / G
        demand = car.kilograms * (max(pull, 0) + resist) * self.speed / 1000 / DRIVELINE
        geared = self.gear
        self._shift()
        if self.gear > geared and pull > 0 and not car.automatic and not car.electric:
            self.clutch = SHIFT
        kmh = self.speed * 3.6
        coupled = kmh * car.ratios[self.gear - 1]
        self.kilowatts = max(0.0, min(car.kilowatts if car.electric else car.power(max(coupled, car.idle)), demand))
        full = max(car.power(max(coupled, car.idle + 400)), 1.0)
        self.load = max(12.0 if pull <= 0 else 20.0, min(100.0, self.kilowatts / full * 100))
        self.pedal = 0.0 if pull < -0.2 or (self.speed < 0.3 and wanted == 0) else min(100.0, self.load * 0.9 + (8 if self.speed > 1 else 0))
        slip = car.idle + (STALL - car.idle) * self.pedal / 100 if car.automatic and kmh < LOCKED and self.gear <= 2 else 0.0
        self.rpm = max(coupled, slip, car.idle + self.random.uniform(-15, 15)) if kmh > 2 or car.electric else car.idle + self.random.uniform(-20, 20)
        if car.electric:
            self.rpm = coupled
        heat = 273.15 + 25
        if car.electric:
            self.air = 0.0
            self.grams = 0.0
            self.manifold = 100.0
        elif car.fuel == 'diesel':
            self.manifold = 100 + (130 if car.turbo else 0) * self.load / 100
            self.air = car.liters * self.rpm / 120 * 0.9 * self.manifold / (GAS * heat)
            self.grams = 0.06 * car.liters + self.kilowatts * car.burn * (1 + 0.35 * (1 - self.load / 100) ** 2) / 3600
        else:
            self.grams = 0.06 * car.liters + self.kilowatts * car.burn * (1 + 0.35 * (1 - self.load / 100) ** 2) / 3600
            self.air = self.grams * STOICH
            self.manifold = max(25.0, min(100.0 + (90 if car.turbo else 0), self.air * GAS * heat * 120 / (car.liters * max(self.rpm, car.idle) * FILLING)))
        if not car.electric and pull < -0.3 and self.speed > 3 and coupled > car.idle * CUT:
            self.grams = 0.0
            self.air = car.liters * self.rpm / 120 * FILLING * 30 / (GAS * heat) if car.fuel == 'petrol' else self.air
            self.manifold = 30.0 if car.fuel == 'petrol' else self.manifold
        chill = max(0.4, 1 - (18 - self.outside) / 60)
        self.coolant = min(90.0 + self.random.uniform(-0.4, 0.4), self.coolant + seconds * (0.25 + self.kilowatts / 200) * chill)
        hot = 88 + 30 * self.kilowatts / max(car.kilowatts, 1.0)
        self.oil += (min(hot, self.coolant + 8) - self.oil) * seconds / 90 if self.oil < self.coolant + 8 else (hot - self.oil) * seconds / 120
        self.volts = 14.1 + self.random.uniform(-0.05, 0.05)
        self.fuel = max(0.0, self.fuel - (self.kilowatts / 3600 * seconds / car.tank * 100 if car.electric else self.rate / 3600 * seconds / car.tank * 100))

    @property
    def rate(self):
        return self.grams / DENSITY[self.vehicle.fuel] * 3600

    def _shift(self):
        car = self.vehicle
        kmh = self.speed * 3.6
        if kmh < 6:
            self.gear = 1
            return
        while self.gear < len(car.ratios) and kmh * car.ratios[self.gear - 1] > self.style.shift:
            self.gear += 1
        low = max(car.idle * (1.55 if self.style.wobble == 0 else 1.25), self.style.shift * 0.42)
        while self.gear > 1 and kmh * car.ratios[self.gear - 1] < low:
            self.gear -= 1
