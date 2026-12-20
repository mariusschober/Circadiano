"""Generate the bundled offline city index from a GeoNames cities15000.zip export."""
import sys
import zipfile
from pathlib import Path

rows = []
with zipfile.ZipFile(sys.argv[1]) as archive, archive.open('cities15000.txt') as cities:
    for line in cities:
        fields = line.decode('utf-8').split('\t')
        name, ascii_name = fields[1:3]
        lat, lon, country, population, zone = (fields[i] for i in (4, 5, 8, 14, 17))
        if zone and name:
            key = ascii_name.lower()
            row = f'{key}\t{name}\t{country}\t{float(lat):.3f}\t{float(lon):.3f}\t{zone}\n'
            rows.append((-int(population), row))
target = Path(__file__).resolve().parents[1] / 'app/src/main/assets/cities.tsv'
target.write_text(''.join(row for _, row in sorted(rows)), encoding='utf-8')
