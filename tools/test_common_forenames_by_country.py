import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path


SCRIPT = Path(__file__).with_name("common-forenames-by-country.py")


class ChristianArabPopulationTest(unittest.TestCase):
    def test_boys_and_girls_map_to_the_shared_christian_arab_origin(self):
        source = "\n".join(
            [
                "country,group,region,population,note,year,unused,index,name_group,gender,localized,romanized",
                "AE,1,,Christian Arab boys,,2018,,1,,M,Nour,Nour",
                "AE,1,,Christian Arab girls,,2018,,1,,F,Nour,Nour",
            ]
        )

        with tempfile.TemporaryDirectory() as working_dir:
            Path(working_dir, "common-forenames-by-country.csv").write_text(source)
            Path(working_dir, "pycountry.py").write_text(
                "class Country:\n"
                "    alpha_2 = 'AE'\n"
                "    name = 'United Arab Emirates'\n"
                "\n"
                "countries = [Country()]\n"
            )
            environment = os.environ.copy()
            environment["PYTHONPATH"] = working_dir + os.pathsep + environment.get(
                "PYTHONPATH", ""
            )
            subprocess.run(
                [sys.executable, str(SCRIPT)],
                cwd=working_dir,
                env=environment,
                check=True,
                capture_output=True,
                text=True,
            )
            result = Path(
                working_dir, "converted_common-forenames-by-country.csv"
            ).read_text()

        nour_entry = next(line for line in result.splitlines() if line.startswith("Nour;"))
        self.assertIn("Christian Arab:M", nour_entry)
        self.assertIn("Christian Arab:F", nour_entry)


if __name__ == "__main__":
    unittest.main()
