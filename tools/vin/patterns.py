"""Writes app/src/main/assets/vin_patterns.tsv: WMI, first year, last year, positions 4-8 pattern, make, model.

The input is a directory with one file per WMI as built from the NHTSA vPIC database (public domain),
one line per pattern: first year, last year, pattern, then element and value pairs (26 make, 28 model).
"""
import pathlib
import sys

OUT = pathlib.Path(__file__).resolve().parents[2] / 'app/src/main/assets/vin_patterns.tsv'


def main(source):
    rows = {}
    for path in pathlib.Path(source).iterdir():
        if len(path.name) != 3:
            continue
        for line in path.read_text(encoding='utf-8').split('\n\n')[0].splitlines():
            cells = line.split('\t')
            pairs = dict(zip(cells[3::2], cells[4::2]))
            if len(cells) < 5 or '28' not in pairs:
                continue
            first = int(cells[0])
            last = int(cells[1]) if cells[1] else 0
            key = (path.name, cells[2], pairs.get('26', ''), pairs['28'])
            low, high = rows.get(key, (first, last))
            rows[key] = (min(low, first), 0 if 0 in (high, last) else max(high, last))
    lines = sorted(f'{wmi}\t{low}\t{high or ""}\t{pattern}\t{make}\t{model}' for (wmi, pattern, make, model), (low, high) in rows.items())
    OUT.write_text('\n'.join(lines) + '\n', encoding='utf-8')
    print(len(lines), file=sys.stderr)


main(sys.argv[1])
