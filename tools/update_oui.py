"""Refresh the factual common-vendor IEEE MA-L subset; never run by the Android app."""
from pathlib import Path
import csv
import io
import urllib.request

source = 'https://standards-oui.ieee.org/oui/oui.csv'
aliases = [('cisco', 'Cisco'), ('huawei', 'Huawei'), ('h3c', 'H3C'), ('ruijie', 'Ruijie'),
           ('ubiquiti', 'Ubiquiti'), ('tp-link', 'TP-Link'), ('aruba', 'Aruba'),
           ('juniper', 'Juniper'), ('mikrotik', 'MikroTik'), ('zte', 'ZTE'),
           ('xiaomi', 'Xiaomi'), ('netgear', 'NETGEAR'), ('d-link', 'D-Link')]
with urllib.request.urlopen(source, timeout=60) as response:
    rows = csv.DictReader(io.StringIO(response.read().decode('utf-8-sig')))
    entries = {}
    for row in rows:
        for needle, brand in aliases:
            if needle in row['Organization Name'].lower():
                entries[row['Assignment']] = brand
                break
target = Path(__file__).resolve().parents[1] / 'app/src/main/assets/oui.csv'
target.parent.mkdir(parents=True, exist_ok=True)
with target.open('w', encoding='utf-8', newline='') as output:
    writer = csv.writer(output, lineterminator='\n')
    writer.writerow(['prefix', 'vendor'])
    writer.writerows(sorted(entries.items()))
print(f'Wrote {len(entries)} IEEE MA-L prefixes to {target}')
