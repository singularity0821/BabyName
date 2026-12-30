#!/usr/bin/env python3
"""Import name etymologies from English Wiktionary for names that lack a meaning.

Only clear-cut patterns are published; everything doubtful goes to a review list.
"""

import argparse
import csv
import json
import pathlib
import random
import re
import time
import urllib.error
import urllib.parse
import urllib.request


ROOT = pathlib.Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app" / "src" / "main" / "assets"
IMPORTED = ROOT / "tools" / "wiktionary_name_meanings.json"
REVIEW = ROOT / "tools" / "wiktionary_review.json"
DATABASES = [ASSETS / "babynames_original.csv", ASSETS / "babynames_supplement.csv"]
API = "https://en.wiktionary.org/w/api.php"
# The page explains a different name spelled the same way (e.g. Arabic Isra as Spanish "Israel").
WRONG_MATCHES = {"isra", "lum", "zayne"}
USER_AGENT = "BabyNameCompass-DataImport/1.0 (https://github.com/singularity0821/BabyName)"

LANGUAGES = {
    "ae": "Avestan", "akk": "Akkadian", "ang": "Old English", "ar": "Arabic", "arc": "Aramaic",
    "br": "Breton", "cel-pro": "Proto-Celtic", "cy": "Welsh", "da": "Danish", "de": "German",
    "egy": "Egyptian", "en": "English", "es": "Spanish", "fa": "Persian", "fr": "French",
    "frk": "Frankish", "fro": "Old French", "ga": "Irish", "gem-pro": "Proto-Germanic",
    "gmh": "Middle High German", "gml": "Middle Low German", "gmw-pro": "Proto-West Germanic",
    "goh": "Old High German", "got": "Gothic", "grc": "Ancient Greek", "he": "Hebrew",
    "hbo": "Biblical Hebrew", "hi": "Hindi", "it": "Italian", "ja": "Japanese", "la": "Latin",
    "mga": "Middle Irish", "nds": "Low German", "nl": "Dutch", "non": "Old Norse",
    "odt": "Old Dutch", "ofs": "Old Frisian", "osx": "Old Saxon", "peo": "Old Persian",
    "pl": "Polish", "ru": "Russian", "sa": "Sanskrit", "sga": "Old Irish", "sv": "Swedish",
    "tr": "Turkish", "ota": "Ottoman Turkish", "sla-pro": "Proto-Slavic", "cu": "Old Church Slavonic",
}

UNCERTAIN = re.compile(
    r"\b(probabl[ey]|possibl[ey]|perhaps|uncertain|unknown|unclear|disputed|maybe|likely|"
    r"apparently|folk etymolog\w*|alternativ\w*|either|could|may be|might|"
    r"conflat\w*|obscure|debated|theor\w*)\b|\{\{(unc|unk)\b|\?",
    re.I,
)

MENTIONS = {"m", "l", "mention", "link", "m+", "l-self", "m-self"}
DERIVATIONS = {
    "der", "inh", "bor", "der+", "inh+", "bor+", "uder", "lbor", "slbor", "obor",
    "derived", "inherited", "borrowed",
}
COMPOUNDS = {"com", "compound", "af", "affix", "suffix", "prefix", "blend", "univerbation"}


def download_pages(titles):
    """Return {title: (revision id, wikitext)} for the titles that exist.

    Sends at most one request per second, backs off while the servers are busy
    (`maxlag`) and waits as long as `Retry-After` asks when throttled.
    """
    pages = {}
    for start in range(0, len(titles), 50):
        parameters = {
            "action": "query",
            "prop": "revisions",
            "rvprop": "content|ids",
            "rvslots": "main",
            "format": "json",
            "formatversion": "2",
            "maxlag": "5",
            "titles": "|".join(titles[start:start + 50]),
        }
        more = {}
        while True:
            request = urllib.request.Request(
                f"{API}?{urllib.parse.urlencode({**parameters, **more})}",
                headers={"User-Agent": USER_AGENT},
            )
            for attempt in range(5):
                try:
                    with urllib.request.urlopen(request, timeout=60) as response:
                        result, headers = json.load(response), response.headers
                    if result.get("error", {}).get("code") != "maxlag":
                        break
                    failure = RuntimeError(result["error"]["info"])
                except OSError as error:
                    if getattr(error, "code", None) not in (None, 429, 500, 502, 503, 504):
                        raise
                    failure, headers = error, getattr(error, "headers", None)
                if attempt == 4:
                    raise failure
                time.sleep(int(headers and headers.get("Retry-After") or 10 * (attempt + 1)))
            if "error" in result:
                raise ValueError(f"Wiktionary API error: {result['error']}")
            for page in result["query"]["pages"]:
                if page.get("revisions"):
                    revision = page["revisions"][0]
                    pages[page["title"]] = (revision["revid"], revision["slots"]["main"]["content"])
            more = result.get("continue")
            time.sleep(1)
            if not more:
                break
    return pages


def language_section(text, language):
    match = re.search(
        rf"^==\s*{re.escape(language)}\s*==\s*$(.*?)(?=^==[^=]|\Z)", text, re.M | re.S
    )
    return match[1] if match else ""


def given_name_entries(section):
    """Return (etymology text, {{given name}} template body) pairs."""
    entries = []
    etymology = []
    in_etymology = False
    for line in section.splitlines():
        header = re.match(r"^(=+)\s*(.*?)\s*=+\s*$", line)
        if header:
            in_etymology = header[2].startswith("Etymology")
            if in_etymology:
                etymology = []
            continue
        if in_etymology:
            etymology.append(line)
        start = line.find("{{given name|")
        if line.startswith("#") and not line.startswith(("#:", "#*", "##:", "##*")) and start >= 0:
            depth = 0
            for token in re.finditer(r"\{\{|\}\}", line[start:]):
                depth += 1 if token[0] == "{{" else -1
                if depth == 0:
                    body = line[start + 2:start + token.start()]
                    entries.append(("\n".join(etymology).strip(), body))
                    break
    return entries


def split_template(body):
    parts, depth, current = [], 0, ""
    for token in re.split(r"(\{\{|\}\}|\[\[|\]\]|\|)", body):
        if token in ("{{", "[["):
            depth += 1
        elif token in ("}}", "]]"):
            depth -= 1
        if token == "|" and depth == 0:
            parts.append(current)
            current = ""
        else:
            current += token
    parts.append(current)
    positional, named = [], {}
    for part in parts[1:]:
        key, separator, value = part.partition("=")
        if separator and re.fullmatch(r"[\w-]+", key.strip()):
            named[key.strip()] = value.strip()
        else:
            positional.append(part.strip())
    return parts[0].strip(), positional, named


def clean(text):
    text = re.sub(r"\[\[(?:[^\]|]*\|)?([^\]]*)\]\]", r"\1", text)
    text = re.sub(r"<[^>]*>|'{2,}", "", text)
    return re.sub(r"\s+", " ", text).strip(" ,;.\"“”")


def argument(values, index):
    return values[index] if index < len(values) else ""


def mark_terms(etymology):
    """Replace templates with plain text; glossed or linked words become «index» markers."""
    text = re.sub(r"<!--.*?-->|<ref[^>]*/>|<ref[^>]*>.*?</ref>", "", etymology, flags=re.S)
    terms = []

    def mark(language, word, gloss):
        terms.append({"language": language, "word": clean(word), "gloss": clean(gloss)})
        return f"«{len(terms) - 1}»"

    def replace(match):
        name, args, named = split_template(match[1])
        gloss = named.get("t") or named.get("gloss") or ""
        if name in MENTIONS and len(args) >= 2:
            return mark(args[0], argument(args, 2) or args[1], gloss or argument(args, 3))
        if name in DERIVATIONS and len(args) >= 3:
            return mark(args[1], argument(args, 3) or args[2], gloss or argument(args, 4))
        if name in COMPOUNDS and len(args) >= 3:
            return " + ".join(
                mark(
                    named.get(f"lang{number}", args[0]),
                    part,
                    named.get(f"t{number}") or named.get(f"gloss{number}") or "",
                )
                for number, part in enumerate(args[1:], 1)
            )
        if name in ("unc", "unk", "uncertain", "unknown"):
            return "uncertain"
        return ""

    innermost = re.compile(r"\{\{((?:(?!\{\{|\}\}).)*)\}\}", re.S)
    count = 1
    while count:
        text, count = innermost.subn(replace, text)

    # Attach glosses written after a word, e.g. «0» (“bear”, cf. Bär)
    def attach(match):
        term = terms[int(match[1])]
        term["gloss"] = term["gloss"] or clean(match[2])
        return f"«{match[1]}»"

    text = re.sub(r"«(\d+)»\s*\(\s*(?:[“\"]|'')(.+?)(?:[”\"]|'')[^()]*\)", attach, text)
    return re.sub(r"\[\[(?:[^\]|]*\|)?([^\]]*)\]\]", r"\1", text), terms


def valid_gloss(gloss):
    return 0 < len(gloss) <= 60 and not re.search(r"[\[\]{}«»|=<>]", gloss)


def etymology_meaning(etymology):
    """Return (meaning fragment, problem) for one etymology section."""
    text, terms = mark_terms(etymology)
    if UNCERTAIN.search(text):
        return None, "uncertain etymology"

    element = r"«(\d+)»(?:\s*\([^()]*\))?"
    chains = re.findall(rf"{element}(?:\s*\+\s*{element})(?:\s*\+\s*{element})?", text)
    if len(chains) > 1:
        return None, "several element combinations"

    elements = []
    if chains:
        elements = [terms[int(index)] for index in chains[0] if index]
    else:
        first = re.search(r"first element[^«]*?«(\d+)»", text, re.I)
        second = re.search(r"second element[^«]*?«(\d+)»", text, re.I)
        if first and second:
            elements = [terms[int(first[1])], terms[int(second[1])]]
    if elements:
        if not all(valid_gloss(term["gloss"]) for term in elements):
            return None, "element without a clear meaning"
        if any(term["word"].startswith("-") or term["word"].endswith("-") for term in elements):
            return None, "built from a prefix or suffix"
        glosses = [f"“{term['gloss']}”" for term in elements]
        return f"from elements meaning {', '.join(glosses[:-1])} and {glosses[-1]}", None

    sentence = re.split(r"(?<=»)\.|(?<=\))\.|\.\s+(?=[A-Z])|\n\n", text.strip())[0]
    glossed = [terms[int(i)] for i in re.findall(r"«(\d+)»", sentence) if terms[int(i)]["gloss"]]
    if (
        len(glossed) == 1
        and re.match(r"(from\b|borrowed from\b|«\d+»)", sentence, re.I)
        and not re.search(
            r"\b(cognate|compare|related|element|surname|phrase|which)\b|\+", sentence, re.I
        )
    ):
        term = glossed[0]
        language = LANGUAGES.get(term["language"])
        # A single capitalized gloss ("Henry") translates the name instead of explaining it.
        translation = re.fullmatch(r"[A-Z][\w-]*", term["gloss"])
        if language and valid_gloss(term["gloss"]) and not translation and term["word"] not in ("", "-"):
            return f"from {language} {term['word']}, meaning “{term['gloss']}”", None
    return None, "no clear meaning in etymology"


def base_link(etymology, template):
    """Return (relationship, base name) if the entry only points at another name."""
    _, _, named = split_template(template)
    for key, relationship in (
        ("dimof", "a diminutive of"), ("diminutive", "a diminutive of"), ("varof", "a variant of"),
        ("varform", "a variant of"),
    ):
        if named.get(key):
            return relationship, named[key]

    text = re.sub(r"<ref[^>]*/>|<ref[^>]*>.*?</ref>", "", etymology, flags=re.S)
    text = re.sub(r"^\s*\{\{(?:root|ety|etymon|wp|wikipedia)\|[^{}]*\}\}", "", text).strip()
    match = re.match(
        r"(?:(?:an?|the|medieval|german) )*"
        r"(short(?:ened)? form|diminutive|pet form|variant|clipping|feminine form|female form|"
        r"feminine) of "
        r"(?:\{\{(?:m|l|mention)\|[\w-]+\|([^|{}]+)[^{}]*\}\}|\[\[([^\]|:#]+)\]\])"
        r"\s*(?=[.,;\n]|$)",
        text,
        re.I,
    )
    if match:
        relationship = {
            "clipping": "short form", "shortened form": "short form",
            "female form": "feminine form", "feminine": "feminine form",
        }.get(match[1].lower(), match[1].lower())
        return f"a {relationship} of", match[2] or match[3]
    match = re.match(r"\{\{clipping\|[\w-]+\|([^|{}]+)", text)
    if match:
        return "a short form of", match[1]
    return None


def analyze(text, language_code):
    """Analyze one language section of a page.

    Returns None without a given name, else ("meaning", text), ("link", (relationship, base))
    or ("review", reason).
    """
    entries = given_name_entries(language_section(text, LANGUAGES[language_code]))
    if not entries:
        return None

    meanings, links, problems = set(), set(), set()
    for etymology, template in entries:
        marked_text, _ = mark_terms(etymology)
        if UNCERTAIN.search(marked_text):
            problems.add("uncertain etymology")
            continue
        explicit = clean(split_template(template)[2].get("meaning", ""))
        if explicit:
            if valid_gloss(explicit):
                meanings.add(f"meaning “{explicit}”")
            else:
                problems.add("unclear meaning parameter")
            continue
        link = base_link(etymology, template)
        fragment, problem = etymology_meaning(etymology)
        if fragment:
            meanings.add(fragment)
        elif link:
            relationship, base = link
            base = clean(base.split("<")[0].split("#")[0])
            if re.fullmatch(r"[^\W\d_]+(?:[-'][^\W\d_]+)*", base):
                links.add((relationship, base))
            else:
                problems.add("several or unclear base names")
        else:
            problems.add(problem)

    if len(meanings) > 1 or len({base for _, base in links}) > 1:
        return "review", "conflicting explanations"
    if (meanings or links) and problems:
        # Another origin of the same spelling is uncertain or unexplained.
        return "review", (
            "uncertain etymology" if "uncertain etymology" in problems else "conflicting explanations"
        )
    if meanings and links:
        return "review", "conflicting explanations"
    if meanings:
        return "meaning", meanings.pop()
    if links:
        return "link", sorted(links)[0]
    return "review", sorted(problems)[0]


def source_url(title, revision):
    return (
        "https://en.wiktionary.org/w/index.php?"
        f"title={urllib.parse.quote(title)}&oldid={revision}"
    )


def extract(titles, known, languages, fetch=download_pages, max_depth=3):
    """Return (records, review items) for titles.

    `known` maps lowercase names to existing records usable as bases for linked names.
    A later language is used only when an earlier one offers no explanation.
    """
    pages, pending = {}, list(titles)
    for _ in range(max_depth + 1):
        pages.update(fetch([title for title in pending if title not in pages]))
        linked = set()
        for title in pending:
            for code in languages:
                result = analyze(pages[title][1], code) if title in pages else None
                if result and result[0] == "link" and result[1][1].lower() not in known:
                    linked.add(result[1][1])
        pending = sorted(linked - pages.keys())
        if not pending:
            break

    def resolve(title, seen):
        if title not in pages or title in seen:
            return None
        seen = seen | {title}
        revision, text = pages[title]
        unresolved = None
        for code in languages:
            result = analyze(text, code)
            if not result:
                continue
            kind, value = result
            record = {"name": title.lower(), "source": source_url(title, revision)}
            if kind == "meaning" and f"“{title.lower()}”" in value.lower():
                unresolved = unresolved or (None, {**record, "reason": "meaning only repeats the name"})
            elif kind == "meaning":
                return {**record, "meaning": f"In {LANGUAGES[code]}, {value}."}, None
            elif kind == "review":
                unresolved = unresolved or (None, {**record, "reason": value})
                if value != "no clear meaning in etymology":
                    break
            else:
                relationship, base = value
                base_record = known.get(base.lower())
                if not base_record and len(seen) <= max_depth:
                    resolved = resolve(base, seen)
                    base_record = resolved and resolved[0]
                if base_record:
                    meaning = (
                        f"In {LANGUAGES[code]}, {relationship} {base}. "
                        f"{base}: {base_record['meaning']}"
                    )
                    return {**record, "meaning": meaning, "baseSource": base_record["source"]}, None
                reason = f"{relationship} {base}, which has no meaning"
                unresolved = unresolved or (None, {**record, "reason": reason})
        return unresolved

    records, review = [], []
    for title in titles:
        resolved = resolve(title, frozenset())
        if resolved:
            record, item = resolved
            if record:
                records.append(record)
            else:
                review.append(item)
    return records, review


def names_for_countries(paths, countries):
    names = []
    for path in paths:
        with open(path, encoding="utf-8") as file:
            for row in csv.reader((line for line in file if not line.startswith("#")), delimiter=";"):
                if len(row) < 2 or "+" in row[0]:
                    continue
                tagged = {entry.split(":")[0] for entry in row[1].split(",")}
                if "all" in countries or tagged & countries:
                    names.append(row[0].strip())
    return sorted(set(names))


def covered_names(records, variants):
    """Names for which NameMeaningDatabase already finds a meaning."""
    direct = {record["name"] for record in records}
    owners = {}
    for record in records:
        for alias in record["aliases"]:
            owners.setdefault(alias, set()).add(record["name"])
    ambiguous = {alias for alias, names in owners.items() if len(names) > 1}
    unique = {alias for alias, names in owners.items() if len(names) == 1}
    return direct | unique | ({item["name"] for item in variants} - ambiguous)


def base_records(records, curated):
    """Return {lowercase name: record} usable as the base of a linked name.

    Unsourced bluzi/name-db meanings are excluded because some are wrong.
    """
    return {
        item["name"].lower(): item
        for item in [*records, *curated]
        if "bluzi/name-db" not in item.get("source", "")
    }


def read_json(path):
    return json.loads(path.read_text(encoding="utf-8")) if path.exists() else []


def write_json(path, items):
    path.write_text(
        json.dumps(sorted(items, key=lambda item: item["name"]), ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--countries", default="Germany,Austria,Swiss",
                        help="comma-separated country labels from the name databases")
    parser.add_argument("--databases", nargs="+", type=pathlib.Path, default=DATABASES,
                        help="name databases to take the names from")
    parser.add_argument("--languages", default="de,en",
                        help="Wiktionary language codes, in order of preference")
    parser.add_argument("--sample", type=int, default=25,
                        help="number of published entries to print for spot-checking")
    args = parser.parse_args()
    languages = args.languages.split(",")
    unknown = [code for code in languages if code not in LANGUAGES]
    if unknown:
        parser.error(f"unknown language codes: {', '.join(unknown)}")

    imported = read_json(IMPORTED)
    imported_names = {item["name"] for item in imported}
    existing = [
        record for record in read_json(ASSETS / "name_meanings.json")
        if record["name"] not in imported_names
    ]
    curated = read_json(ROOT / "tools" / "curated_name_meanings.json")
    known = base_records(existing, curated)
    covered = covered_names(existing, read_json(ASSETS / "name_meaning_variants.json"))
    covered |= {item["name"].lower() for item in curated}
    names = names_for_countries(args.databases, set(args.countries.split(",")))
    targets = [name for name in names if name.lower() not in covered | WRONG_MATCHES]
    if not targets:
        parser.error("no names without a meaning match these countries")

    records, review = [], []
    # Save after every chunk so that a failed request does not lose a long run.
    for start in range(0, len(targets), 1000):
        chunk = targets[start:start + 1000]
        chunk_records, chunk_review = extract(chunk, known, languages)
        chunk_names = {name.lower() for name in chunk}
        for path, new_items in ((IMPORTED, chunk_records), (REVIEW, chunk_review)):
            kept = [item for item in read_json(path) if item["name"] not in chunk_names]
            write_json(path, kept + list({item["name"]: item for item in new_items}.values()))
        records += chunk_records
        review += chunk_review
        print(f"{start + len(chunk)}/{len(targets)} names checked, {len(records)} published",
              flush=True)

    print(f"{len(targets)} names without a meaning: published {len(records)}, "
          f"queued {len(review)} for review.")
    for record in random.sample(records, min(args.sample, len(records))):
        print(f"\n{record['name']}: {record['meaning']}\n  {record['source']}")
    print("\nRun python tools/generate_name_meanings.py to update the app assets.")


if __name__ == "__main__":
    main()
