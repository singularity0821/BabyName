#!/usr/bin/env python3
"""Add name meanings condensed from German or English Wikipedia name articles.

`fetch DIR` writes batches of article excerpts for names that still lack a meaning.
An editor (person or AI) answers each batch with `entries_*.json` in the same folder,
and `merge DIR` publishes the entries whose quote really is in the article.
"""

import argparse
import json
import pathlib
import random
import re
import time
import urllib.error
import urllib.parse
import urllib.request

from import_wiktionary_meanings import (
    ASSETS, DATABASES, ROOT, USER_AGENT, covered_names, names_for_countries, read_json,
    write_json,
)


PUBLISHED = ROOT / "tools" / "wikipedia_name_meanings.json"
WIKIS = {
    "de": {
        "review": ROOT / "tools" / "wikipedia_review.json",
        "suffixes": ("", " (Vorname)", " (Name)"),
        "name_article": re.compile(r"\[\[Kategorie:[^\]]*(Vorname|Personenname)"),
        "origin_heading": re.compile(
            r"^==+[^=\n]*(?:Herkunft|Bedeutung|Etymologie)[^\n]*\n", re.M
        ),
    },
    "en": {
        "review": ROOT / "tools" / "wikipedia_en_review.json",
        "suffixes": ("", " (given name)", " (name)"),
        "name_article": re.compile(
            r"\[\[Category:[^\]|]*(given names|nicknames)|\{\{(infobox )?given name\s*[|}\n]", re.I
        ),
        "origin_heading": re.compile(
            r"^==+[^=\n]*(?:Etymology|Origin|Meaning|History)[^\n]*\n", re.M | re.I
        ),
    },
}


def api_results(parameters, language="de"):
    """Yield every page of an API query, one request per second at most.

    Follows Wikimedia's etiquette: `maxlag` backs off while their servers are busy,
    and a throttled request waits as long as `Retry-After` asks.
    """
    parameters = {
        "action": "query", "format": "json", "formatversion": "2", "maxlag": "5", **parameters,
    }
    more = {}
    while True:
        url = (
            f"https://{language}.wikipedia.org/w/api.php?"
            f"{urllib.parse.urlencode({**parameters, **more})}"
        )
        for attempt in range(5):
            headers = None
            try:
                with urllib.request.urlopen(
                    urllib.request.Request(url, headers={"User-Agent": USER_AGENT}), timeout=60
                ) as response:
                    result, headers = json.load(response), response.headers
                if result.get("error", {}).get("code") != "maxlag":
                    break
                failure = RuntimeError(result["error"]["info"])
            except (urllib.error.URLError, TimeoutError) as error:
                if getattr(error, "code", None) not in (None, 429, 503):
                    raise
                failure, headers = error, getattr(error, "headers", None)
            if attempt == 4:
                raise failure
            time.sleep(int(headers and headers.get("Retry-After") or 10 * (attempt + 1)))
        if "error" in result:
            raise ValueError(f"Wikipedia API error: {result['error']}")
        yield result
        more = result.get("continue")
        time.sleep(1)
        if not more:
            return


def first_name_titles():
    """Lowercase names that have an article in one of the first-name categories."""
    titles = set()
    for category in ("Kategorie:Männlicher Vorname", "Kategorie:Weiblicher Vorname"):
        for result in api_results({
            "list": "categorymembers", "cmtitle": category,
            "cmlimit": "500", "cmnamespace": "0",
        }):
            titles.update(
                re.sub(r" \(.*\)$", "", member["title"]).lower()
                for member in result["query"]["categorymembers"]
            )
    return titles


def query(titles, language="de"):
    pages, moves = {}, {}
    for result in api_results({
        "redirects": "1", "prop": "revisions", "rvprop": "content|ids", "rvslots": "main",
        "titles": "|".join(titles),
    }, language):
        for kind in ("normalized", "redirects"):
            moves.update({move["from"]: move["to"] for move in result["query"].get(kind, [])})
        for page in result["query"]["pages"]:
            if page.get("revisions"):
                revision = page["revisions"][0]
                pages[page["title"]] = (revision["revid"], revision["slots"]["main"]["content"])
    return pages, moves


def find_articles(names, fetch=query, language="de"):
    """Return {name: page} for names that have a Wikipedia name article."""
    wiki = WIKIS[language]
    found = {}
    for suffix in wiki["suffixes"]:
        todo = [name for name in names if name not in found]
        for start in range(0, len(todo), 20):
            batch = todo[start:start + 20]
            titles = [name[:1].upper() + name[1:] + suffix for name in batch]
            pages, moves = fetch(titles) if language == "de" else fetch(titles, language)
            for name, title in zip(batch, titles):
                seen = set()
                while title in moves and title not in seen:
                    seen.add(title)
                    title = moves[title]
                if title in pages and wiki["name_article"].search(pages[title][1]):
                    revision, text = pages[title]
                    found[name] = {
                        "title": title, "revision": revision, "text": text, "language": language,
                    }
    return found


def strip_notes(text):
    return re.sub(r"<ref[^>]*/>|<ref.*?</ref>|<!--.*?-->", "", text, flags=re.S)


def strip_boxes(text):
    """Remove infoboxes and other templates that start on their own line."""
    return re.sub(r"^\{\{(?:[^{}]|\{\{(?:[^{}]|\{\{[^{}]*\}\})*\}\})*\}\}\s*", "", text, flags=re.M)


def excerpt(text, limit=1200, language="de"):
    """The introduction plus any origin or meaning sections."""
    text = strip_notes(text)
    intro = re.split(r"^==", text, maxsplit=1, flags=re.M)[0]
    # German introductions end with the definition, English ones start with it.
    parts = [intro[-500:] if language == "de" else strip_boxes(intro).strip()[:700]]
    parts += origin_sections(text, WIKIS[language]["origin_heading"])
    return "\n".join(part.strip() for part in parts)[:limit]


def origin_sections(text, origin_heading):
    """Each origin section including its subsections, except those about the surname."""
    sections, end = [], 0
    for heading in origin_heading.finditer(text):
        if heading.start() < end:
            continue
        level = len(heading[0]) - len(heading[0].lstrip("="))
        next_section = re.compile(rf"^={{2,{level}}}[^=]", re.M).search(text, heading.end())
        end = next_section.start() if next_section else len(text)
        parts = re.split(r"^(?===)", text[heading.end():end], flags=re.M)
        sections.append("".join(
            part for part in parts
            if not re.match(r"=+[^=\n]*(Familienname|Nachname|surname|family name)", part, re.I)
        ))
    return sections


def source_url(page):
    title = urllib.parse.quote(page["title"].replace(" ", "_"), safe="()")
    host = f"{page.get('language', 'de')}.wikipedia.org"
    return f"https://{host}/w/index.php?title={title}&oldid={page['revision']}"


def merge_entries(entries, pages, known):
    """Split editor answers into publishable records and items needing review.

    `known` maps lowercase names to records that "formOf" entries may build on.
    """
    records, review, linked = [], [], []

    def reject(name, reason):
        page = pages.get(name)
        item = {"name": name.lower(), "reason": reason}
        if page:
            item["source"] = source_url(page)
        review.append(item)

    for entry in entries:
        name = entry["name"]
        page = pages.get(name)
        if "skip" in entry:
            reject(name, entry["skip"])
        elif not page:
            reject(name, "no fetched article")
        elif len(entry.get("quote", "")) < 8 or not any(
            entry["quote"] in text for text in (page["text"], strip_notes(page["text"]))
        ):
            reject(name, "quote not found in article")
        elif not entry.get("meaning", "").strip():
            reject(name, "empty meaning")
        elif "excerpt" in entry["meaning"].lower():
            reject(name, "meaning talks about the excerpt instead of the name")
        else:
            record = {
                "name": name.lower(), "meaning": entry["meaning"].strip(),
                "quote": entry["quote"], "source": source_url(page),
            }
            # Only there for "formOf" entries to build on; the name already has a record.
            if entry.get("baseOnly"):
                record["baseOnly"] = True
            if entry.get("formOf"):
                # Editors sometimes copy wiki link markup such as "Adam]]|Adam".
                parts = [p.strip(" []") for p in entry["formOf"].split("|") if p.strip(" []")]
                linked.append((record, parts[-1].lower() if parts else entry["formOf"]))
            else:
                records.append(record)

    known = {**known, **{record["name"]: record for record in records}}
    while linked:
        ready = [(record, base) for record, base in linked if base in known]
        if not ready:
            break
        for record, base in ready:
            text = record["meaning"]
            if not text.endswith((".”", "!”", "?”")):
                text = f"{text.rstrip('.')}."
            record["meaning"] = f"{text} {base.title()}: {known[base]['meaning']}"
            record["baseSource"] = known[base]["source"]
            records.append(record)
            known[record["name"]] = record
            linked.remove((record, base))
    for record, base in linked:
        reject(record["name"], f"base name without meaning: {base}")
    return [record for record in records if not record.get("baseOnly")], review


def merge_published(existing, records, names, language):
    """Replace this wiki's records for the answered names, keeping other wikis' records."""
    new = {record["name"]: record for record in records}
    host = f"://{language}.wikipedia.org/"
    kept = [
        item for item in existing
        if item["name"] not in new and (item["name"] not in names or host not in item["source"])
    ]
    return kept + list(new.values())


def lookup_table(records, variants):
    """Mirror the app's lookup: direct records, then unique aliases, then unique variants."""
    direct = {record["name"]: record for record in records}
    aliases, linked = {}, {}
    for record in records:
        for alias in record.get("aliases", []):
            aliases.setdefault(alias, set()).add(record["name"])
    for variant in variants:
        if variant["variantOf"] in direct:
            linked.setdefault(variant["name"], set()).add(variant["variantOf"])
    table = {}
    for group in (linked, aliases):
        table.update({name: direct[next(iter(t))] for name, t in group.items() if len(t) == 1})
        for name, targets in group.items():
            if len(targets) > 1:
                table.pop(name, None)
    return {**table, **direct}


def current_meanings():
    records = read_json(ASSETS / "name_meanings.json")
    variants = read_json(ASSETS / "name_meaning_variants.json")
    # bluzi/name-db meanings cite nothing and some are wrong, so never copy them into new entries.
    known = {
        name: record for name, record in lookup_table(records, variants).items()
        if "bluzi/name-db" not in record.get("source", "")
    }
    return records, known


def fetch_command(directory, countries, batch_size, language, limit, databases=DATABASES):
    records, _ = current_meanings()
    covered = covered_names(records, read_json(ASSETS / "name_meaning_variants.json"))
    reviewed = {item["name"] for item in read_json(WIKIS[language]["review"])}
    names = names_for_countries(databases, countries)
    targets = [n for n in names if n.lower() not in covered | reviewed]
    if "all" in countries and language == "de":
        # Looking up every title would take hours, so narrow by category first.
        titled = first_name_titles()
        targets = [n for n in targets if n.lower() in titled]
    if limit:
        # A random trial: look names up until enough of them have an article.
        random.Random(0).shuffle(targets)
        pages, checked = {}, 0
        while len(pages) < limit and checked < len(targets):
            pages.update(find_articles(targets[checked:checked + 100], language=language))
            checked += 100
        pages = dict(list(pages.items())[:limit])
        targets = targets[:checked]
    else:
        pages = find_articles(targets, language=language)
    directory.mkdir(parents=True, exist_ok=True)
    write = lambda name, data: (directory / name).write_text(
        json.dumps(data, ensure_ascii=False, indent=1), encoding="utf-8"
    )
    write("pages.json", pages)
    ordered = sorted(pages)
    for index, start in enumerate(range(0, len(ordered), batch_size), 1):
        write(f"batch_{index:02}.json", [
            {
                "name": n, "title": pages[n]["title"],
                "text": excerpt(pages[n]["text"], language=language),
            }
            for n in ordered[start:start + batch_size]
        ])
    print(f"{len(targets)} names without a meaning, {len(pages)} with an article.")


def merge_command(directory):
    pages = json.loads((directory / "pages.json").read_text(encoding="utf-8"))
    entries = [
        entry
        for path in sorted(directory.glob("entries_*.json"))
        for entry in json.loads(path.read_text(encoding="utf-8-sig"))
    ]
    _, known = current_meanings()
    records, review = merge_entries(entries, pages, known)
    names = {entry["name"].lower() for entry in entries}
    language = next(iter(pages.values()), {}).get("language", "de")
    write_json(PUBLISHED, merge_published(read_json(PUBLISHED), records, names, language))
    path = WIKIS[language]["review"]
    kept = [item for item in read_json(path) if item["name"] not in names]
    write_json(path, kept + list({item["name"]: item for item in review}.values()))
    missing = sorted(set(pages) - {entry["name"] for entry in entries})
    print(f"Published {len(records)}, queued {len(review)} for review, "
          f"{len(missing)} unanswered: {missing[:20]}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=("fetch", "merge"))
    parser.add_argument("directory", type=pathlib.Path)
    parser.add_argument("--countries", default="Germany,Austria,Swiss")
    parser.add_argument("--batch-size", type=int, default=120)
    parser.add_argument("--language", choices=sorted(WIKIS), default="de")
    parser.add_argument("--limit", type=int, help="stop after this many random names with articles")
    parser.add_argument("--databases", nargs="+", type=pathlib.Path, default=DATABASES,
                        help="name databases to take the names from")
    args = parser.parse_args()
    if args.command == "fetch":
        fetch_command(
            args.directory, set(args.countries.split(",")), args.batch_size,
            args.language, args.limit, args.databases,
        )
    else:
        merge_command(args.directory)


if __name__ == "__main__":
    main()
