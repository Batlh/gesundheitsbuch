# Gesundheitsbuch

[Deutsch](README.md)

A free, offline health journal for Android (Android 8.0 or later). Record medication, measurements and reminders in one place.

**Development status:** first test version (R01, 0.1.0-qa). Not yet released for everyday use.

## Features

- Calendar and daily medication schedules with name, strength or dose, unit, quantity, time and start date.
- Explicit taken, not taken or unsure confirmation. Repeating the same confirmation does not create a second intake entry. Corrections remain traceable.
- Manual blood glucose (mg/dL or mmol/L), blood pressure (mmHg), pulse, oxygen saturation, temperature and weight.
- Child-friendly measurement view with larger controls and neutral wording.
- Local reminders; Android may delay them or suppress them after a force stop.
- German and English, light/dark or system appearance.

## Privacy and backups

Records stay on the device. No account, internet permission, advertisements or age collection. Records are encrypted with AES-GCM and an Android Keystore key; automatic Android backups are disabled.

Users can explicitly export and restore JSON backups. CSV is for analysis in applications such as Excel. **Export files are unencrypted.** Clearing app data or uninstalling may destroy records. Field definitions, units and schema versioning: [Export format](docs/EXPORT.md).

## Download

There is no approved public release yet. Approved versions will be listed under [Releases](https://github.com/Batlh/gesundheitsbuch/releases).

## Build

Requirements: JDK 17 or newer, Android SDK 35, Gradle 8.10.2. The test build has its own package ID, separate from the future production app.

```bash
gradle :app:assembleDebug
```

The [QA workflow](.github/workflows/android-qa-r01.yml) checks the build, data logic and selected Android functionality. See the [changelog](CHANGELOG.md) for changes and [GitHub Actions](https://github.com/Batlh/gesundheitsbuch/actions) for the current test status.

## Important

Gesundheitsbuch is a record-keeping tool, not a medical device or substitute for medical advice. It does not calculate medication or insulin doses, diagnose conditions, or interpret measurements. The test build is not approved for reliable medication or medical measurement monitoring.

## License

The source code is licensed under the [Apache-2.0 license](LICENSE).
