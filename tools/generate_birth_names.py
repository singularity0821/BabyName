#!/usr/bin/env python3
"""Add recent birth names that are missing from the bundled name list.

Usage countries come from official birth statistics. A language of origin is added when the
English, German or French entry of the English Wiktionary states it (`{{given name|..|from=..}}`).
Names listed in birth_name_classification.txt (an AI judgement, not sourced) get their foreign
origin instead of the usage countries.
"""
import argparse
import collections
import csv
import io
import json
import math
import pathlib
import re
import unicodedata
import urllib.parse
import urllib.request
import zipfile
from xml.etree import ElementTree

import import_wiktionary_meanings as wiktionary

ROOT = pathlib.Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app" / "src" / "main" / "assets"
ORIGINS = ROOT / "tools" / "birth_name_origins.json"
CLASSIFICATION = ROOT / "tools" / "birth_name_classification.txt"
SUPPLEMENT = ASSETS / "babynames_supplement.csv"
MARKER = "# supplement-birth-names"

# A name is added when one source counts it this often over its three years ...
THRESHOLD = 20
# ... and is then listed for every country with at least this many births.
COUNTRY_MINIMUM = 5

# Wiktionary `from=` values that correspond to an origin of the app. Others are ignored.
LANGUAGE_ORIGINS = {
    "Albanian": "Albania", "Ancient Greek": "Ancient Greek", "Arabic": "Arabia/Persia",
    "Armenian": "Armenia", "Basque": "Spain", "Breton": "France", "Bulgarian": "Bulgaria",
    "Chinese": "China", "Mandarin": "China", "Croatian": "Croatia", "Czech": "Czech Republic",
    "Danish": "Denmark", "Dutch": "Netherlands", "English": "Great Britain",
    "Estonian": "Estonia", "Finnish": "Finland", "French": "France", "Georgian": "Georgia",
    "German": "Germany", "Germanic languages": "Ancient Germanic", "Greek": "Greece",
    "Hebrew": "Israel", "Biblical Hebrew": "Israel", "Hindi": "India", "Sanskrit": "India",
    "Punjabi": "India", "Tamil": "India", "Hungarian": "Hungary", "Icelandic": "Iceland",
    "Irish": "Ireland", "Italian": "Italy", "Japanese": "Japan", "Korean": "Korea",
    "Latin": "Ancient Rome", "Latvian": "Latvia", "Lithuanian": "Lithuania",
    "Norwegian": "Norway", "Old English": "Great Britain", "Old French": "France",
    "Old Irish": "Ireland", "Old Norse": "Ancient Scandinavia", "Persian": "Arabia/Persia",
    "Polish": "Poland", "Portuguese": "Portugal", "Romanian": "Romania", "Russian": "Russia",
    "Scottish Gaelic": "Great Britain", "Serbo-Croatian": "Serbia", "Slovak": "Slovakia",
    "Slovene": "Slovenia", "Spanish": "Spain", "Swedish": "Sweden", "Turkish": "Turkey",
    "Ottoman Turkish": "Turkey", "Ukrainian": "Ukraine", "Vietnamese": "Vietnam",
    "Welsh": "Great Britain",
}

# Origins that are not taken over into the birth countries even when only Wiktionary states them.
NON_LOCAL = {"Arabia/Persia", "Turkey", "India", "China", "Japan", "Korea", "Vietnam"}

BERLIN_YEARS = ("2021", "2022", "2023")
YEARS = ("2023", "2024", "2025")
ONS = ("https://www.ons.gov.uk/file?uri=/peoplepopulationandcommunity/birthsdeathsandmarriages/"
       "livebirths/datasets/babynamesenglandandwalesbabynamesstatistics{kind}/{year}/{file}")
XLSX = "{http://schemas.openxmlformats.org/spreadsheetml/2006/main}"
RELATIONSHIP = "{http://schemas.openxmlformats.org/officeDocument/2006/relationships}id"


def fold(name):
    """Lower case without accents, but keeping the ring of `å`."""
    return "".join(c for c in unicodedata.normalize("NFD", name.lower())
                   if unicodedata.category(c) != "Mn" or c == "\u030a")


def fetch(url, headers=None):
    request = urllib.request.Request(url, headers={"User-Agent": wiktionary.USER_AGENT, **(headers or {})})
    with urllib.request.urlopen(request, timeout=300) as response:
        return response.read()


def cached(directory, filename, url, headers=None):
    path = directory / filename
    if not path.exists():
        path.write_bytes(fetch(url, headers))
    return path


def berlin(directory):
    path = directory / "berlin.json"
    if not path.exists():
        repository = "berlin/haeufige-vornamen-berlin"
        tree = json.loads(fetch(f"https://api.github.com/repos/{repository}/git/trees/main?recursive=1"))
        rows = []
        for item in tree["tree"]:
            parts = item["path"].split("/")
            if len(parts) > 2 and parts[0] == "data" and parts[1] in BERLIN_YEARS and parts[-1].endswith(".csv"):
                url = f"https://raw.githubusercontent.com/{repository}/main/{urllib.parse.quote(item['path'])}"
                text = fetch(url).decode("utf-8-sig")
                delimiter = ";" if ";" in text.splitlines()[0] else ","
                rows += [[r["vorname"], r["geschlecht"], int(r["anzahl"])]
                         for r in csv.DictReader(text.splitlines(), delimiter=delimiter)]
        path.write_text(json.dumps(rows, ensure_ascii=False), encoding="utf-8")
    for name, sex, count in json.loads(path.read_text(encoding="utf-8")):
        yield name, "F" if sex.strip().lower() in ("w", "f") else "M", count


def austria(directory):
    path = cached(directory, "at_OGDEXT_VORNAMEN_1.csv",
                  "https://data.statistik.gv.at/data/OGDEXT_VORNAMEN_1.csv")
    with path.open(encoding="utf-8-sig") as file:
        for row in csv.DictReader(file, delimiter=";"):
            if row["C-JAHR-0"][:4] in YEARS:
                sex = "M" if row["C-GESCHLECHT-0"].endswith("1") else "F"
                yield row["F-VORNAME_NORMALISIERT"], sex, int(row["F-ANZAHL_LGEB"])


def switzerland(directory):
    for filename, table, sex in (("ch1.csv", 1, "M"), ("ch2.csv", 2, "F")):
        path = cached(
            directory, filename,
            "https://disseminate.stats.swiss/rest/data/"
            f"CH1.BEVNAT,DF_BEVNAT_PRENOMS_{table},1.0.0/all?startPeriod={YEARS[0]}",
            {"Accept": "application/vnd.sdmx.data+csv;labels=both", "Accept-Language": "de"},
        )
        with path.open(encoding="utf-8-sig") as file:
            for row in csv.DictReader(file):
                # Only national rows: cantons suppress rare names.
                if (row["GEO: Sprachgebiet und Kanton"].startswith("8100:")
                        and row["UNIT: Masseinheit"].startswith("COUNT") and row["OBS_VALUE"]
                        and row["TIME_PERIOD: Jahr"][:4] in YEARS):
                    yield row["NAME: Vorname"].split(": ", 1)[1], sex, int(float(row["OBS_VALUE"]))


def xlsx_rows(path, sheet_name):
    """Yield {column letter: value} for every row of a worksheet."""
    with zipfile.ZipFile(path) as archive:
        def xml(name):
            return ElementTree.fromstring(archive.read(name))

        strings = ["".join(t.text or "" for t in item.iter(f"{XLSX}t"))
                   for item in xml("xl/sharedStrings.xml")]
        targets = {r.get("Id"): r.get("Target") for r in xml("xl/_rels/workbook.xml.rels")}
        sheet = next(s for s in xml("xl/workbook.xml").iter(f"{XLSX}sheet") if s.get("name") == sheet_name)
        target = targets[sheet.get(RELATIONSHIP)].lstrip("/")
        for row in xml(target if target.startswith("xl/") else f"xl/{target}").iter(f"{XLSX}row"):
            values = {}
            for cell in row.iter(f"{XLSX}c"):
                value = cell.findtext(f"{XLSX}v")
                if cell.get("t") == "inlineStr":
                    value = "".join(t.text or "" for t in cell.iter(f"{XLSX}t"))
                elif value is not None and cell.get("t") == "s":
                    value = strings[int(value)]
                values[cell.get("r").rstrip("0123456789")] = value
            yield values


def england(directory):
    for kind, sex in (("girls", "F"), ("boys", "M")):
        for year in YEARS:
            latest = year == YEARS[-1]
            filename = f"uk_{kind}{'' if latest else '_' + year}.xlsx"
            remote = f"{year}{kind}babynames.xlsx" if latest else f"{kind}names{year}.xlsx"
            path = cached(directory, filename, ONS.format(kind=kind, year=year, file=remote))
            for row in xlsx_rows(path, "Table_6"):
                count = row.get("C")
                if row.get("B") and count and count.isdigit():
                    yield row["B"], sex, int(count)


def france(directory):
    path = cached(directory, "fr.zip",
                  "https://www.insee.fr/fr/statistiques/fichier/8595130/prenoms-2025-nat_csv.zip")
    with zipfile.ZipFile(path) as archive, archive.open(archive.namelist()[0]) as file:
        for row in csv.DictReader(io.TextIOWrapper(file, "utf-8-sig"), delimiter=";"):
            # Names starting with "_" collect the rare names.
            if row["periode"] in YEARS and not row["prenom"].startswith("_"):
                yield row["prenom"].title(), "M" if row["sexe"] == "1" else "F", int(row["valeur"])


SOURCES = {"Germany": berlin, "Austria": austria, "Swiss": switzerland,
           "Great Britain": england, "France": france}


def is_name(name):
    return len(name) >= 2 and all(part.isalpha() for part in re.split(r"[-'’]", unicodedata.normalize("NFC", name)))


def is_listed(name, listed):
    if fold(name) in listed or fold(name.replace("-", "+")) in listed:
        return True
    return "-" in name and all(fold(part) in listed for part in name.split("-"))


def gender(counts):
    female = counts["F"] / (counts["F"] + counts["M"])
    if female >= 0.95:
        return "F"
    if female <= 0.05:
        return "M"
    if female >= 0.75:
        return "?F"
    if female <= 0.25:
        return "?M"
    return "?"


def frequency(count, births):
    """The app's logarithmic scale: 1 starts at 1/256 %, every further step doubles."""
    return min(13, max(1, math.floor(math.log2(count / births * 100 * 256)) + 1))


def select_names(data, listed):
    """data: {country: [(name, sex, count)]} -> {name: {country: (gender, frequency, counts)}}."""
    births = {}
    groups = collections.defaultdict(lambda: collections.defaultdict(collections.Counter))
    spellings = collections.defaultdict(collections.Counter)
    for country, rows in data.items():
        births[country] = 0
        for name, sex, count in rows:
            births[country] += count
            name = unicodedata.normalize("NFC", name.strip())
            if is_name(name) and not is_listed(name, listed):
                groups[fold(name)][country][sex] += count
                spellings[fold(name)][name] += count

    selected = {}
    for key, countries in groups.items():
        if max(sum(counts.values()) for counts in countries.values()) < THRESHOLD:
            continue
        name = min(spellings[key], key=lambda s: (-spellings[key][s], s))
        selected[name] = {
            country: (gender(counts), frequency(sum(counts.values()), births[country]), counts)
            for country, counts in countries.items()
            if sum(counts.values()) >= COUNTRY_MINIMUM
        }
    return selected


def stated_languages(text):
    """The `from=` languages of given-name definitions in the English, German and French sections."""
    languages = []
    for language in ("English", "German", "French"):
        for _, body in wiktionary.given_name_entries(wiktionary.language_section(text, language)):
            _, _, named = wiktionary.split_template(body)
            for key, value in named.items():
                if re.fullmatch(r"from\d*", key):
                    for part in value.split("<")[0].split(","):
                        part = part.strip()
                        if part and part not in languages:
                            languages.append(part)
    return languages


def fetch_origins(names, directory):
    cache = directory / "wiktionary_pages.json"
    if cache.exists():
        pages = json.loads(cache.read_text(encoding="utf-8"))
    else:
        pages = wiktionary.download_pages(sorted(names))
        cache.write_text(json.dumps(pages, ensure_ascii=False), encoding="utf-8")
    result = []
    for name in sorted(pages):
        revision, text = pages[name]
        languages = stated_languages(text)
        if languages:
            result.append({"name": name, "from": languages,
                           "source": wiktionary.source_url(name, revision)})
    return result


def read_classification(text):
    """Lines of `<origin>[,<origin>]: name name ...` -> {name: [origin]}."""
    known = set(LANGUAGE_ORIGINS.values()) | {"Unknown"}
    result = {}
    for line in text.splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        origins, names = line.split(":", 1)
        origins = origins.split(",")
        if not known.issuperset(origins):
            raise ValueError(f"Unknown origin in {origins}")
        for name in names.split():
            if result.setdefault(name, origins) != origins:
                raise ValueError(f"{name} is classified twice")
    return result


def supplement_lines(selected, origins, classification):
    lines = []
    for name in sorted(selected):
        countries = selected[name]
        overall = collections.Counter()
        for _, _, counts in countries.values():
            overall.update(counts)
        stated = [LANGUAGE_ORIGINS[language] for language in origins.get(name, {}).get("from", [])
                  if language in LANGUAGE_ORIGINS]
        foreign = classification.get(name, [])
        if not foreign and stated and NON_LOCAL.issuperset(stated):
            foreign = stated

        if foreign:
            # Being born in a country does not make a foreign name one of that country.
            extra = [origin for origin in stated if origin not in SOURCES]
            names = [origin for origin in dict.fromkeys(foreign + extra) if origin != "Unknown"]
            entries = [f"{origin}:{gender(overall)}" for origin in names or ["Unknown"]]
        else:
            entries = [f"{country}:{code}:{level}" for country, (code, level, _) in countries.items()]
            entries += [f"{origin}:{gender(overall)}" for origin in dict.fromkeys(stated)
                        if origin not in countries]
        lines.append(f"{name};{','.join(entries)};")
    return lines


HEADER = f"""{MARKER}
# Names missing from babynames_original.csv that were given to newborns. Generated by
# tools/generate_birth_names.py; do not edit.
# Germany: Haeufige Vornamen Berlin 2021-2023 (Berlin only). BerlinOnline GmbH, based on data of
#   the Berliner LABO, CC BY 3.0 DE, https://github.com/berlin/haeufige-vornamen-berlin
# Austria: Vornamen der Neugeborenen 2023-2025, Statistik Austria, CC BY 4.0
# Swiss: Vornamen der Neugeborenen 2023-2025, Bundesamt fuer Statistik (BFS)
# Great Britain: Baby names in England and Wales 2023-2025, ONS, Open Government Licence v3.0
# France: Fichier des prenoms 2023-2025, Insee, Licence Ouverte 2.0
# Languages of origin: English Wiktionary contributors, CC BY-SA 4.0
# Foreign names have only their origin, mostly judged by AI (tools/birth_name_classification.txt)
"""


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("data", type=pathlib.Path, help="download directory for the source files")
    parser.add_argument("--refresh-origins", action="store_true", help="query Wiktionary again")
    args = parser.parse_args()
    args.data.mkdir(parents=True, exist_ok=True)

    listed = {
        fold(line.split(";")[0])
        for line in (ASSETS / "babynames_original.csv").read_text(encoding="utf-8").splitlines()
        if not line.startswith("#")
    }
    selected = select_names({c: list(load(args.data)) for c, load in SOURCES.items()}, listed)
    if args.refresh_origins or not ORIGINS.exists():
        wiktionary.write_json(ORIGINS, fetch_origins(selected, args.data))
    origins = {item["name"]: item for item in wiktionary.read_json(ORIGINS)}
    classification = read_classification(CLASSIFICATION.read_text(encoding="utf-8"))
    stale = sorted(set(classification) - set(selected))
    if stale:
        print(f"{len(stale)} classified names are not in the supplement:", " ".join(stale))
    print(f"{len(set(classification) & set(selected))} names classified as foreign")
    lines = supplement_lines(selected, origins, classification)
    SUPPLEMENT.write_bytes((HEADER + "\n".join(lines) + "\n").encode("utf-8"))

    unmapped = collections.Counter(
        language for item in origins.values() for language in item["from"] if language not in LANGUAGE_ORIGINS
    )
    print(f"{len(lines)} names, {sum(name in origins for name in selected)} with a stated language")
    print("ignored from= values:", unmapped.most_common(30))


if __name__ == "__main__":
    main()
