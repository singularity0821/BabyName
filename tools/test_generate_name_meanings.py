import unittest

from generate_name_meanings import (
    add_curated_records, add_imported_records, apply_corrections, build_variant_mappings,
    correct_links, redirect_variants, shorten_chains,
)
from import_wiktionary_meanings import base_records, extract
from wikipedia_name_meanings import excerpt, find_articles, merge_entries, merge_published, source_url


def edge(left, right, relation="variant", target_type="fn"):
    return {
        "name": left,
        "name_id": f"{left}-fn",
        "type": "forename",
        "related_name": right,
        "related_id": f"{right}-{target_type}",
        "relation": relation,
    }


class VariantMappingsTest(unittest.TestCase):
    def test_only_unique_direct_canonical_variants_are_included(self):
        records = [
            {"name": "harry", "aliases": []},
            {"name": "harjass", "aliases": ["harry", "h"]},
            {"name": "hannah", "aliases": ["anna"]},
        ]
        edges = [
            edge("henri", "harry"),
            edge("heinz", "h"),
            edge("annette", "harry"),
            edge("annette", "hannah"),
            edge("surnamematch", "harry", target_type="sn"),
            edge("similarname", "harry", relation="similar"),
            edge("anna", "hannah"),
        ]

        self.assertEqual(
            [{"name": "henri", "variantOf": "harry"}],
            build_variant_mappings(records, edges),
        )


class CuratedMeaningsTest(unittest.TestCase):
    def test_redirected_variants_skip_the_gender_specific_record(self):
        variants = [
            {"name": "andreas", "variantOf": "andrea"},
            {"name": "andrej", "variantOf": "andrea"},
        ]

        self.assertEqual(
            [{"name": "andrej", "variantOf": "andreas"}],
            redirect_variants(variants, {"andrea": "andreas"}),
        )

    def test_adds_sourced_records_without_aliases(self):
        records = [{"name": "zoe", "meaning": "life", "aliases": []}]
        add_curated_records(records, [
            {"name": " Alice ", "meaning": " Example ", "source": "https://example.org/alice"}
        ])
        self.assertEqual(
            {"name": "alice", "meaning": "Example", "aliases": [], "source": "https://example.org/alice"},
            records[0],
        )

    def test_conflicts_and_missing_sources_are_rejected(self):
        records = [{"name": "alice", "meaning": "original", "aliases": []}]
        with self.assertRaises(ValueError):
            add_curated_records(records, [
                {"name": "ALICE", "meaning": "different", "source": "https://example.org"}
            ])
        with self.assertRaises(ValueError):
            add_curated_records(records, [
                {"name": "bob", "meaning": "example", "source": ""}
            ])


class CorrectionsTest(unittest.TestCase):
    def test_wrong_links_are_removed_from_aliases_and_variants(self):
        records = [{"name": "mahmud", "aliases": ["mahmood", "muhammad"]}]
        variants = [
            {"name": "salvador", "variantOf": "xavier"},
            {"name": "greta", "variantOf": "rita"},
        ]

        result = correct_links(records, variants, {
            "remove": ["muhammad", "salvador"], "redirect": {"greta": "margaret"},
        })

        self.assertEqual(["mahmood"], records[0]["aliases"])
        self.assertEqual([{"name": "greta", "variantOf": "margaret"}], result)

    def test_replaces_removes_and_trims_upstream_records(self):
        records = [
            {"name": "hop", "meaning": "jump", "aliases": [], "source": "https://example.org/hop"},
            {"name": "rita", "meaning": "speaker", "aliases": [], "source": "https://example.org/rita"},
            {"name": "bo", "meaning": "live", "aliases": ["bonnie", "bui"], "source": "old"},
        ]
        apply_corrections(records, [
            {"name": "hop", "remove": "not a name"},
            {"name": "rita", "meaning": "pearl", "source": "https://example.org/pearl"},
            {"name": "bo", "dropAliases": ["bonnie"]},
        ])
        self.assertEqual(
            [("rita", "pearl", "https://example.org/pearl"), ("bo", "live", "old")],
            [(r["name"], r["meaning"], r["source"]) for r in records],
        )
        self.assertEqual(["bui"], records[1]["aliases"])

    def test_stale_or_unsourced_corrections_are_rejected(self):
        records = [{"name": "rita", "meaning": "speaker", "aliases": []}]
        for correction in ({"name": "gone", "remove": "x"}, {"name": "rita", "meaning": "pearl"}):
            with self.subTest(correction=correction), self.assertRaises(ValueError):
                apply_corrections(records, [correction])


class ShortenChainsTest(unittest.TestCase):
    def shorten(self, meaning):
        records = [{"name": "myriam", "meaning": meaning, "baseSource": "https://example.org"}]
        shorten_chains(records)
        return records[0]["meaning"]

    def test_plain_middle_links_are_dropped(self):
        self.assertEqual(
            "A spelling of Miriam. Root name Maria: Latin form of Mary.",
            self.shorten("A spelling of Miriam. Miriam: A variant of Mirjam. "
                         "Mirjam: A spelling related to Maria. Maria: Latin form of Mary."),
        )

    def test_glosses_and_hedges_are_kept(self):
        self.assertEqual(
            "A spelling of Miriam. Miriam: Probably a form of Maria. Maria: Latin form of Mary.",
            self.shorten("A spelling of Miriam. Miriam: Probably a form of Maria. "
                         "Maria: Latin form of Mary."),
        )


class ImportedMeaningsTest(unittest.TestCase):
    def test_reviewed_records_take_precedence(self):
        records = [{"name": "alice", "meaning": "reviewed", "aliases": []}]
        add_imported_records(records, [
            {"name": "alice", "meaning": "imported", "source": "https://example.org/a"},
            {"name": "ally", "meaning": "linked", "source": "https://example.org/b",
             "baseSource": "https://example.org/a"},
        ])
        self.assertEqual(["reviewed", "linked"], [record["meaning"] for record in records])
        self.assertEqual("https://example.org/a", records[1]["baseSource"])


class WiktionaryImportTest(unittest.TestCase):
    def run_import(self, sections):
        pages = {
            title: (1, f"==German==\n{text}\n\n==Latin==\nignored") for title, text in sections.items()
        }
        records, review = extract(
            list(sections)[:1], {}, ["de"],
            fetch=lambda titles: {title: pages[title] for title in titles if title in pages},
        )
        return records, review

    def meaning(self, etymology, template="{{given name|de|male}}", **others):
        records, _ = self.run_import({
            "Name": f"===Etymology===\n{etymology}\n===Proper noun===\n# {template}", **others
        })
        return records[0]["meaning"] if records else None

    def test_glossed_elements_and_source_words_are_published(self):
        self.assertEqual(
            "In German, from elements meaning “bear” and “hard, strong”.",
            self.meaning(
                "From {{inh|de|goh|bero}} (“bear”, cf. {{m|de|Bär}}) + "
                "{{inh|de|goh|hart||hard, strong}}.<ref>Probably a book.</ref>"
            ),
        )
        self.assertEqual(
            "In German, from Latin rosa, meaning “rose”.",
            self.meaning("From {{bor|de|la|rosa||rose}}."),
        )

    def test_linked_name_takes_the_base_meaning(self):
        base = (
            "===Etymology===\n{{compound|goh|fridu|rihhi|t1=peace|t2=ruler}}\n"
            "===Proper noun===\n# {{given name|de|male}}"
        )
        self.assertEqual(
            "In German, a diminutive of Friedrich. Friedrich: "
            "In German, from elements meaning “peace” and “ruler”.",
            self.meaning("", "{{given name|de|male|dimof=Friedrich}}", Friedrich=base),
        )

    def test_later_language_fills_in_for_a_missing_explanation(self):
        page = (
            "==German==\n===Proper noun===\n# {{given name|de|female}}\n\n"
            "==English==\n===Etymology===\nFrom {{bor|en|la|rosa||rose}}.\n"
            "===Proper noun===\n# {{given name|en|female}}"
        )
        records, _ = extract(
            ["Rosa"], {}, ["de", "en"], fetch=lambda titles: {"Rosa": (1, page)}
        )
        self.assertEqual("In English, from Latin rosa, meaning “rose”.", records[0]["meaning"])

    def test_sourced_meanings_serve_as_bases_but_unsourced_ones_do_not(self):
        known = base_records(
            [
                {"name": "peter", "meaning": "Rock.", "source": "https://de.wikipedia.org/x"},
                {"name": "anna", "meaning": "Wrong.", "source": "https://github.com/bluzi/name-db"},
            ],
            [],
        )
        pages = {
            name: (1, f"==German==\n===Proper noun===\n# {{{{given name|de|male|varof={base}}}}}")
            for name, base in (("Petr", "Peter"), ("Anni", "Anna"))
        }
        records, review = extract(
            ["Petr", "Anni"], known, ["de"],
            fetch=lambda titles: {title: pages[title] for title in titles if title in pages},
        )
        self.assertEqual(["petr"], [record["name"] for record in records])
        self.assertEqual("https://de.wikipedia.org/x", records[0]["baseSource"])
        self.assertEqual(["anni"], [item["name"] for item in review])

    def test_circular_links_end_in_review(self):
        records, review = self.run_import({
            "Hanna": "===Proper noun===\n# {{given name|de|female|varof=Hannah}}",
            "Hannah": "===Proper noun===\n# {{given name|de|female|varof=Hanna}}",
        })
        self.assertEqual([], records)
        self.assertEqual(["hanna"], [item["name"] for item in review])

    def test_one_explained_origin_of_several_is_not_published(self):
        page = (
            "==German==\n===Etymology 1===\nFrom {{bor|de|la|rosa||rose}}.\n"
            "===Proper noun===\n# {{given name|de|female}}\n"
            "===Etymology 2===\nFrom {{bor|de|ru|Надя}}.\n"
            "===Proper noun===\n# {{given name|de|female}}"
        )
        records, review = extract(["Nadia"], {}, ["de"], fetch=lambda titles: {"Nadia": (1, page)})
        self.assertEqual([], records)
        self.assertEqual("conflicting explanations", review[0]["reason"])

    def test_doubtful_entries_are_not_published(self):
        for etymology in (
            "Probably from {{bor|de|la|rosa||rose}}.",
            "From {{m|goh|bero||bear}} + {{m|goh|hart}}.",
            "From {{m|de|-ina||-ish}} + {{m|goh|hart||hard}}.",
            "From {{bor|de|fr|Henri||Henry}}.",
            "From {{der|de|goh|karal}}, from {{der|de|gem-pro|*karlaz||man}}, {{m|gem-pro|*karilaz||elder}}.",
        ):
            with self.subTest(etymology=etymology):
                self.assertIsNone(self.meaning(etymology))


class WikipediaMergeTest(unittest.TestCase):
    def test_excerpt_keeps_subsections_of_the_origin_section(self):
        text = (
            "Intro\n== Herkunft und Bedeutung ==\n\n=== Vorname ===\nMann des Volkes\n"
            "=== Familienname ===\nPatronym\n== Namensträger ==\nJemand"
        )

        result = excerpt(text)

        self.assertIn("Mann des Volkes", result)
        self.assertNotIn("Patronym", result)
        self.assertNotIn("Jemand", result)

    PAGES = {
        name: {"title": name, "revision": 1, "text": "Eine Form von [[Julia]]."}
        for name in ("Julie", "Juliette", "Yulia")
    }

    def test_publishes_only_verified_entries_and_resolves_base_names(self):
        quote = "Form von [[Julia]]"
        records, review = merge_entries(
            [
                {"name": "Juliette", "meaning": "A form of Julie.", "quote": quote, "formOf": "Julie"},
                {"name": "Julie", "meaning": "A form of Julia.", "quote": quote, "formOf": "Julia"},
                {"name": "Yulia", "meaning": "Invented.", "quote": "not in the article"},
            ],
            self.PAGES,
            {"julia": {"meaning": "Youthful.", "source": "https://example.org/julia"}},
        )
        meanings = {record["name"]: record["meaning"] for record in records}
        self.assertEqual("A form of Julia. Julia: Youthful.", meanings["julie"])
        self.assertEqual(
            "A form of Julie. Julie: A form of Julia. Julia: Youthful.", meanings["juliette"]
        )
        self.assertEqual(["yulia"], [item["name"] for item in review])

    def test_rejecting_an_entry_keeps_the_other_wikis_record(self):
        existing = [
            {"name": "julie", "source": "https://en.wikipedia.org/j"},
            {"name": "yulia", "source": "https://de.wikipedia.org/y"},
        ]
        merged = merge_published(existing, [], {"julie", "yulia"}, "de")
        self.assertEqual(["julie"], [item["name"] for item in merged])

    def test_base_only_entries_are_used_but_not_published(self):
        records, review = merge_entries(
            [
                {"name": "Julie", "meaning": "A form of Julia.", "quote": "Form von", "formOf": "Julia"},
                {"name": "Yulia", "meaning": "Youthful.", "quote": "Form von", "baseOnly": True},
                {"name": "Juliette", "meaning": "A form of Yulia.", "quote": "Form von", "formOf": "Yulia"},
            ],
            self.PAGES,
            {},
        )
        self.assertEqual(["juliette"], [record["name"] for record in records])
        self.assertEqual("A form of Yulia. Yulia: Youthful.", records[0]["meaning"])
        self.assertEqual(["julie"], [item["name"] for item in review])

    def test_link_markup_around_a_base_name_is_ignored(self):
        records, _ = merge_entries(
            [{"name": "Julie", "meaning": "A form of Julia.", "quote": "Form von",
              "formOf": "Julia]]|Julia"}],
            self.PAGES,
            {"julia": {"meaning": "Youthful.", "source": "https://example.org/julia"}},
        )
        self.assertEqual("A form of Julia. Julia: Youthful.", records[0]["meaning"])

    def test_english_search_keeps_name_articles_and_links_english_wikipedia(self):
        texts = {
            "Ada": "[[Category:English feminine given names]]",
            "Bee": "[[Category:English-language surnames]]",
        }
        pages = find_articles(
            ["ada", "bee"], language="en",
            fetch=lambda titles, language: ({t: (1, texts[t]) for t in titles if t in texts}, {}),
        )
        self.assertEqual(["ada"], list(pages))
        self.assertTrue(source_url(pages["ada"]).startswith("https://en.wikipedia.org/"))

    def test_meanings_about_the_excerpt_are_not_published(self):
        records, review = merge_entries(
            [{"name": "Julie", "meaning": "The excerpt gives no etymology.", "quote": "Form von"}],
            self.PAGES,
            {},
        )
        self.assertEqual([], records)
        self.assertEqual(["julie"], [item["name"] for item in review])

    def test_unknown_base_goes_to_review(self):
        records, review = merge_entries(
            [{"name": "Julie", "meaning": "A form of Julia.", "quote": "Form von", "formOf": "Julia"}],
            self.PAGES,
            {},
        )
        self.assertEqual([], records)
        self.assertEqual("base name without meaning: julia", review[0]["reason"])


if __name__ == "__main__":
    unittest.main()
