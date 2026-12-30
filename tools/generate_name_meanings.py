#!/usr/bin/env python3

import csv
import io
import json
import pathlib
import re
import urllib.request
import zipfile


ROOT = pathlib.Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app" / "src" / "main" / "assets"
NAME_DB_COMMIT = "6ee263a5d561ec8e585f85e44a9e6ae409c2ab56"
ONOMAVERSE_RELEASE = "v2026.10"


def download(url):
    request = urllib.request.Request(url, headers={"User-Agent": "BabyName-DataImport"})
    with urllib.request.urlopen(request, timeout=60) as response:
        return response.read()


def normalize(name):
    return name.strip().lower()


def parse_name_record(data):
    # The pinned upstream snapshot includes trailing commas and literal newlines in strings.
    text = data.decode("utf-8")
    try:
        return json.loads(text)
    except json.JSONDecodeError:
        repaired = []
        in_string = False
        escaped = False
        index = 0
        while index < len(text):
            char = text[index]
            if in_string:
                repaired.append(char)
                if escaped:
                    escaped = False
                elif char == "\\":
                    escaped = True
                elif char == '"':
                    in_string = False
                index += 1
                continue
            if char == '"':
                in_string = True
            elif char == ",":
                lookahead = index + 1
                while lookahead < len(text) and text[lookahead].isspace():
                    lookahead += 1
                if lookahead < len(text) and text[lookahead] in "}]":
                    index += 1
                    continue
            repaired.append(char)
            index += 1
        return json.loads("".join(repaired), strict=False)


def build_variant_mappings(records, edges):
    canonical_names = {record["name"] for record in records}
    aliases = {alias for record in records for alias in record["aliases"]}
    candidates = {}
    for edge in edges:
        if (
            edge["type"] != "forename"
            or edge["relation"] != "variant"
            or not edge["name_id"].endswith("-fn")
            or not edge["related_id"].endswith("-fn")
        ):
            continue
        left = normalize(edge["name"])
        right = normalize(edge["related_name"])
        for source_name, related_name in ((left, right), (right, left)):
            if related_name in canonical_names:
                candidates.setdefault(source_name, set()).add(related_name)

    return [
        {"name": name, "variantOf": next(iter(targets))}
        for name, targets in sorted(candidates.items())
        if name not in canonical_names and name not in aliases and len(targets) == 1
    ]


def redirect_variants(variants, redirects):
    """Point variants of a gender-specific record at a neutral one, e.g. Andrej at Andreas."""
    return [
        {**item, "variantOf": redirects.get(item["variantOf"], item["variantOf"])}
        for item in variants
        if item["name"] != redirects.get(item["variantOf"])
    ]


def correct_links(records, variants, corrections):
    """Drop links between unrelated names, from both aliases and variants, and repoint others."""
    redirect = corrections["redirect"]
    unwanted = set(corrections["remove"])
    for record in records:
        record["aliases"] = [
            alias for alias in record["aliases"] if alias not in unwanted and alias not in redirect
        ]
    return [
        {**item, "variantOf": redirect.get(item["name"], item["variantOf"])}
        for item in variants
        if item["name"] not in unwanted
    ]


def apply_corrections(records, corrections):
    """Replace, remove or trim upstream records that are wrong."""
    by_name = {record["name"]: record for record in records}
    for item in corrections:
        record = by_name.get(item["name"])
        if record is None:
            raise ValueError(f"Correction for unknown name: {item['name']}")
        if "remove" in item:
            del by_name[item["name"]]
            continue
        if "meaning" in item:
            if not item.get("source", "").startswith("https://"):
                raise ValueError(f"Correction without source: {item['name']}")
            record["meaning"] = item["meaning"]
            record["source"] = item["source"]
        dropped = set(item.get("dropAliases", []))
        record["aliases"] = [alias for alias in record["aliases"] if alias not in dropped]
    records[:] = [record for record in records if record["name"] in by_name]


def add_curated_records(records, curated):
    existing_names = {normalize(record["name"]) for record in records}
    for item in curated:
        name = normalize(item["name"])
        meaning = item["meaning"].strip()
        source = item["source"].strip()
        if not name or not meaning or not source.startswith("https://"):
            raise ValueError(f"Invalid curated meaning: {item!r}")
        if name in existing_names:
            raise ValueError(f"Curated name conflicts with another meaning: {name}")
        record = {"name": name, "meaning": meaning, "aliases": [], "source": source}
        if "baseSource" in item:
            record["baseSource"] = item["baseSource"]
        records.append(record)
        existing_names.add(name)
    records.sort(key=lambda record: record["name"])


# A "Base: " label that starts the next link of a composed meaning.
CHAIN_LABEL = re.compile(r"(?<=[.!?”\"’] )([^\W\d_][\w'’-]*): ")
# Links that gloss the name or hedge the relation say more than "X is a form of Y".
INFORMATIVE_LINK = re.compile(
    r"[\"“”‘]|\b(meaning|means|from|probably|possibly|possible|perhaps|may|might|unclear|uncertain)\b",
    re.I,
)


def shorten_chains(records):
    """Skip middle links such as "Miriam: A variant of Mirjam." between a name and its root."""
    for record in records:
        if "baseSource" not in record:
            continue
        meaning = record["meaning"]
        links = list(CHAIN_LABEL.finditer(meaning))
        if len(links) < 2:
            continue
        own = meaning[:links[0].start()]
        parts = [meaning[a.start():b.start()] for a, b in zip(links, links[1:])]
        kept = [part for part in parts if INFORMATIVE_LINK.search(part)]
        if len(kept) == len(parts):
            continue
        root = meaning[links[-1].start():]
        before = own + "".join(kept)
        if not re.search(rf"\b{re.escape(links[-1][1])}\b", before):
            root = f"Root name {root}"
        record["meaning"] = before + root


def add_imported_records(records, imported):
    """Add automatically imported records without overriding reviewed ones."""
    existing_names = {normalize(record["name"]) for record in records}
    add_curated_records(
        records, [item for item in imported if normalize(item["name"]) not in existing_names]
    )


def main():
    archive_url = f"https://github.com/bluzi/name-db/archive/{NAME_DB_COMMIT}.zip"
    with zipfile.ZipFile(io.BytesIO(download(archive_url))) as archive:
        collection_paths = sorted(
            path
            for path in archive.namelist()
            if len(path.split("/")) == 3
            and path.split("/")[1] == "collection"
            and path.endswith(".json")
        )
        records = []
        records_by_name = {}
        for path in collection_paths:
            source = parse_name_record(archive.read(path))
            name = normalize(source["name"])
            meaning = (source.get("meaning") or "").strip()
            if not name or not meaning:
                continue
            if name in records_by_name:
                raise ValueError(f"Duplicate canonical name: {name}")
            aliases = sorted(
                {
                    normalize(alias)
                    for alias in (source.get("aliases") or [])
                    if isinstance(alias, str) and normalize(alias) and normalize(alias) != name
                }
            )
            record = {
                "name": name,
                "meaning": meaning,
                "aliases": aliases,
                "source": f"https://github.com/bluzi/name-db/blob/{NAME_DB_COMMIT}/{path.split('/', 1)[1]}",
            }
            records.append(record)
            records_by_name[name] = record

    corrections = json.loads((ROOT / "tools" / "bluzi_corrections.json").read_text(encoding="utf-8"))
    apply_corrections(records, corrections)

    graph_url = (
        "https://github.com/onomaverse/datasets/releases/download/"
        f"{ONOMAVERSE_RELEASE}/name-equivalence.csv"
    )
    graph = csv.DictReader(io.StringIO(download(graph_url).decode("utf-8")))
    variants = redirect_variants(build_variant_mappings(records, graph), {"andrea": "andreas"})
    links = json.loads((ROOT / "tools" / "variant_corrections.json").read_text(encoding="utf-8"))
    variants = correct_links(records, variants, links)

    curated = json.loads((ROOT / "tools" / "curated_name_meanings.json").read_text(encoding="utf-8"))
    add_curated_records(records, curated)
    for imported_file in ("wiktionary_name_meanings.json", "wikipedia_name_meanings.json"):
        add_imported_records(
            records, json.loads((ROOT / "tools" / imported_file).read_text(encoding="utf-8"))
        )
    shorten_chains(records)

    license_text = download(
        f"https://raw.githubusercontent.com/bluzi/name-db/{NAME_DB_COMMIT}/LICENSE"
    ).decode("utf-8")
    if "MIT License" not in license_text or "Copyright (c) 2017 Eliran Pe'er" not in license_text:
        raise ValueError("The pinned name-db license did not match the expected MIT license.")

    source_notice = f"""Name data sources

The bundled name database (babynames_original.csv) is Copyright 2007-2008 Jörg MICHAEL (GFDL-1.2-or-later, https://www.heise.de/ct/ftp/07/17/182/). Additional names in it, mostly ancient and mythological ones, come from http://www.lexique.org/public/prenoms.php (link defunct), based on data produced by Mike Campbell and Boris New (GFDL-1.2-or-later). License text: https://www.gnu.org/licenses/old-licenses/fdl-1.2.html

Name meanings and aliases are from bluzi/name-db, pinned to commit {NAME_DB_COMMIT} (MIT License). The upstream repository's full license and copyright notice are included in NAME_DB_LICENSE.txt. Source: https://github.com/bluzi/name-db

Variant relationships are derived from the Onomaverse Name Equivalence Graph, release {ONOMAVERSE_RELEASE} (CC BY 4.0). Required attribution: Names data from Onomaverse (https://onomaverse.com/datasets), licensed CC BY 4.0. Source: https://github.com/onomaverse/datasets

Selected name etymologies are adapted from English Wiktionary contributors, CC BY-SA 4.0: https://creativecommons.org/licenses/by-sa/4.0/. Their individual source pages and contributor histories are linked in name_meanings.json. Text has been condensed and adapted; the editable curated data is in tools/curated_name_meanings.json. Entries in tools/wiktionary_name_meanings.json were extracted automatically by tools/import_wiktionary_meanings.py and have only been spot-checked.

Further name etymologies are adapted from German and English Wikipedia contributors, CC BY-SA 4.0. Each entry's source in name_meanings.json links the article revision, whose history lists its authors. The text was condensed (and, from German, translated into English) with AI assistance; entries are only spot-checked. tools/wikipedia_name_meanings.json records the sentence each entry is based on.

Some bluzi/name-db entries were wrong. tools/bluzi_corrections.json removes them or replaces them with AI-assisted summaries of German Wikipedia or English Wiktionary (CC BY-SA 4.0), linked per entry. Other bluzi/name-db meanings cite no sources.

Names missing from the Jörg MICHAEL database (babynames_supplement.csv) come from official birth statistics, filtered to names given at least 20 times in one country over three years and converted to the app's frequency scale:
- Germany (Berlin only), 2021-2023: BerlinOnline GmbH, based on data of the Berliner Landesamt für Bürger- und Ordnungsangelegenheiten (LABO), CC BY 3.0 DE (https://creativecommons.org/licenses/by/3.0/de/), https://github.com/berlin/haeufige-vornamen-berlin
- Austria, 2023-2025: Statistik Austria, CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/), https://data.statistik.gv.at
- Switzerland, 2023-2025: Bundesamt für Statistik (BFS), https://www.bfs.admin.ch
- England and Wales, 2023-2025: Office for National Statistics, contains public sector information licensed under the Open Government Licence v3.0 (https://www.nationalarchives.gov.uk/doc/open-government-licence/version/3/), https://www.ons.gov.uk
- France, 2023-2025: Insee, Fichier des prénoms, Licence Ouverte 2.0 (https://www.etalab.gouv.fr/licence-ouverte-open-licence/), https://www.insee.fr
Their languages of origin come from English Wiktionary contributors (CC BY-SA 4.0; pages linked in tools/birth_name_origins.json). Which of these names are of foreign origin, and from where, was mostly judged by AI without a source (tools/birth_name_classification.txt) and may contain errors.

Only forename-to-forename edges labeled "variant" are used. A variant match is displayed as the linked name's meaning, not asserted as the meaning of the requested spelling. Similar and cultural-equivalent edges are excluded.
"""
    ASSETS.mkdir(parents=True, exist_ok=True)
    (ASSETS / "name_meanings.json").write_text(
        json.dumps(records, ensure_ascii=False, separators=(",", ":")) + "\n",
        encoding="utf-8",
    )
    (ASSETS / "name_meaning_variants.json").write_text(
        json.dumps(variants, ensure_ascii=False, separators=(",", ":")) + "\n",
        encoding="utf-8",
    )
    (ASSETS / "NAME_DB_LICENSE.txt").write_text(license_text, encoding="utf-8")
    (ASSETS / "NAME_DATA_SOURCES.txt").write_text(source_notice, encoding="utf-8")
    print(f"Wrote {len(records)} meaning records and {len(variants)} unique variant mappings.")


if __name__ == "__main__":
    main()
