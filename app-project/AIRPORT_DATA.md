# Airport data — research and organisation

## Best source: OurAirports
- https://ourairports.com/data/ — public domain (GitHub mirror: Unlicense),
  nightly CSVs: airports, runways, frequencies, navaids, countries, regions.
- 86,611 airports / 49,959 runways in the snapshot used (2026-12-28).
- Alternatives rejected: OpenFlights (ODbL share-alike, stale), commercial
  APIs (key/cost, offline-unfriendly), scraping (licence unclear).

## What is bundled
`app/src/main/assets/airports_ourairports.tsv` — 3,244 airports filtered to
large/medium, IATA code present, scheduled service (or large), longest open
runway joined from runways.csv. Fields: code, name, city, country, lat, lon,
elevation ft, runway heading, runway length m, province/region name, continent.
Merged at startup with the curated list (curated wins on duplicate codes, so
37 Pakistan airports keep province detail). Total in app: ~3,350 airports.

## Organisation
Search/atlas organise by continent region (Africa, Asia, Europe, North/South
America, Oceania) then country then city; Pakistan first. Filters: text
(every word matches code/name/city/country/province/region), country, region,
Pakistan-only, minimum runway. Atlas sorts by distance with bearing.

## Update path
Re-download the CSVs, re-run the filter, replace the TSV. Future packs:
frequencies/navaids for ATC realism, region packs to keep APK small.
Simulation only — not for real navigation.
