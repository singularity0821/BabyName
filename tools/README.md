# Name Database Data

The Baby Name app utilizes names from these databases:

[nam_dict.txt](nam_dict.txt) with 40000+ entries is sourced from [heise.de](https://www.heise.de/ct/ftp/07/17/182/). Licensed as [GFDL-1.2-or-later](https://spdx.org/licenses/GFDL-1.2-or-later.html). The database quality is rather good and is from around 2008 and also contains detailed name frequencies.

Notes: Used by the Baby Name app. But the short forms of names are not used.

[common-forenames-by-country.csv](common-forenames-by-country.csv) with 2000+ entries is sourced from [sigpwned.com](https://sigpwned.com/2023/07/15/popular-names-by-country-dataset/). Licensed as [CC0-1.0](https://spdx.org/licenses/CC0-1.0). A list of the 5-20 popular names from different countries, regions, populations around the world. Data is from around 1990 until 2020.

Notes: Not in use by the Baby Name app (yet).

[Prenoms.txt](Prenoms.txt) with 10000+ entries is from from [lexique.org](http://www.lexique.org/public/prenoms.php) (link defunct). Licensed as "GNU" (we assume [GFDL-1.2-or-later](https://spdx.org/licenses/GFDL-1.2-or-later.html)). The data is from a big literature corpus from over 30 million books from 1950 to 2000 and contains also ancient and mythological names.

Notes: Only the uncommon names (ancient, mythological, astronomy, ..) names are used in the Baby Name app.

## Names from birth statistics

`generate_birth_names.py path/to/downloads` writes `babynames_supplement.csv`: names missing from `babynames_original.csv` that were given at least 20 times in one of Berlin, Austria, Switzerland, England and Wales or France over three years. Downloads are cached in the given folder (if Python rejects a site's certificate, download the file there with `curl`). Languages of origin from English Wiktionary are cached in `birth_name_origins.json`; `--refresh-origins` queries them again.

`birth_name_classification.txt` lists foreign names, which get only their origin instead of the countries they were born in. It is mostly AI judgement, not sourced; correct it by hand and rerun the script.

The app appends the supplement to the built-in database, also on update of an existing install (saved runs are remapped by name). Databases replaced by the user are left alone. Installs that already have the supplement do not pick up later changes to it.

## Name meanings

`generate_name_meanings.py` builds the compact offline assets used by Flip Review. It pins `bluzi/name-db` to commit `6ee263a5d561ec8e585f85e44a9e6ae409c2ab56` (MIT) for meanings and aliases, and uses only `forename` `variant` edges from the Onomaverse Name Equivalence Graph release `v2026.10` (CC BY 4.0). The complete upstream graph is reduced to unique direct links to a canonical name-db meaning record; ambiguous links, indirect alias links, and `similar` or `cultural_equivalent` relationships are omitted.

Run `python tools/generate_name_meanings.py` to regenerate the app assets. The script uses only the Python standard library. The app includes the required attribution in its About screen, and the full name-db MIT license is bundled in its assets.

The pinned name-db snapshot contains a few non-strict JSON records. The generator removes trailing commas outside strings and reserializes the text so the distributed asset is valid JSON.

`bluzi_corrections.json` overrides wrong name-db records. Each entry names a record and either replaces its `meaning` with a sourced one (`source`, plus the German `quote` for Wikipedia), deletes it (`remove`, with the reason), and/or drops wrong aliases (`dropAliases`). The generator fails if a corrected name no longer exists upstream. Meanings it does not list are still unverified.

`variant_corrections.json` fixes links that would show one name another name's meaning (for example Salvador showing Xavier's). Names in `remove` lose their alias and variant links; `redirect` points a name at a better record. The app also ignores accents when the exact spelling is unknown (Cédric finds Cedric), so this needs no data.

A "form of" meaning ends with the base name's meaning, which can itself build on another name. The generator drops middle links that only restate the relation, keeps ones that gloss or hedge it, and leaves the full chain in the source files.

`curated_name_meanings.json` contains individually sourced name etymologies adapted from English Wiktionary contributors (CC BY-SA 4.0). It is editable source data; each record links to the relevant entry and its contributor history. The summaries identify the language they describe, are condensed, and may not apply to the same spelling in every language. New entries must be reviewed against their sources, preserve uncertainty, and must not replace an existing canonical record without resolving the conflict. They are not used to generate variant mappings.

### Wikipedia meanings

Wikipedia explains names in free prose (German or English), so these entries are written by a person or AI and checked by a script:

```sh
python tools/wikipedia_name_meanings.py fetch path/to/workdir
# answer each batch_NN.json with entries_NN.json in the same folder
python tools/wikipedia_name_meanings.py merge path/to/workdir
python tools/generate_name_meanings.py
```

`fetch` covers the German-speaking countries by default; pass `--countries all` for every name in the database. Both lookup tools read the original and the birth-statistics supplement databases; use `--databases` to choose others. It sends requests one at a time, at least a second apart, and backs off when Wikipedia asks it to.

Pass `--language en` to use English Wikipedia instead (its review file is `wikipedia_en_review.json`), and `--limit 100` to fetch only 100 random names that have an article, for a trial.

An entry is `{"name", "meaning", "quote"}`, optionally with `"formOf"` (the base name whose meaning is appended), or `{"name", "skip"}`. Add `"baseOnly": true` to describe a base name that others build on without publishing it. Base names are never taken from the uncited `bluzi/name-db` meanings. Only the article excerpt may be used as a source. `merge` publishes to `wikipedia_name_meanings.json` if the quote appears in the article, and queues everything else in `wikipedia_review.json`; it cannot check the English translation or Wikipedia's accuracy, so spot-check the diff. `fetch` skips names already in the review file.

### Automated Wiktionary import

`import_wiktionary_meanings.py` looks up names that have no meaning yet and extracts etymologies from English Wiktionary (CC BY-SA 4.0):

```sh
python tools/import_wiktionary_meanings.py
python tools/generate_name_meanings.py
```

By default it covers names tagged `Germany`, `Austria` or `Swiss`, preferring the German section of a page and falling back to the English one. Use `--countries` and `--languages` for other regions, for example `--countries France --languages fr,en`, or `--countries all` for every name (more than 30,000 names, so expect a long run).

The importer sends at most one request per second, backs off when Wikimedia asks it to, and saves its results after every 1,000 names. A variant or short form builds on the base name's sourced meaning from any of these pipelines, never on an unsourced `bluzi/name-db` one.

Only clear patterns are published to `wiktionary_name_meanings.json`: glossed name elements, a single glossed source word, or a diminutive, variant or short form of a name with such a meaning. Uncertain, conflicting or unparsable entries go to `wiktionary_review.json`, as do spellings with several origins unless all of them are explained. Published entries are spot-checked, not reviewed one by one, so read the printed sample (`--sample`) and the diff before committing. To correct an entry, add it to `curated_name_meanings.json`, which takes precedence. Each record links to the Wiktionary revision it came from (`baseSource` is the base name's page).
