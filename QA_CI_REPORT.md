# R01 Android automated QA delta
Base: signed QA source commit `8c11cb8d0d90b69ad3f848f44383e0bb500786f2` of Batlh/gesundheitsbuch, branch qa/r01. Main/release unaffected.

## Integration
Add .github/workflows/android-qa-r01.yml, tests/check-qa-manifest.py, tests/run-android-qa.sh, app/src/androidTest/java/io/github/batlh/gesundheitsbuch/JournalQaInstrumentation.java and this report. Replace only app/build.gradle (base blob `ca725e5bf1a5df76ca74201e42bb529128492f21`); production namespace/package, version, min/target/compile SDK, and debug suffix unchanged, only explicit androidTest runner and test package added. No app implementation changed. The delta manifest is for handoff verification, not required in Git.

The workflow runs only on pushes to qa/r01, job additionally verifies exact ref, permissions contents:read; credentials not persisted; no release/publish, production signing, secrets or artifact upload. Official action versions match Batlh/lichtbild's working android.yml: checkout v7.0.1, setup-java v6.3.0, android-actions/setup-android v4.0.4, gradle/actions/setup-gradle v6.4.1. Gradle 8.10.2, JDK 17, Android API 35 + API 33 Google APIs x86_64 emulator. Host JSON-java 20240303 pinned SHA-256. KVM enabled only on the fresh GitHub-hosted CI runner. No other connected device accepted; no phone/PC operation or remote push by preparer.

## Actual verification in preparation environment
* Read and hash-checked 13 Git blobs at the exact base commit using GitHub API and Git blob hashing.
* New instrumentation source + real Android app Java compiled against official API 35 android.jar with JDK21 --release 17. No compiler error (existing app deprecation note only).
* Existing 18 Core +17 Store.validate +9 CSV assertions rerun PASS (44 total), actual commit files and same JSON-java version.
* Static YAML branch/token/publish isolation, shell syntax and Python AST checks PASS.
* Privacy checker fixture positive PASS; intentionally added INTERNET permission rejected. Fixture is not actual merged APK; actual merged APK verification is a CI step.
* New Gradle build, KVM emulator, Android instrumented UI/Keystore and dark-mode test **not yet executed** in prep cloud. Current limited cloud is not suitable for accelerated emulator.

## CI planned assertions
1. Normal Gradle debug APK and instrumentation APK compile. Inspect merged app APK (actual package, exact 2 permissions, backup disabled, non-exported receivers/services/providers and sole exported MainActivity); verify QA signature.
2. Launch real MainActivity on fresh Android 13 KVM emulator. Real UI fields/buttons and accessible dialog actions exercise daily synthetic schedule, duplicate plan rejection, distinct unconfirmed/UNSURE state, explicit correction, stable occurrence and supersedes, idempotent same-status repeat, visible historical entries. Assertions use actual Store Android Keystore/AtomicFile readbacks, not a mock.
3. Child-mode heading, synthetic mmol/L glucose value recorded and displayed with unit; encrypted journal file existence/version/plaintext check. Dark selection invokes recreation and checks actual home screen via accessibility.
4. Force-stop isolated QA package, assert no remaining app PID; start new instrumentation invocation, reopen persisted schedule/events and audit, measurement, child preference, and actual restored dark platform theme. No normal second-confirmation button for already logged occurrence.
5. Instrumentation must emit explicit phase-specific PASS marker and Android success result; errors/timeouts fail the job, not skipped. UI tests operate actual Android views and accessibility dialogs, not physical tap/IME, pixel screenshots or full TalkBack. Every input is fabricated.

## Still open
Physical Samsung/actual alarm timing, SAF picker/import/export on device, accessibility/font scaling/TalkBack, older API 26 runtime, visual contrast/pixel evaluation, all clinical/security release reviews remain open. No claim of medical-device quality. Production and personal journal remain untouched.
