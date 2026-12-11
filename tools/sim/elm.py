import asyncio
import math

FUNCTIONAL = '7DF'
ENGINE = '7E0'


def text(value):
    return ''.join(f'{byte:02X}' for byte in value.encode())


def fault(code):
    kind = 'PCBU'.index(code[0])
    return f'{(kind << 14) | int(code[1:], 16):04X}'


class Adapter:

    def __init__(self, drive, silent=(), lag=0.0, outage=None, speedo=1.0, chip=None, bus=None, refuse=False):
        self.chip = chip
        self.bus = bus or []
        self.raw = False
        self.passes = None
        self.before = 0.0
        self.drive = drive
        self.silent = {pid.upper() for pid in silent}
        self.lag = lag
        self.outage = outage
        self.headers = False
        self.header = FUNCTIONAL
        self.cleared = False
        self.refuse = refuse
        self.pids = {
            '04': lambda car: f'{round(car.load * 2.55):02X}',
            '05': lambda car: f'{round(car.coolant) + 40:02X}',
            '06': lambda car: f'{128 + round(2 * math.sin(car.seconds / 7)):02X}',
            '07': lambda car: '83',
            '0B': lambda car: f'{round(car.manifold):02X}',
            '0C': lambda car: f'{round(car.rpm * 4):04X}',
            '0D': lambda car: f'{min(255, int(car.speed * 3.6 * speedo)):02X}',
            '0F': lambda car: f'{round(car.outside) + 7 + 40:02X}',
            '10': lambda car: f'{round(car.air * 100):04X}',
            '11': lambda car: f'{round((12 + car.pedal * 0.8) * 2.55):02X}',
            '1F': lambda car: f'{min(65535, int(car.seconds)):04X}',
            '21': lambda car: '0000' if self.cleared or not car.vehicle.codes else '002A',
            '2F': lambda car: f'{round(car.fuel * 2.55):02X}',
            '31': lambda car: '0C80',
            '33': lambda car: '65',
            '42': lambda car: f'{round(car.volts * 1000):04X}',
            '46': lambda car: f'{round(car.outside) + 40:02X}',
            '49': lambda car: f'{round(car.pedal * 2.55):02X}',
            '51': lambda car: {'petrol': '01', 'diesel': '04', 'electric': '08'}[car.vehicle.fuel],
            '5C': lambda car: f'{round(car.oil) + 40:02X}',
            '5E': lambda car: f'{round(car.rate * 20):04X}',
        }

        if drive.vehicle.electric:
            for pid in ('05', '06', '07', '0B', '0F', '10', '5C', '5E'):
                del self.pids[pid]
        if drive.vehicle.fuel == 'diesel':
            for pid in ('06', '07'):
                del self.pids[pid]

    def supported(self, base):
        mask = 0
        for offset in range(1, 33):
            code = f'{base + offset:02X}'
            if code in self.pids or (offset == 32 and any(int(pid, 16) > base + 32 for pid in self.pids)):
                mask |= 1 << (32 - offset)
        return f'{mask:08X}'

    def codes(self):
        return [] if self.cleared else self.drive.vehicle.codes

    def answer(self, command):
        command = command.replace(' ', '').upper()
        if command.startswith('ST'):
            return self.direct(command)
        if command.startswith('AT'):
            return self.adapter(command)
        if self.header not in (FUNCTIONAL, ENGINE):
            return 'NO DATA'
        reply = self.engine(command)
        if reply is None:
            return 'NO DATA'
        return self.frames('7E8', reply) if self.headers else reply

    def direct(self, command):
        if self.chip is None:
            return '?'
        if command == 'STI':
            return self.chip
        if command in ('STFAC', 'STFA'):
            self.passes = None
        elif command.startswith('STFPA'):
            pattern, mask = command[5:].split(',')
            self.passes = (self.passes or []) + [(int(pattern, 16), int(mask, 16))]
        if not command.startswith('STPX'):
            return 'OK'
        fields = dict(field.split(':', 1) for field in command[4:].split(',') if ':' in field)
        if fields.get('H', self.header) not in (FUNCTIONAL, ENGINE) or 'D' not in fields:
            return 'NO DATA'
        reply = self.engine(fields['D'])
        if reply is None:
            return 'NO DATA'
        return self.frames('7E8', reply) if self.headers else reply

    def adapter(self, command):
        if command == 'ATH1':
            self.headers = True
        elif command == 'ATH0':
            self.headers = False
        elif command in ('ATZ', 'ATWS'):
            self.headers = False
            self.header = FUNCTIONAL
        elif command.startswith('ATSH'):
            self.header = command[4:]
        elif command in ('ATCAF0', 'ATCAF1'):
            self.raw = command.endswith('0')
        elif command == 'ATAR':
            self.passes = None
        elif command.startswith('ATCF') and command[4:5] != 'C':
            self.passes = [(int(command[4:], 16), (self.passes or [(0, 0x7FF)])[0][1])]
        elif command.startswith('ATCM'):
            self.passes = [((self.passes or [(0, 0)])[0][0], int(command[4:], 16))]
        if command in ('ATZ', 'ATWS', 'ATI'):
            return 'ELM327 v1.5'
        if command == 'ATDP':
            return 'ISO 15765-4 (CAN 11/500)'
        if command == 'ATDPN':
            return 'A6'
        if command == 'ATRV':
            return f'{self.drive.volts:.1f}V'
        return 'OK'

    def engine(self, command):
        car = self.drive
        codes = self.codes()
        if command == '3E00':
            return '7E00'
        if command == '19020D':
            return '5902FF'
        if command == '0101':
            return f'4101{(0x80 if codes else 0) | len(codes):02X}076500' if not self.cleared else '410100076565'
        if command == '03':
            return f'43{len(codes):02X}' + ''.join(fault(code) for code in codes)
        if command == '07':
            return '4700'
        if command == '0A':
            return '4A00'
        if command in ('04', '14FFFFFF'):
            if self.refuse:
                return f'7F{command[:2]}22'
            self.cleared = True
            return '44' if command == '04' else '54'
        if command == '0902':
            return '490201' + text(car.vehicle.vin)
        if command == '0904':
            return '490401' + text(car.vehicle.calibration)
        if command == '090A':
            return '490A01' + text(car.vehicle.module)
        if command.startswith('06'):
            return f'46{command[2:]}00000000'
        if command[:2] not in ('01', '02') or len(command) < 4:
            return None
        body = command[2:]
        if command.startswith('02'):
            if not codes:
                return None
            answer = ''
            for pid in (body[index:index + 2] for index in range(0, len(body) - 1, 4)):
                if pid == '02':
                    answer += '0200' + fault(codes[0])
                elif int(pid, 16) % 32 == 0:
                    answer += pid + '00' + self.supported(int(pid, 16))
                elif pid in self.pids:
                    answer += pid + '00' + self.pids[pid](car)
            return '42' + answer if answer else None
        if len(body) % 2:
            body = body[:-1]
        answer = ''
        for pid in (body[index:index + 2] for index in range(0, len(body), 2)):
            if int(pid, 16) % 32 == 0:
                answer += pid + self.supported(int(pid, 16))
            elif pid in self.pids and pid not in self.silent:
                answer += pid + self.pids[pid](car)
        return '41' + answer if answer else None

    @staticmethod
    def frames(ecu, payload):
        length = len(payload) // 2
        if length <= 7:
            return f'{ecu}{length:02X}{payload}'
        rest = [payload[index:index + 14] for index in range(12, len(payload), 14)]
        return '\r'.join([f'{ecu}{0x1000 + length:04X}{payload[:12]}'] + [f'{ecu}{0x21 + index:02X}{part}' for index, part in enumerate(rest)])

    def broadcast(self):
        car = self.drive
        kmh = car.speed * 3.6
        slowing = max(0.0, (self.before - kmh) * 50)
        self.before = kmh
        told = {'FL': kmh, 'FR': kmh, 'RL': kmh, 'RR': kmh, 'Steering': car.lateral * 60, 'Brake': min(120.0, slowing * 4), 'Pedal': car.pedal, 'Revs': car.rpm}
        frames = {}
        for signal in self.bus:
            data = frames.setdefault(signal['id'], [0] * 8)
            raw = round((told[signal['role']] - signal['add']) / signal['mul']) & ((1 << signal['bits']) - 1)
            bit = signal['start']
            for index in range(signal['bits']):
                one = raw >> (index if signal['little'] else signal['bits'] - 1 - index) & 1
                data[bit // 8] |= one << (bit % 8)
                bit = bit + 1 if signal['little'] else bit + 15 if bit % 8 == 0 else bit - 1
        heard = [frame for frame in frames if self.passes is None or any(frame & mask == pattern & mask for pattern, mask in self.passes)]
        return ''.join(f'{frame:03X}' + ''.join(f'{byte:02X}' for byte in frames[frame]) + '\r' for frame in heard)

    async def monitor(self, reader, writer):
        while True:
            if self.raw and self.headers:
                writer.write(self.broadcast().encode())
                await writer.drain()
            try:
                await asyncio.wait_for(reader.read(1), 0.02)
                writer.write(b'STOPPED\r\r>')
                return await writer.drain()
            except asyncio.TimeoutError:
                pass

    async def serve(self, reader, writer):
        print('adapter: the app connected')
        buffer = b''
        try:
            while True:
                chunk = await reader.read(256)
                if not chunk:
                    break
                buffer += chunk
                while b'\r' in buffer:
                    line, buffer = buffer.split(b'\r', 1)
                    if self.outage and self.drive.seconds % self.outage[0] < self.outage[1]:
                        continue
                    if line.upper().replace(b' ', b'') in (b'ATMA', b'STM'):
                        await self.monitor(reader, writer)
                        continue
                    await asyncio.sleep(self.lag if not line.upper().startswith(b'AT') else 0.002)
                    writer.write(self.answer(line.decode('ascii', 'ignore')).encode() + b'\r\r>')
                    await writer.drain()
        except ConnectionError:
            pass
        print('adapter: the app left')
