# Gesundheitsbuch

[English](README_EN.md)

Ein kostenloses, offline nutzbares Gesundheitstagebuch für Android (ab Android 8.0). Medikamente, Messwerte und Erinnerungen an einem Ort dokumentieren.

**Entwicklungsstand:** erste Testversion (R01, 0.1.0-qa). Noch keine freigegebene Alltagsversion.

## Funktionen

- Kalender und tägliche Medikamentenpläne mit Name, Stärke bzw. Dosis, Einheit, Menge, Uhrzeit und Beginn.
- Einnahmen ausdrücklich als genommen, nicht genommen oder unsicher dokumentieren. Eine wiederholte Bestätigung derselben Einnahme erzeugt keinen zweiten Eintrag. Korrekturen bleiben nachvollziehbar.
- Blutzucker in mg/dL oder mmol/L, Blutdruck in mmHg, Puls, Sauerstoffsättigung, Temperatur und Gewicht manuell erfassen.
- Kindgerechte Messwertansicht mit größeren Bedienelementen und neutraler Sprache.
- Lokale Erinnerungen; Android kann diese verzögern oder nach einem erzwungenen Stopp aussetzen.
- Deutsch und Englisch, helles/dunkles Design oder Systemeinstellung.

## Datenschutz und Sicherungen

Alle Aufzeichnungen bleiben auf dem Gerät. Die App benötigt kein Konto und keine Internetberechtigung, enthält keine Werbung und fragt kein Alter ab. Die Daten werden mit AES-GCM und einem Schlüssel aus dem Android Keystore verschlüsselt gespeichert; automatische Android-Sicherungen sind ausgeschaltet.

Sicherungen können bewusst als JSON exportiert und wieder importiert werden. CSV dient der Auswertung, etwa mit Excel. **Exportdateien sind unverschlüsselt.** App-Daten löschen oder deinstallieren kann zum Verlust der Aufzeichnungen führen. Details zu Feldern, Einheiten und Versionierung: [Exportformat](docs/EXPORT.md).

## Herunterladen

Es gibt noch kein öffentlich freigegebenes Release. Freigegebene Versionen werden unter [Releases](https://github.com/Batlh/gesundheitsbuch/releases) bereitgestellt.

## Selbst bauen

Voraussetzungen: JDK 17 oder neuer, Android SDK 35, Gradle 8.10.2. Der Test-Build hat eine eigene Paket-ID und ist von der späteren Produktivversion getrennt.

```bash
gradle :app:assembleDebug
```

Der [QA-Workflow](.github/workflows/android-qa-r01.yml) prüft den Build, die Datenlogik und ausgewählte Android-Funktionen. Änderungen stehen im [Changelog](CHANGELOG.md). Der aktuelle Teststand ist in [GitHub Actions](https://github.com/Batlh/gesundheitsbuch/actions) einsehbar.

## Wichtiger Hinweis

Gesundheitsbuch dient der Dokumentation und ist kein Medizinprodukt oder Ersatz für ärztliche Beratung. Es berechnet keine Medikamenten- oder Insulindosen, stellt keine Diagnosen und bewertet keine Messwerte. Die Testversion ist nicht für die zuverlässige Überwachung von Einnahmen oder medizinischen Messungen freigegeben.

## Lizenz

Der Quellcode steht unter der [Apache-2.0-Lizenz](LICENSE).
