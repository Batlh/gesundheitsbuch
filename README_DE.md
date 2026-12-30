# Gesundheitsbuch — QA-Teststand R01

Offline-Gesundheitstagebuch für Android, ab API 26; QA-Paket `io.github.batlh.gesundheitsbuch.qa`, vorgesehenes Produktpaket `io.github.batlh.gesundheitsbuch`. **Noch kein freigegebener Alltagsbetrieb.** Keine Diagnosen, medizinischen Einordnungen, Insulin- oder Medikamentendosierungsberechnungen.

## Funktionen
- Tageskalender mit Datumsauswahl, täglich wiederkehrenden selbst eingetragenen Medikamentenplänen (Name, Stärke/Dosis, Einheit, Menge, Uhrzeit, Startdatum, gespeicherte Zeitzone).
- Drei ausdrückliche Status: genommen, nicht genommen, unsicher. Nicht bestätigte Einträge sind unbekannt. Doppelte Bestätigung derselben Einnahme wird nicht als zweite Einnahme erfasst. Korrektur erfordert neue ausdrückliche Bestätigung und bleibt nachvollziehbar.
- Manuelle Blutzuckerwerte in mg/dL **oder** mmol/L (keine Umrechnung), Blutdruck (oberer/unterer Wert), Puls, Sauerstoffsättigung, Temperatur und Gewicht. Zeit, Einheit und optionaler Kontext bleiben erhalten.
- Kindgerechte Messwertansicht mit größeren Tasten und verständlichem Text ohne Ampeldiagnosen oder Wertung. Noch keine getrennten Familienprofile.
- Deutsch/Englisch, Hell/Dunkel/System; keine Altersabfrage, kein Konto, keine Werbung, keine Internetberechtigung.
- Lokale AES-GCM-verschlüsselte Aufzeichnungen mit Android Keystore und atomarer Speicherung, Android-Backup deaktiviert. Schlüsselverlust oder Löschen der App-Daten kann die Daten unwiederbringlich machen.
- Bewusster Export als UTF-8-JSON (versioniertes Austauschformat) oder CSV zur Übersicht; **Datei ist unverschlüsselt**. JSON-Import validiert vollständig und ersetzt das Journal nur nach ausdrücklicher Bestätigung. Siehe [Exportvertrag](docs/EXPORT.md).
- Ungefähre lokale Erinnerungen mit neutralem Text. Android kann Alarme verzögern oder bei erzwungenem Stopp verhindern. Es wird niemals automatisch eine Einnahme dokumentiert, angefordert oder eine Wiederholung empfohlen.

## Test und Installation
Separates QA-Paket und Wegwerf-Testsignatur. Nicht als Produktivversion installieren. Gerätetests für echten Alarm, Dateiauswahl, Bedienbarkeit/TalkBack, Dark Mode, Korrekturen und Wiederherstellung sind vor einer Freigabe Pflicht. Der genaue aktuelle Befund steht im Testbericht. Der Android-Gradle-Build ist vorbereitet; SDK-direkter QA-Build ist als offizieller werkzeugbasierter Fallback enthalten.

## Signatur und Veröffentlichung
Der Produktivschlüssel wird getrennt auf einem geschützten lokalen Speicher verwaltet. Nie in Git, Archive oder Chat kopieren; Passwort geschützt speichern. Der QA-Schlüssel ist nicht der Produktivschlüssel. GitHub-Lizenz: Apache-2.0 gemäß Auswahl des Eigentümers, vorhandene LICENSE bleibt unverändert. Keine automatische Veröffentlichung.
