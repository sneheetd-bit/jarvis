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


## Permission-to-feature inventory (follow-up, 2026-12-08)

This inventory is based on the two checked-in Android manifests. It is not yet the final merged-manifest output from a reproducible Gradle build, so transitive library permissions may still be missing.

| Permission / capability | Source purpose documented in code | Review disposition |
|---|---|---|
| INTERNET | Networked AI/provider and paired-PC functions | Core; retain with endpoint/TLS and WebView-origin restrictions review. |
| RECORD_AUDIO | Push-to-talk and wake-word capture | Core voice feature; request only on activation, show persistent OS foreground notification while background mic is active, provide obvious stop. |
| CAMERA | QR pairing and gesture-camera service | Feature-scoped; request only when scanning/gesture camera is invoked. Verify gesture camera is genuinely user initiated. |
| SYSTEM_ALERT_WINDOW | Floating STOP fallback when accessibility overlay unavailable | High impact; investigate replacing with notification action / in-app persistent control. |
| MODIFY_AUDIO_SETTINGS | Audio behavior | Verify each call site and whether platform media APIs suffice. |
| FOREGROUND_SERVICE and microphone/camera/specialUse types | Long-running voice, gesture-camera and user-requested task supervision | Retain only with Android-version-specific declarations and demonstrable user-visible ongoing work; validate special-use subtype and Play declaration. |
| VIBRATE | Wake-word acknowledgement | Low risk; retain if cue remains. |
| SET_ALARM | Send alarm/timer intents to user's Clock app | Narrow feature permission; retain if still used with documented public intents. |
| SCHEDULE_EXACT_ALARM / USE_EXACT_ALARM | Exact scheduled JARVIS routines | Policy-sensitive; verify exact-alarm eligibility and user-facing core use. Prefer inexact alarms when exact timing is not essential. |
| READ_CALENDAR / WRITE_CALENDAR | Read/add calendar events; insert-picker fallback exists | Prefer ACTION_INSERT / system picker and scoped access; justify any remaining request at point of use. |
| POST_NOTIFICATIONS | Ongoing service and user-facing alerts | Request in context; required for transparent foreground/background activity on modern Android. |
| REQUEST_INSTALL_PACKAGES | In-app app-update installer | High-risk/restricted; investigate Play in-app updates or user-mediated system installer. Do not request unless distribution eligibility is confirmed. |
| RECEIVE_BOOT_COMPLETED | Restore routine/time-zone/arrival handling | Verify every boot receiver behavior; defer work and avoid restarting sensitive services automatically. |
| ACCESS_NETWORK_STATE | Arrival routine checks gateway/subnet | Retain only if this routine remains; document network metadata use. |
| READ_CONTACTS | Resolve contact names for user-requested calls/messages | Prefer Android Contacts Picker / ACTION_PICK to avoid broad contact access. |
| SEND_SMS | Send SMS directly after confirmation | High-risk/restricted; prefer ACTION_SENDTO with prefilled message in Messages. Remove direct send unless app qualifies under Play SMS policy. |
| CALL_PHONE | Directly place calls after confirmation | Prefer ACTION_DIAL so user confirms in dialer; remove direct-call permission unless essential and policy-eligible. |
| ACCESS_NOTIFICATION_POLICY | Change DND / silent mode | Special access; use system settings panel and user-controlled toggle; verify necessity and never change silently. |
| WRITE_SETTINGS | Brightness / auto-rotate | Special access; use Settings panels or explicit user-mediated controls where possible. |
| BIND_ACCESSIBILITY_SERVICE | Read UI tree, screenshots, gestures and cross-app automation | Major Play policy blocker for current autonomous-agent purpose. Do not mislabel as disability accessibility tool. Re-architect autonomous control away from Accessibility API for Play distribution. |
| BIND_NOTIFICATION_LISTENER_SERVICE | Read notifications and send replies through notification actions; WhatsApp inbox integration | Sensitive access; make optional, disclose exactly what is read and why, filter locally, avoid retention, provide immediate disable. Verify distribution eligibility. |
| Special-use foreground service | Persistent user-requested automation with Pause/Stop | Validate Android 14+ special-use FGS eligibility and Play declaration. Notification/stop controls alone do not establish eligibility. |

## Highest-priority architecture decisions

1. **Accessibility automation:** The present code is not suitable for claiming Google Play compliance as a general autonomous assistant. Current Play guidance prohibits Accessibility API use by apps that autonomously initiate, plan and execute actions/decisions, and says general assistants/automation tools are ineligible to self-designate as accessibility tools. Do not add `isAccessibilityTool=true` to bypass this.
2. **SMS and calls:** Replace direct `SEND_SMS` and `CALL_PHONE` paths with user-mediated Messages and Dialer intents where feasible.
3. **Contacts and calendar:** Prefer system pickers and insert flows over full database permissions.
4. **Notification access:** Keep as a separately enabled optional capability with upfront disclosure, local filtering, short-lived processing and a visible off switch. Verify Play Protect eligibility before sideload distribution.
5. **Package installation:** Remove `REQUEST_INSTALL_PACKAGES` from a Play-distributed build unless the app meets a permitted exception. Prefer Play-managed updates.
6. **Overlay and exact alarms:** Re-evaluate whether STOP can be surfaced as an ongoing notification action; limit exact alarms to user-scheduled time-critical routines.

## Work deliberately not performed

No source code or manifest permission was deleted in this pass. Removing capabilities without tracing every call site and testing fallback paths would silently break the requested Full JARVIS experience. No new APK was built, no signing key was created or changed, no Play Protect bypass was attempted, and no Play Console submission or appeal was made.

## Implementation completion gate

Before changing manifests: trace every permission to call sites and UI entry points; implement replacement intents/pickers; add first-run and just-in-time disclosures; update privacy policy and retention behavior; run release gates; inspect the final merged manifest and APK/AAB; verify signing continuity; and run device tests. Only then request Play review or Play Protect appeal if the warning remains after policy alignment.


## Source-to-capability trace follow-up (2026-12-08)

The following paths were inspected after the initial manifest review. These are source-level observations, not proof of exploitability on a running device.

### A. Native phone command surface

- `jarvis-studio-gui/src-tauri/capabilities/phone-main-only.json` grants `phone:default` to `main` and `*`. The wildcard is documented as necessary for Android's single WebView label behavior, but it means the main Android WebView receives the plugin's complete default command set.
- `jarvis-studio-gui/src-tauri/tauri-plugin-phone/permissions/default.toml` includes direct actuator commands (`tap`, `tap_xy`, `set_text`, `type_text`), `operator_start`, `tv_shell`, secret-store commands and other device capabilities.
- `tauri-plugin-phone/src/commands.rs` registers these as callable Tauri commands. The Rust wrappers are pass-throughs; meaningful authorization must therefore be enforced in the native implementation, not assumed from the wrapper.
- `PhonePlugin.kt`'s `operatorStart` recalculates the task risk and rejects an R2 task when `args.consent` is false. When true, it passes that boolean to `NativeOperator.start`. This is a useful native risk re-check, but the approval evidence is still a Boolean supplied by the WebView; there is no native confirmation UI in this path.

**Remediation direction:** retain the native risk re-check, but replace trust in the WebView Boolean with a native, task-bound confirmation for consequential actions. Bind the approval to the exact task ID, normalized goal, risk classification and a short expiry; consume it once. Do not let a stale approval authorize a later or edited task. Apply the same principle to direct communications and any other side-effect command whose current approval is only a JavaScript dialog.

### B. Paired-TV shell boundary

- `tauri-plugin-phone/permissions/default.toml` includes `allow-tv-shell`.
- `tauri-plugin-phone/src/commands.rs` exposes `tv_shell(host, command)`.
- `TvAdb.kt` validates the target address and rejects blank or oversized commands, then passes the command string to the paired TV's ADB shell. It does not parse the command into a fixed operation set.
- `brain/remote/tv.ts` currently builds TV operations from typed actions and uses shell quoting for dynamic text. That is a good application-level discipline, but it is not a native security boundary while the raw shell command remains callable from the WebView.

**Remediation direction:** replace the raw native shell entry point with a typed TV operation API (or enforce an equivalent native command grammar). Keep the current read-back verification and the TV's on-device ADB pairing prompt. Add tests for every supported TV action and hostile text inputs before removing the legacy path. Do not simply delete `tv_shell` before the typed replacement is complete, because the current TV feature depends on it.

### C. SMS, calls and contacts

- `DirectActions.kt` requests `SEND_SMS` and can send directly through `SmsManager` when granted; if unavailable or denied, it falls back to `ACTION_SENDTO` and asks the user to tap Send.
- The call path uses `ACTION_CALL` when `CALL_PHONE` is granted; otherwise it falls back to `ACTION_DIAL` and asks the user to tap Call.
- Contact resolution currently asks for `READ_CONTACTS` before looking up a named contact.

**Remediation direction:** make the user-mediated Messages and Dialer flows the default distribution path, and retain direct SMS/call only in a separately justified distribution variant if eligibility is established. Evaluate the Android Contacts Picker before removing broad contact access. Add regression tests for contact matching, emergency numbers, and honest "typed but not sent" / "dialer opened" results.

### D. Safe implementation order

1. Add native, one-time, task-bound confirmation and tests for R2 operator tasks.
2. Inventory every direct side-effect command (SMS, call, WhatsApp, notification replies, TV shell, file writes and settings changes) and give each a native authorization rule.
3. Introduce typed TV operations and migrate the brain to them; only then remove raw `tv_shell` exposure.
4. Make SMS/call distribution behavior user-mediated by default; preserve contact resolution through a system picker where feasible.
5. Rebuild the merged manifest, run the full test and release gates, inspect the APK and signer, then test on the user's phone.

No application source, manifest permission, signing key or release workflow was changed by this follow-up. It records verified call paths and the safe order for implementation; it is not a security fix or a new APK.


## Build artifact inspection (2026-12-08)

Downloaded and inspected the GitHub Actions artifact from workflow run `47874024218` (artifact ID `16084631576`), produced from commit `b3ee6b9858cd3df581551cdcc647283b63698fb4`.

- Artifact name: `jarvis-personal-edition-arm64-debug`
- APK entry: `universal/debug/app-universal-debug.apk`
- APK size: 218,526,691 bytes
- APK SHA-256: `5e57a89b0290d145829add0daa774ffa31d29d7bff62a906697755e275ce8f32`
- Package: `com.jarvis.app`
- Version: `3.1.0` (versionCode `3010001`)
- minSdk: `24`; targetSdk: `36`; compileSdk: `36`
- Manifest: `android:debuggable=true`, `allowBackup=false`, `usesCleartextTraffic=true`
- Native library payload includes `lib/arm64-v8a/libjarvis_studio_gui_lib.so`, so the ARM64 native binary is present.
- The APK contains an APK Signature Scheme v2 signing block. Its embedded signer certificate identifies as `C=US, O=Android, CN=Android Debug`, SHA-256 fingerprint `F9:EF:69:CB:BE:0F:72:69:05:46:A7:D0:F9:E7:2A:4C:B8:2A:75:5B:2E:34:A8:89:6A:4E:47:07:F8:D4:D9:E4`.

The certificate was extracted from the v2 signing block; the official Android `apksigner verify` tool was not available in this environment, so this is not a full cryptographic APK-signature verification. The package metadata and manifest flags were read from the APK itself.

**Conclusion:** this exact artifact is a debug build and must not be treated as a public release or a trusted update candidate. It is not the controlled release-signed build described by the release workflow. Do not ask the user to bypass Play Protect to install it. No APK was installed on a device during this inspection.


## Native approval bridge integration checkpoint (2026-12-11)

A source-level integration review found that the Android `operatorRequestApproval` handler and the TypeScript caller existed, but the Tauri Rust command wrapper, Android mobile binding, plugin command registration, desktop fallback, and capability permission were missing. The UI therefore had no complete registered bridge path to invoke.

The development branch now adds:

- `NativeTaskApprovalRequest` with explicit `taskId` serialization and `goal` payload.
- Rust `operator_request_approval` command wrapper and plugin invoke-handler registration.
- `operator_start` now accepts the optional `approvalToken` sent by the frontend, defaults the first (not-yet-approved) attempt to an empty token, and forwards the exact token through the Rust/mobile request model. Removed a stale required `consent` argument that the current frontend does not send.
- Android mobile binding to the native `operatorRequestApproval` handler.
- Desktop fallback returning `not_on_device`.
- Generated allow/deny permission entries and the default allow capability.
- Corrected Kotlin shell-quote regression expectations for POSIX single-quote escaping.

**Verification status:** source changes are committed, and the bridge/permission files have been re-fetched from the branch. GitHub reports zero check runs and zero commit statuses for the current head; the CI workflow is enabled, but no test/build result is available. The Kotlin, Rust, TypeScript, Android emulator, and physical-device tests remain unexecuted. Do not merge, publish, or install an APK on the strength of this checkpoint.


### Approval request journal binding (2026-12-11)

The native approval request now reads the Room task journal before showing the confirmation dialog. It refuses to display the prompt or issue a token unless the exact task ID exists, the task is still in an active non-cancelled state, the stored goal exactly matches the requested goal, and the stored risk is R2. This narrows the approval surface to a real active task rather than allowing a WebView caller to prompt for arbitrary task IDs/goals. The subsequent operator start still independently validates the task journal and consumes the one-time token. This source change has not yet been compiled or tested.

### CI trigger checkpoint (2026-12-11)

The repository's CI workflow includes `security/native-task-approval` in its push-trigger branch filter, so a new commit on this branch should start the CI workflow without requiring a manual workflow-dispatch endpoint. The connected GitHub action interface exposes run inspection and rerun operations but no workflow-dispatch operation; this documentation commit is therefore intended to create a legitimate push event and request CI on the current branch head.

The Android APK workflow is separately restricted to pushes on `jarvis-personal-edition` with matching path changes. It is not expected to run for this security branch. Do not treat a CI run as an APK build or release verification. Confirm the resulting CI run and every job before changing the merge/release gate.


### CI workflow-dispatch availability (2026-12-11)

The default-branch CI workflow now includes `workflow_dispatch` and the `security/native-task-approval` push branch filter. This makes the manual workflow trigger available in GitHub Actions for the security branch. The security branch retains its own CI push trigger. This commit also creates a fresh push event intended to run CI against the current security branch head; verify the resulting run against the exact new commit SHA before treating CI as passed.
