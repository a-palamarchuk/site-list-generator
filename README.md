# Site List Generator

A Java command-line tool that generates an HTML list of company websites to visit, filtered by
already-visited sites and optionally sorted by distance from a specified location.

Designed to work with the [VisitLogger](https://github.com/a-palamarchuk/visit-logger) Firefox
extension as part of a job search workflow:

1. Scrape company locations in a target area using
   [Apify Google Maps Scraper](https://apify.com/compass/crawler-google-places)
2. Export your visit log from the VisitLogger extension
3. Run SiteListGenerator to produce a filtered, sorted HTML page
4. Open the HTML page in Firefox and use VisitLogger's automated tab queue to work through the list

## Requirements

- Java 21
- Gradle (wrapper included)

## Usage

```bash
./gradlew run --args="--scraped=<scraper-output.json> --visited=<visit-log.json> --site-list=<output.html> [--center=<lat,lng>]"
```

**Options**

| Option | Short | Required | Description |
|---|---|---|---|
| `--scraped` | `-s` | Yes | JSON output file from Apify Google Maps Scraper |
| `--visited` | `-v` | Yes | JSON visit log exported from VisitLogger extension |
| `--site-list` | `-l` | Yes | Output HTML file path |
| `--center` | `-c` | No | Latitude and longitude to sort results by distance, e.g. `38.79,-77.38` |
| `--help` | `-h` | No | Print usage and exit |

**Example**

```bash
./gradlew run --args="--scraped=nova-corporate-2024-06-29.json --visited=visitedSites_2024-06-30.json --site-list=nova_corporate.html --center=38.791783172953146,-77.38555584591047"
```

## Output

An HTML table listing company websites not yet in the visit log, each linked to the company's
website and Google Maps entry. When `--center` is specified, entries are sorted by distance in 
miles from that location.

## Architecture

A single-class CLI application using:
- **Jackson** for JSON parsing of scraper output and visit log
- **Apache Commons CLI** for option parsing
- **Haversine formula** for geographic distance calculation and sorting

Input formats are determined by their respective source tools: the scraper output follows the
Apify Google Maps Scraper schema; the visit log follows the VisitLogger export format.

## Development

```bash
./gradlew build
./gradlew run --args="--help"
```
