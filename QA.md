# MOVRA Android — QA provisioning

## Current status (2026-12-27, v1.0.0)

- `./gradlew :app:testDebugUnitTest :app:assembleDebug`: **passing** — 128 JVM
  unit tests across 23 suites, 0 failures; debug APK builds successfully.
  `JAVA_HOME` must point at a JDK 17 (e.g. `/home/elliot/opt/jdk-17`).
- `adb devices`: **no physical device attached**, and no emulator installed.
- Until a target exists, verification is limited to JVM unit tests and APK
  assembly. On-device checks (sign-in, downloads, resume, MediaStore saves)
  remain blocked.
- `local.properties` on this machine has `sdk.dir`, `api.id`, and `api.hash`
  (gitignored); CI supplies credentials via `MOVRA_API_ID` / `MOVRA_API_HASH`.

## Fixtures still needed

- [ ] Physical ARM64 Android 10+ phone via USB debugging, **or** an emulator
      with an `x86_64` build of `libtdjson.so` in the pinned TDLib AAR
- [ ] Telegram account for interactive sign-in (phone + code; 2FA if enabled)
- [ ] Access to one restricted-saving channel/group for download QA

## Manual checks log

- Skeleton build: `assembleDebug` successful 2026-12-16 (APK with all 4 ABIs).
- Auth/config unit tests: passing. On-device sign-in/persistence/logout checks
  **blocked** — no device/emulator target and no `api.id`/`api.hash` yet.
- `assembleRelease` (unsigned, arm64-v8a + armeabi-v7a only): successful.
  Album grouping, error/retry banners, adaptive launcher icon: in code,
  unit-tested where JVM-testable; on-device visual checks pending a target.
- Final-review fix pass (2026-12-16): pending-job persistence + resume,
  same-client logout/restart, auth resend/escape hatches, retry identity by
  message, cancel-generation guards, thumbnail prefix resolution, scroll
  anchoring, Back navigation, backup/Keystore crash guard — all covered by
  JVM tests where testable. **On-device QA still blocked** (no device,
  emulator image, or Telegram credentials on this machine): sign-in states,
  kill-at-50% resume (transfer and copy phases), expired-reference retry on
  a long-lived message, and MediaStore saves must still be exercised on a
  real target before real-user use.
