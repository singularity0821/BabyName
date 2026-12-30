import unittest

import generate_birth_names as birth


class BirthNameOriginTests(unittest.TestCase):
    selected = {"Ayaan": {"Great Britain": ("M", 4, {"M": 100})},
                "Emmi": {"Austria": ("F", 3, {"F": 50})}}

    def test_foreign_names_are_not_attributed_to_birth_countries(self):
        classification = birth.read_classification("# comment\nIndia,Arabia/Persia: Ayaan\n")
        self.assertEqual(
            birth.supplement_lines(self.selected, {}, classification),
            ["Ayaan;India:M,Arabia/Persia:M;", "Emmi;Austria:F:3;"])

    def test_unknown_foreign_names_are_marked_unknown(self):
        lines = birth.supplement_lines(self.selected, {}, {"Ayaan": ["Unknown"]})
        self.assertEqual(lines[0], "Ayaan;Unknown:M;")

    def test_invalid_classifications_are_rejected(self):
        for text in ("Atlantis: Ayaan", "India: Ayaan\nJapan: Ayaan"):
            with self.assertRaises(ValueError):
                birth.read_classification(text)


if __name__ == "__main__":
    unittest.main()
