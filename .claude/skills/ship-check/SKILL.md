---
name: ship-check
description: Full verification gate for the Guards of Atlantis companion app. Use before declaring a feature or milestone done.
---

# Ship check

Run from the project root and report each result honestly (pass / fail / skipped + why).
On oldboi use `goa-gradle <tasks>` in place of `.\gradlew.bat` (memory cap, ADR-038), and run steps 1–4 with
`tools/gate.sh` (in the background, one core at night): the same tasks, one build after the other with the daemons
stopped in between. Not as one build there, nor one after the other on the same daemon: each was killed twice.

1. `.\gradlew.bat assembleDebug`
2. `.\gradlew.bat testDebugUnitTest :core:model:allTests :core:domain:allTests :core:game:allTests :tools:catalog-import:test`
   — `testDebugUnitTest` covers only the Android modules; the shared core (the rules engine
   included, multiplatform since ADR-043) runs under `allTests`: its JVM suites (`jvmTest`, also
   reachable as `test`) and the shared tests on Node (`jsNodeTest`), which hold the web app to the
   phone's answers.
3. `.\gradlew.bat lintDebug detekt ktlintCheck`
4. `.\gradlew.bat verifyRoborazziDebug` — against this checkout's local baselines (they are not committed, ADR-082;
   on a fresh checkout record them from the last release first). If screens changed intentionally, re-record with
   `recordRoborazziDebug` and say which screens changed.
5. If a device or emulator is attached: `.\gradlew.bat connectedDebugAndroidTest`, then install
   and smoke-test the touched feature. State whether it was the S25 Ultra or an emulator.
6. Check docs: ROADMAP checkbox updated with date and evidence; ADR added for any
   architectural choice; DOMAIN/DESIGN updated if behaviour or tokens changed.
7. Check data and assets: catalog validation green; `tools/catalog-import/REPORT.md` has no
   new unresolved disagreements; every file in `assets/official/` is in `official/SOURCES.md`;
   new fonts/sounds listed in `third_party/`.
8. Check the network surface (ADR-036): the merged release manifest
   (`app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml`)
   has `INTERNET`, no `backend:com.google.android.datatransport.cct.CctBackendFactory` meta-data (the
   code scanner's usage logger must have no upload backend), no `FOREGROUND_SERVICE`, and the
   HTTPS-only `networkSecurityConfig`; app code contacts no host but the group's sync server and, for
   online games (ADR-056), the game host and the two public files of `goa-leaderboards` on Pages.

Never report "verified on device" unless step 5 actually ran on hardware.
