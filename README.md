# Baby Name Compass for Android

<p align="center">
  <img src="metadata/en-US/images/icon.png" alt="Baby Name Compass app icon" width="160">
</p>

Baby Name Compass helps you explore a collection of more than 40,000 names and save your favorites.

Whether you're choosing a name for a baby or exploring a new name for yourself, Baby Name Compass helps you discover names and keep your favorites in one place.

## Screenshots

<p align="center">
<img src="metadata/en-US/images/phoneScreenshots/main_screen.png" alt="Saved shortlists" width="200"> <img src="metadata/en-US/images/phoneScreenshots/edit_screen.png" alt="Edit shortlist filters" width="200"> <img src="metadata/en-US/images/phoneScreenshots/flip_search_screen.png" alt="Flip review with quick reactions" width="200"> <img src="metadata/en-US/images/phoneScreenshots/scroll_search_screen.png" alt="Scroll review with quick reactions" width="200">
</p>

## Features

### Build a shortlist

* Explore more than 40,000 names using gender, origin, and flexible name rules, including regular expressions. Save named shortlists, then search, edit, clone, and track their progress.

### Review and refine

* Review names one at a time or in a list. Explore meanings, origins, and gender details; hear names with your device's text-to-speech.
* Use half-star ratings or **Pass**, **Maybe**, and **Love** reactions. Add custom names, filter and sort candidates, restore removed names, and view top names. Each shortlist remembers its review filters and sort choice on this device; these preferences are not included in backups.

### Compare together

* Share a shortlist with another person using QR or NFC pairing and nearby Bluetooth. Each person rates independently; results sync when both finish. No cloud account or server is used.

### Manage your data

* Import or replace the name database, export it as CSV, and restore the bundled collection.
* Back up and restore shortlists, shared runs, custom names, the database, and settings.
* The app follows the device's light or dark theme and is available in English, French, and German.

## Getting started

Install the app on Android 7.0 or later, then create a run from **New name run**. Choose criteria, save, and open **Flip review** or **Scroll review**. Use **Settings** to choose stars or quick reactions and optional automatic advancement.

To build locally, install JDK 17, Android SDK 37.2, and Gradle 9.6 or newer, then run `gradle :app:assembleDebug` from the repository root. The debug APK is written to `app/build/outputs/apk/debug/`.

[<img src="obtainium.png" alt="Get it on Obtainium" height="90">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.singularity0821.babynamecompass%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fsingularity0821%2FBabyName%22%2C%22author%22%3A%22singularity0821%22%2C%22name%22%3A%22Baby%20Name%20Compass%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%2C%5C%22fallbackToOlderReleases%5C%22%3Atrue%2C%5C%22filterReleaseTitlesByRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22filterReleaseNotesByRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22verifyLatestTag%5C%22%3Afalse%2C%5C%22sortMethodChoice%5C%22%3A%5C%22date%5C%22%2C%5C%22useLatestAssetDateAsReleaseDate%5C%22%3Afalse%2C%5C%22releaseTitleAsVersion%5C%22%3Afalse%2C%5C%22trackOnly%5C%22%3Afalse%2C%5C%22versionExtractionRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22matchGroupToUse%5C%22%3A%5C%22%5C%22%2C%5C%22versionDetection%5C%22%3Atrue%2C%5C%22releaseDateAsVersion%5C%22%3Afalse%2C%5C%22useVersionCodeAsOSVersion%5C%22%3Afalse%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%2C%5C%22autoApkFilterByArch%5C%22%3Atrue%2C%5C%22appName%5C%22%3A%5C%22%5C%22%2C%5C%22appAuthor%5C%22%3A%5C%22%5C%22%2C%5C%22shizukuPretendToBeGooglePlay%5C%22%3Afalse%2C%5C%22allowInsecure%5C%22%3Afalse%2C%5C%22exemptFromBackgroundUpdates%5C%22%3Afalse%2C%5C%22skipUpdateNotifications%5C%22%3Afalse%2C%5C%22about%5C%22%3A%5C%22%5C%22%2C%5C%22refreshBeforeDownload%5C%22%3Afalse%7D%22%2C%22overrideSource%22%3Anull%7D)
[<img src="apk.png" alt="Get it on GitHub" height="90">](https://github.com/singularity0821/BabyName/releases)

## Credits and license

Baby Name Compass continues the original BabyName project by [mdecorde](https://github.com/mdecorde/BABYNAME).

The app is open source under [GPL-3.0-or-later](LICENSE). Interface icons are from [Google Material Design](https://fonts.google.com/icons). See [data sources](tools/README.md) for how the data is processed.

Names:

* [Jörg Michael's name database](https://www.heise.de/ct/ftp/07/17/182/) ([GFDL-1.2-or-later](https://www.gnu.org/licenses/old-licenses/fdl-1.2.html))
* [lexique.org first names](http://www.lexique.org/public/prenoms.php) (link defunct), based on data by Mike Campbell and Boris New ([GFDL-1.2-or-later](https://www.gnu.org/licenses/old-licenses/fdl-1.2.html))
* Birth statistics, filtered and converted:
  * BerlinOnline GmbH, [based on data of the Berliner LABO](https://github.com/berlin/haeufige-vornamen-berlin) ([CC BY 3.0 DE](https://creativecommons.org/licenses/by/3.0/de/))
  * [Statistik Austria](https://data.statistik.gv.at) ([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/))
  * [Bundesamt für Statistik (BFS)](https://www.bfs.admin.ch), Switzerland
  * [Office for National Statistics](https://www.ons.gov.uk): contains public sector information licensed under the [Open Government Licence v3.0](https://www.nationalarchives.gov.uk/doc/open-government-licence/version/3/)
  * [Insee](https://www.insee.fr), Fichier des prénoms ([Licence Ouverte 2.0](https://www.etalab.gouv.fr/licence-ouverte-open-licence/))

Meanings, origins and variants:

* [bluzi/name-db](https://github.com/bluzi/name-db): meanings and aliases (MIT)
* [English Wiktionary](https://en.wiktionary.org), [German Wikipedia](https://de.wikipedia.org) and [English Wikipedia](https://en.wikipedia.org) contributors: meanings, and from Wiktionary the languages of origin of the birth-statistics names ([CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)). Wikipedia texts were condensed, and German ones translated, with AI assistance. Each meaning links its source in [name_meanings.json](app/src/main/assets/name_meanings.json).
* [Onomaverse Names Datasets](https://onomaverse.com/datasets): variant relationships ([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/))

Which birth-statistics names are of foreign origin, and from where, was mostly judged by AI without a source and may be wrong.
