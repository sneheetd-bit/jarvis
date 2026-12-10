# TV ADB command-boundary hardening

Status: design/inventory only — the legacy raw-shell path is still enabled.

## Why this work is required

The Android plugin currently exposes tv_shell(host, command) to the WebView. TvAdb.shell
checks the host syntax and command length, but then forwards the caller-provided command
string to network ADB. The TypeScript TV layer constructs commands carefully, but those
conventions are not a security boundary: any caller with the Tauri capability can invoke
the native command directly.

Do not describe the TV shell as hardened until the native API no longer accepts arbitrary
shell text and the legacy command is removed or made unreachable.

## Existing caller inventory

The current src/brain/remote/tv.ts caller uses these command families:

| Purpose | Current shell expression |
|---|---|
| Connectivity probe | echo ok |
| TV MAC discovery | ip -o link |
| Current foreground app | dumpsys window | grep mCurrentFocus |
| Installed package list | pm list packages |
| Launch installed app | monkey -p <package> -c <LEANBACK_LAUNCHER or LAUNCHER> 1 |
| Media-session observation | dumpsys media_session |
| Playback | cmd media_session dispatch play-pause with compatibility fallback |
| Next / previous | media-session dispatch with compatibility fallback |
| Netflix launch | am start with a fixed action, URL, flags, extras and Netflix activity |
| YouTube launch | am start with a fixed action, URL and YouTube package |
| TV volume read | media volume --stream 3 --get |
| TV volume set | media volume --stream 3 --set <integer> |
| TV mute observation | dumpsys audio with a grep filter |
| TV mute toggle | media-session/audio command with compatibility fallback |
| Display power observation | dumpsys power with a grep filter |
| App process observation | pidof <known app package> |
| Remote key | input keyevent <allowlisted key codes> |
| Text entry | input text <quoted, normalized user text> |

The TypeScript caller also uses this.shell(command) as a generic helper, so migration
must cover all methods, including read-back and retry paths, not only the obvious launch
and media controls.

## Required replacement API

Replace the WebView-facing pair host + command with a closed operation model. The
native boundary should accept a small operation identifier plus structured arguments,
for example:

- probe
- read_network_interfaces
- read_focused_window
- list_installed_packages
- launch_app(package_id, launcher_kind)
- read_media_sessions
- media_action(play_pause | next | previous | mute)
- launch_web_link(service, validated_id_or_url)
- read_volume / set_volume(level)
- read_mute_state
- read_wakefulness
- read_app_process(package_id)
- send_key(key_code)
- type_text(text)

The Kotlin layer must map each operation to a fixed command template. It must validate
all enum values, numeric bounds, package identifiers, URL hosts/schemes, and text length
before constructing any command. User text must be passed as a safely encoded argument
or rejected; it must never be concatenated into a shell expression. Avoid shell pipelines
and || fallback expressions in the new interface: perform compatibility attempts as
separate, explicitly enumerated native operations.

## Migration sequence

1. Add a pure Kotlin operation model and validator with unit tests. No network or Android
   framework dependency should be required to test validation.
2. Add a native tv_operation command that accepts only the typed request. Build every
   command in Kotlin from validated fields.
3. Migrate src/brain/remote/tv.ts method-by-method to the typed bridge. Keep existing
   read-back checks and user-facing outcomes.
4. Add regression tests for every supported operation and rejection tests for shell
   metacharacters, command separators, substitutions, newlines, malformed URLs, invalid
   packages, out-of-range volume/key codes, oversized text, and unknown operation names.
5. Search the whole repository for tv_shell, plugin:phone|tv_shell, and TvAdb.shell.
   Confirm there are no production callers before removing the Rust command, permission,
   argument model, and Kotlin raw-shell method.
6. Run Kotlin unit tests, TypeScript typecheck/lint/tests, Rust checks, and the full CI
   workflow on the exact PR head. Test with a paired Android TV before release.

## Non-goals and safety constraints

- Do not weaken or remove the TV's own ADB pairing confirmation.
- Do not add a broad command deny-list as a substitute for a closed operation API.
- Do not treat shell quoting in TypeScript as native authorization.
- Do not break existing TV controls by deleting the legacy path before all callers move.
- Keep screenshots on the existing dedicated tv_capture path; do not route binary
  screenshot data through a text command.
- A typed TV API does not by itself solve separate phone-side SMS, call, notification,
  AccessibilityService, or permission-policy findings.

## Acceptance criteria

The raw shell string is no longer accepted from the WebView; each operation has a finite
native implementation and argument validation; every operation and rejection case has
tests; repository-wide search confirms no legacy callers; CI passes on the exact PR head;
and real-device TV regression testing succeeds.

## Implementation update — 2026-12-10

The typed operation path is now wired through the native plugin boundary:
- Android exposes `tvOperation` and constructs a `TvOperationPolicy.Request`.
- Rust/Tauri exposes `tv_operation`, with a structured request model and desktop-unavailable fallback.
- The command is registered in the plugin handler and has an explicit generated permission plus a default capability entry.

This is bridge integration only. The TypeScript `Tv` controller still uses its injected raw-shell callback, including command families not yet represented by the current native policy. The legacy `tv_shell(host, command)` command and `TvAdb.shell()` remain active. Therefore the raw-shell trust boundary is still open, and this update does not claim a security fix.

Before migration:
1. Expand the typed catalogue to cover all existing TV behaviors, including safe fallbacks and media links with their required metadata.
2. Adapt output parsing in TypeScript where existing shell pipelines previously filtered output.
3. Migrate every production caller and add bridge/serialization tests.
4. Verify Kotlin and Rust compilation, unit tests, and the full CI workflow on the exact PR head.
5. Only then remove the raw shell command and its capability.

No test execution, CI verification, or TV-device validation is claimed for this bridge-only change.

### Media-link policy correction — 2026-12-10

The typed media-link request now carries an explicit `contentKind` for Netflix (`watch` or `title`) and uses the bounded numeric `value` for YouTube start seconds. Native validation rejects out-of-range start offsets and unsupported Netflix link kinds. The fixed Netflix intent retains the `source=30` extra required by the existing controller's documented playback behavior. Kotlin regression coverage asserts the exact generated YouTube and Netflix command strings.

This does not yet migrate the TypeScript controller or close the legacy raw-shell entry point. Compilation and test execution remain unverified until CI runs on this exact PR head.
