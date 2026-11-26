"""Bundles OBDb manufacturer signal sets (CC BY-SA 4.0) into app/src/main/assets/vehicles.jsonl, and their names into models.txt.

Each line is one OBDb repository: ["Volkswagen-Golf", [command, ...]], where a command is
[header, reply header, request, seconds between reads, flow control, [from year, to year], [signal, ...]]
and a signal is [id, name, first bit, bits, mul, div, add, signed, unit].
Set GITHUB_TOKEN to raise the GitHub API rate limit.
"""
import json
import os
import sys
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

API = 'https://api.github.com/orgs/OBDb/repos?per_page=100&page={}'
RAW = 'https://raw.githubusercontent.com/OBDb/{}/main/signalsets/v3/default.json'
ASSETS = Path(__file__).resolve().parents[2] / 'app/src/main/assets'
OUT = ASSETS / 'vehicles.jsonl'
KEYS = ASSETS / 'models.txt'
SKIP = {'SAEJ1979', '.github', 'meta', 'schemas'}
UNITS = {
    'celsius': '°C', 'kilometers': 'km', 'percent': '%', 'kilometersPerHour': 'km/h', 'centimeters': 'cm', 'volts': 'V',
    'bars': 'bar', 'newtonMeters': 'Nm', 'liters': 'L', 'amps': 'A', 'ampereHours': 'Ah', 'rpm': 'rpm',
    'metersPerSecondSquared': 'm/s²', 'kilopascal': 'kPa', 'degrees': '°', 'seconds': 's', 'hours': 'h', 'minutes': 'min',
    'kilowatts': 'kW', 'kilowattHours': 'kWh', 'grams': 'g', 'milliseconds': 'ms', 'hertz': 'Hz', 'ohms': 'Ω', 'watts': 'W',
    'milliamps': 'mA', 'millivolts': 'mV', 'kilograms': 'kg', 'meters': 'm', 'litersPerHour': 'L/h', 'gramsPerSecond': 'g/s',
    'psi': 'psi', 'millimeters': 'mm', 'milligrams': 'mg', 'pascal': 'Pa', 'megapascal': 'MPa', 'bar': 'bar',
}


def fetch(url):
    request = urllib.request.Request(url, headers={'User-Agent': 'obd-signal-bundler'})
    token = os.environ.get('GITHUB_TOKEN')
    if token and 'api.github.com' in url:
        request.add_header('Authorization', f'Bearer {token}')
    with urllib.request.urlopen(request, timeout=30) as response:
        return response.read()


def repositories():
    names, page = [], 1
    while True:
        batch = json.loads(fetch(API.format(page)))
        if not batch:
            return sorted(name for name in names if name not in SKIP)
        names += [repo['name'] for repo in batch if not repo.get('archived')]
        page += 1


def signal(raw, start):
    fmt = raw.get('fmt', {})
    if 'map' in fmt or 'len' not in fmt:
        return None
    return [
        raw['id'][:40], raw.get('name', raw['id']), fmt.get('bix', start), fmt['len'],
        fmt.get('mul', 1), fmt.get('div', 1), fmt.get('add', 0), 1 if fmt.get('sign') else 0, UNITS.get(fmt.get('unit', ''), ''),
    ]


def command(raw):
    header, receive, service = raw.get('hdr', ''), raw.get('rax', ''), raw.get('cmd', {})
    if len(header) != 3 or len(receive) != 3 or 'eax' in raw or len(service) != 1:
        return None
    (mode, pid), = service.items()
    signals, start = [], 0
    for item in raw.get('signals', []):
        row = signal(item, start)
        if row:
            signals.append(row)
            start = row[2] + row[3]
    if not signals:
        return None
    years = raw.get('filter', {})
    return [header, receive, mode + pid, raw.get('freq', 1), 1 if raw.get('fcm1') else 0, [years.get('from', 0), years.get('to', 0)], signals]


def vehicle(name):
    try:
        data = json.loads(fetch(RAW.format(name)))
    except Exception:
        return None
    commands = [row for row in map(command, data.get('commands', [])) if row]
    return [name, commands] if commands else None


def main():
    names = repositories()
    with ThreadPoolExecutor(16) as pool:
        vehicles = [row for row in pool.map(vehicle, names) if row]
    KEYS.write_text(''.join(row[0] + '\n' for row in vehicles))
    OUT.write_text(''.join(json.dumps(row, ensure_ascii=False, separators=(',', ':')) + '\n' for row in vehicles))
    signals = sum(len(c[6]) for v in vehicles for c in v[1])
    print(f'{len(vehicles)} vehicles, {signals} signals, {OUT.stat().st_size // 1024} KB', file=sys.stderr)


if __name__ == '__main__':
    main()
