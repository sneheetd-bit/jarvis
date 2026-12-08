# Android security and distribution review — 2026-12-08

Repository: `sneheetd-bit/jarvis`
Reviewed ref: `jarvis-personal-edition`
Reviewed commit: `b3ee6b9858cd3df581551cdcc647283b63698fb4`

## Scope and confidence

This is a targeted source/configuration review of the Android manifests, the accessibility-service configuration, the Android build workflow, the release workflow, and the existing `docs/SECURITY.md`. It is not a malware scan, a complete security audit, a Play policy approval, or a device test. The APK binary itself was not downloaded or dynamically analyzed in this review.

## Confirmed findings

### 1. The downloaded artifact is a debug build

`.github/workflows/jarvis-android-apk.yml` runs:

```sh
npx tauri android build --debug --apk --target aarch64
```

It uploads the resulting APK as `jarvis-personal-edition-arm64-debug` with a seven-day retention period. The successful Actions run inspected for this review was run `47874024218`, commit `b3ee6b9858cd3df581551cdcc647283b63698fb4`.

Do not distribute this debug APK as a public release.

### 2. The merged Android manifest declares high-sensitivity services and permissions

The app manifest declares microphone, camera, internet and `SYSTEM_ALERT_WINDOW`. The phone plugin manifest adds, among others:

- `READ_CONTACTS`, `SEND_SMS`, `CALL_PHONE`
- calendar read/write
- notification posting and notification-policy access
- exact alarms, boot receiver and foreground-service permissions
- `REQUEST_INSTALL_PACKAGES`
- an AccessibilityService protected by `BIND_ACCESSIBILITY_SERVICE`
- a NotificationListenerService protected by `BIND_NOTIFICATION_LISTENER_SERVICE`
- a background microphone foreground service for wake-word listening
- a special-use foreground service for task supervision

The accessibility service config requests window-content retrieval, interactive-window access, view IDs, gestures and screenshots. Its implementation describes itself as an accessibility world-model and actuator for phone tasks and includes cross-app gesture actions. This is a materially sensitive capability, not merely a decorative permission.

### 3. Play Protect's displayed warning has a documented likely explanation

Google's developer guidance says internet-sideloaded apps that declare sensitive permissions including notification-listener and accessibility are treated as high-risk and may be automatically blocked with the exact warning shown on the user's device. This makes the declared services a strong, evidence-based explanation for the block. It does not prove that the APK is malware, nor does it certify the APK as safe.

Official guidance: https://developers.google.com/android/play-protect/warning-dev-guidance

### 4. The current accessibility automation model conflicts with a key Google Play policy restriction

The current Play policy says the Accessibility API is not designed for, and cannot be requested for, an app that autonomously initiates, plans and executes actions or decisions. It also requires prominent disclosure and affirmative consent for apps that use Accessibility API but are not disability-assistance tools, and requires narrower APIs where possible.

JARVIS's checked service implementation is explicitly an automation actuator, and the project has an autonomy supervisor. Therefore, simply signing this APK or submitting it to Play does not resolve the policy issue. The architecture and user-facing purpose must be assessed and redesigned for policy compliance before claiming Play distribution eligibility.

Official policy:
- https://support.google.com/googleplay/android-developer/answer/16909972
- https://support.google.com/googleplay/android-developer/answer/16558241

### 5. Release workflow exists, but a valid signed release is not established

`.github/workflows/release.yml` runs typecheck, lint, tests, contract checks and release-gate checks. It builds a release APK. For a publish/tag run it requires Android signing secrets; absent those secrets, publishing fails. A manual dry run without secrets creates an unsigned APK.

The workflow comments also correctly warn that Android updates must be signed with the same key as the installed app. The current debug APK's signer has not been inspected in this review, so update compatibility is unknown.

## Recommended work before another device install

1. Do not ask the user to disable Play Protect or sideload around the block.
2. Perform a complete permission-to-feature inventory, including third-party SDKs and merged-manifest output.
3. Remove permissions only where the corresponding feature can be redesigned without losing its user-visible purpose; document any unavoidable trade-off.
4. Redesign cross-app automation so it does not use Accessibility API as an autonomous agent. Prefer explicit user-driven Android intents and narrow, purpose-specific APIs. Keep user confirmation for consequential actions.
5. Review notification access, SMS/phone permissions, package-install permission, overlay, exact alarms and special-use foreground service against current Play policies and Android requirements.
6. Add prominent, contextual disclosures, consent, in-app controls, retention limits and auditable action logs for sensitive features.
7. Run the full release gates, build with a controlled signing key, inspect APK/AAB contents and signing certificate, and perform dynamic tests on a supported device.
8. Submit to Google Play's normal review process only after policy alignment. If a compliant build is still incorrectly classified, use Google's Play Protect appeal process.

## Product constraint

The user's priority is Full JARVIS with intended functionality preserved. Preserve the product goal, but do not promise that the current unrestricted cross-app Accessibility automation can be shipped through Google Play. If the policy-constrained redesign cannot reproduce a capability, explain that trade-off clearly rather than hiding it or bypassing Play Protect.

## Status

- Source/config review: completed for the files listed above.
- Root-cause assessment: strong likely match between the Play Protect warning and the declared Accessibility/Notification Listener services.
- Complete permission audit: pending.
- Policy-compliant architecture plan: pending.
- Binary analysis and signer verification: pending.
- New release build and device testing: not performed.
