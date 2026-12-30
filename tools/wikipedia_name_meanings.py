#!/usr/bin/env python3
"""Add name meanings condensed from German Wikipedia name articles.

`fetch DIR` writes batches of article excerpts for names that still lack a meaning.
An editor (person or AI) answers each batch with `entries_*.json` in the same folder,
and `merge DIR` publishes the entries whose German quote really is in the article.
"""

import argparse
import json
import pathlib
import re
import time
import urllib.error
import urllib.parse
import urllib.request

from import_wiktionary_meanings import (
    ASSETS, ROOT, USER_AGENT, covered_names, names_for_countries, read_json, write_json,
)


PUBLISHED = ROOT / "tools" / "wikipedia_name_meanings.json"
REVIEW = ROOT / "tools" / "wikipedia_review.json"
API = "https://de.wikipedia.org/w/api.php"
SUFFIXES = ("", " (Vorname)", " (Name)")
NAME_CATEGORY = re.compile(r"\[\[Kategorie:[^\]]*(Vorname|Personenname)")
ORIGIN_HEADING = re.compile(r"^==+[^=\n]*(?:Herkunft|Bedeutung|Etymologie)[^\n]*\n", re.M)


def api_results(parameters):
    """Yield every page of an API query, one request per second at most.

    Follows Wikimedia's etiquette: `maxlag` backs off while their servers are busy,
    and a throttled request waits as long as `Retry-After` asks.
    """
    parameters = {
        "action": "query", "format": "json", "formatversion": "2", "maxlag": "5", **parameters,
    }
    more = {}
    while True:
        url = f"{API}?{urllib.parse.urlencode({**parameters, **more})}"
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


def query(titles):
    pages, moves = {}, {}
    for result in api_results({
        "redirects": "1", "prop": "revisions", "rvprop": "content|ids", "rvslots": "main",
        "titles": "|".join(titles),
    }):
        for kind in ("normalized", "redirects"):
            moves.update({move["from"]: move["to"] for move in result["query"].get(kind, [])})
        for page in result["query"]["pages"]:
            if page.get("revisions"):
                revision = page["revisions"][0]
                pages[page["title"]] = (revision["revid"], revision["slots"]["main"]["content"])
    return pages, moves


def find_articles(names, fetch=query):
    """Return {name: page} for names that have a German Wikipedia name article."""
    found = {}
    for suffix in SUFFIXES:
        todo = [name for name in names if name not in found]
        for start in range(0, len(todo), 20):
            batch = todo[start:start + 20]
            titles = [name[:1].upper() + name[1:] + suffix for name in batch]
            pages, moves = fetch(titles)
            for name, title in zip(batch, titles):
                seen = set()
                while title in moves and title not in seen:
                    seen.add(title)
                    title = moves[title]
                if title in pages and NAME_CATEGORY.search(pages[title][1]):
                    revision, text = pages[title]
                    found[name] = {"title": title, "revision": revision, "text": text}
    return found


def strip_notes(text):
    return re.sub(r"<ref[^>]*/>|<ref.*?</ref>|<!--.*?-->", "", text, flags=re.S)


def excerpt(text, limit=1200):
    """The introduction plus any origin or meaning sections."""
    text = strip_notes(text)
    parts = [re.split(r"^==", text, maxsplit=1, flags=re.M)[0][-500:]]
    parts += [
        re.split(r"^==", section, maxsplit=1, flags=re.M)[0]
        for section in ORIGIN_HEADING.split(text)[1:]
    ]
    return "\n".join(part.strip() for part in parts)[:limit]


def source_url(page):
    title = urllib.parse.quote(page["title"].replace(" ", "_"), safe="()")
    return f"https://de.wikipedia.org/w/index.php?title={title}&oldid={page['revision']}"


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
        else:
            record = {
                "name": name.lower(), "meaning": entry["meaning"].strip(),
                "quote": entry["quote"], "source": source_url(page),
            }
            # Only there for "formOf" entries to build on; the name already has a record.
            if entry.get("baseOnly"):
                record["baseOnly"] = True
            if entry.get("formOf"):
                linked.append((record, entry["formOf"].lower()))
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


def fetch_command(directory, countries, batch_size):
    records, _ = current_meanings()
    covered = covered_names(records, read_json(ASSETS / "name_meaning_variants.json"))
    reviewed = {item["name"] for item in read_json(REVIEW)}
    names = names_for_countries(ASSETS / "babynames_original.csv", countries)
    targets = [n for n in names if n.lower() not in covered | reviewed]
    if "all" in countries:
        # Looking up every title would take hours, so narrow by category first.
        titled = first_name_titles()
        targets = [n for n in targets if n.lower() in titled]
    pages = find_articles(targets)
    directory.mkdir(parents=True, exist_ok=True)
    write = lambda name, data: (directory / name).write_text(
        json.dumps(data, ensure_ascii=False, indent=1), encoding="utf-8"
    )
    write("pages.json", pages)
    ordered = sorted(pages)
    for index, start in enumerate(range(0, len(ordered), batch_size), 1):
        write(f"batch_{index:02}.json", [
            {"name": n, "title": pages[n]["title"], "text": excerpt(pages[n]["text"])}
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
    for path, new_items in ((PUBLISHED, records), (REVIEW, review)):
        kept = [item for item in read_json(path) if item["name"] not in names]
        write_json(path, kept + list({item["name"]: item for item in new_items}.values()))
    missing = sorted(set(pages) - {entry["name"] for entry in entries})
    print(f"Published {len(records)}, queued {len(review)} for review, "
          f"{len(missing)} unanswered: {missing[:20]}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=("fetch", "merge"))
    parser.add_argument("directory", type=pathlib.Path)
    parser.add_argument("--countries", default="Germany,Austria,Swiss")
    parser.add_argument("--batch-size", type=int, default=120)
    args = parser.parse_args()
    if args.command == "fetch":
        fetch_command(args.directory, set(args.countries.split(",")), args.batch_size)
    else:
        merge_command(args.directory)


if __name__ == "__main__":
    main()
