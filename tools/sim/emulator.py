import asyncio
import math
import pathlib

G = 9.80665
KNOT = 1.852


class Console:

    def __init__(self, port=5554):
        self.port = port
        self.writer = None

    async def open(self):
        reader, self.writer = await asyncio.open_connection('127.0.0.1', self.port)
        token = pathlib.Path.home() / '.emulator_console_auth_token'
        self.writer.write(f'auth {token.read_text().strip()}\n'.encode())
        await self.writer.drain()
        asyncio.ensure_future(self._drain(reader))

    @staticmethod
    async def _drain(reader):
        while await reader.read(4096):
            pass

    def send(self, command):
        self.writer.write(command.encode() + b'\n')

    def place(self, drive):
        latitude, longitude, height, _ = drive.place
        self.send(f'geo fix {longitude:.7f} {latitude:.7f} {height:.1f} 12 {drive.speed * 3.6 / KNOT:.2f}')

    def motion(self, drive):
        if drive.vehicle.rider:
            self.send(f'sensor set acceleration 0:{G * math.sqrt(1 + drive.lateral ** 2):.3f}:{-drive.forward * G:.3f}')
            self.send(f'sensor set gyroscope {-drive.yaw * math.sin(drive.lean):.4f}:{-drive.yaw * math.cos(drive.lean):.4f}:{-drive.roll:.4f}')
            return
        self.send(f'sensor set acceleration {drive.lateral * G:.3f}:{G:.3f}:{-drive.forward * G:.3f}')
        self.send(f'sensor set gyroscope 0:{-drive.yaw:.4f}:0')
