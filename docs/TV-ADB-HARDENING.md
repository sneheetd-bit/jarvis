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


### Controller call-site audit — 2026-12-11

A source-level audit of `jarvis-studio-gui/src/brain/remote/tv.ts` confirms that the
production controller still funnels commands through `Tv.sh(command)` and the
WebView-facing `plugin:phone|tv_shell` bridge. The following is the concrete migration
inventory observed in that file; it is not evidence that the typed bridge already
supports every behavior.

| Controller behavior | Current shell form / data requirement | Typed migration requirement |
|---|---|---|
| Reachability probe and wake polling | `echo ok` | Fixed `probe` operation; no caller command string |
| TV interface / MAC discovery | `ip -o link` | `read_network_interfaces`; keep MAC parsing on the phone |
| Foreground app readback | `dumpsys window | grep mCurrentFocus` | `read_focused_window`; parse the returned unfiltered text in TypeScript or expose a typed package field |
| Installed-app resolution | `pm list packages` | `list_installed_packages`; retain existing name-to-package resolution |
| App launch and fallback | `monkey -p <package> -c <LEANBACK_LAUNCHER or LAUNCHER> 1` | `launch_app(packageName, launcherKind)`; validate package syntax and launcher enum natively; preserve the LEANBACK then LAUNCHER retry |
| Media-session observation | `dumpsys media_session` | `read_media_sessions`; preserve TypeScript session/state parsing |
| Playback toggle / next / previous | `cmd media_session dispatch <action> || media dispatch <action> || input keyevent <code>` | Fixed media operation with explicit native compatibility attempts; never accept a command or action expression |
| Netflix deep link | Fixed Netflix component, `source=30`, validated title/watch ID | `launch_media_link(service, contentId, contentKind)`; preserve intent flags, component and source extra |
| YouTube deep link / search | Fixed YouTube TV package, validated 11-character video ID or search URL | Typed YouTube link/search operation; validate ID and bound search text |
| Netflix process observation | `pidof com.netflix.ninja` | `read_app_process(packageName)` with package allowlist/validation |
| Volume read / set | `media volume --stream 3 --get`; set with integer | `read_volume` / `set_volume(level)`; preserve range checks and readback |
| Mute observation / toggle | `dumpsys audio | grep ...`; media/audio/key fallback | `read_mute_state` / fixed `media_action(mute)`; explicit native fallback sequence |
| Display power observation | `dumpsys power | grep mWakefulness=` | `read_wakefulness`; return structured state or raw bounded output |
| Remote key | `input keyevent <codes>` | `send_key(keyCode)`; finite allowlist, including multi-key call-site review |
| Text entry | `input text <quoted text>` | `type_text(text)`; enforce length and reject control/shell syntax natively; preserve Android space encoding |

The audit also found controller-level shell pipelines used only to filter output. The typed
API must return bounded raw output (or structured readback) so parsing can move to the
phone without giving the WebView a way to supply shell syntax. Compatibility fallbacks
must become separate fixed native attempts, not a string containing `||`.

#### Migration gate before deleting raw shell

1. Add typed TypeScript request/reply interfaces and one bridge function that invokes
   only `plugin:phone|tv_operation`; do not retain a generic `command: string` escape hatch.
2. Migrate every row above and all retry/readback paths. Keep current user-facing success
   semantics: do not claim playback, volume, app launch, or power changes without the
   existing readback evidence.
3. Add TypeScript tests for request serialization, each controller operation, fallback
   ordering, and error propagation; extend Kotlin tests for every accepted operation and
   invalid argument class.
4. Search the full repository for `plugin:phone|tv_shell`, `tv_shell(`, `TvAdb.shell`,
   and generic shell callback use. Distinguish tests/docs from production callers.
5. Remove the raw-shell command, permission/capability, argument model and Kotlin method
   only after the production-call search is clean.
6. Run the complete CI workflow on the resulting exact commit, then test against the
   paired Android TV. A green unit test suite alone does not complete the device gate.

This initial audit was static source inspection only. Later migration and endpoint-removal
work is recorded below; no test execution, CI run, or physical TV validation is claimed.


### Typed controller migration — 2026-12-11

The TypeScript TV controller has now been migrated from the generic
`plugin:phone|tv_shell` callback to a closed `plugin:phone|tv_operation` request.
Its request type is a finite operation-name union with bounded structured fields; there
is no generic command-string field or shell escape hatch in the controller.

The native catalogue was expanded to preserve the behaviours found in the audit:
- Separate LEANBACK and LAUNCHER app-start attempts, each with package validation.
- Fixed media-session dispatch operations and separately enumerated compatibility
  fallbacks for play/pause, next and previous.
- Fixed mute dispatch/audio fallback operations, with state readback after each attempt.
- YouTube search using native URL encoding of bounded search text.
- Additional finite remote key codes used by the TV-by-sight operator (including
  enter/delete and page navigation).

The controller continues to read back focus, media sessions, volume, mute and
wakefulness. Multi-key actions are sent as individual validated key operations. The
existing network-address retry behaviour, Wake-on-LAN probe, MAC discovery, TV capture
path, Netflix `source=30` launch metadata and YouTube start offset are retained.

The TV controller test fakes have been converted to typed requests. This is a source
change only: TypeScript tests, Kotlin unit tests, Rust checks, CI, and physical TV
regression tests have **not** been executed or verified in this environment.

At the time of this migration note, the legacy endpoint had not yet been removed. Its
removal is recorded in the subsequent hardening entry below.


### CI recheck — 2026-12-11

The CI workflow is enabled and includes both `workflow_dispatch` and a push trigger
for `security/native-task-approval`. The Actions run list still shows only the old
queued run `48118188996`, targeting stale commit
`f84f5fce700fbf16d5b10bb18c5bcce3178407ba`; there is no run for the latest PR head at the time of this recheck. The available GitHub connection can read
workflow state but does not expose a workflow-dispatch or cancellation action here.
Therefore the exact current head remains unverified. A maintainer must use Actions →
CI → Run workflow on `security/native-task-approval`, then wait for all jobs to finish.

The draft PR remains open. Do not merge, produce a release APK, or claim the TV security
boundary is fully closed until CI passes, a repository-wide caller audit is complete,
the legacy raw-shell command and capability are removed, and real-TV regression testing
succeeds.


### Legacy raw-shell endpoint removal — 2026-12-11

The legacy generic `tv_shell` bridge has now been removed from the active source:
- Android `PhonePlugin.tvShell` command and its argument model.
- Rust command declaration, request model, desktop stub, mobile binding and plugin
  registration.
- Default `allow-tv-shell` permission and generated `tv_shell.toml` capability.
- The remaining screenshot command now uses a dedicated host-only `TvCaptureArgs`
  model rather than reusing the former shell request type.
- `TvAdb` exposes only the typed `operation(host, request)` entry point; its private
  ADB execution method is callable only after native policy validation.

The TV TypeScript controller contains no `tv_shell` or generic command-string bridge.
The plugin registration files and TV controller were re-fetched after the changes and
checked for legacy endpoint symbols. The internal ADB transport necessarily still
executes the command string produced by the native closed operation catalogue; that
private transport is not exposed to the WebView or plugin command API.

This closes the specific generic raw-shell plugin endpoint in the reviewed controller
and plugin registration path. It does **not** claim that every generic shell usage
elsewhere in the repository has been audited, nor does it replace the need for full
CI, dependency checks and physical Android TV regression testing. The branch remains
unverified until those checks pass.


### Post-removal verification checkpoint — 2026-12-11

The latest branch tree contains no path named for the removed `tv_shell` command.
The Android plugin now parses `TvCaptureArgs` for screenshots, and a source check
confirmed there are no remaining `TvShellArgs` references in `PhonePlugin.kt`.
The TV controller has no raw-shell bridge reference. The Rust command declaration,
desktop stub, mobile binding, plugin registration, request model and default permission
were also re-fetched after deletion and contain no legacy command registration.

A quote-escaping regression test was added for the native TV text-input policy. Neither
the TypeScript nor Kotlin tests have been executed. A local clone attempt could not
reach GitHub from this environment, and the GitHub Actions API still reports no run for
the current branch head; its only queued run targets an older commit. Thus compilation,
CI and real-TV behaviour remain unverified. Do not merge or publish an APK yet.
