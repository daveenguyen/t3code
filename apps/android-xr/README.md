# Orbit Workspace — Android XR prototype

An unofficial client for T3 Code, maintained in this fork. It uses the web client served by your
existing T3 installation; it does not run coding agents on the glasses. It has its own app identity
(`dev.daveenguyen.orbit`) and can coexist with the official Android app.

## Install and connect

Install the APK from this fork's **Android XR prototype** workflow, or build it below. The debug
APK is signed and self-contained: it needs no Metro server, Expo Go, or developer computer to launch.
With Android debugging enabled and the glasses connected:

```sh
adb install -r app-debug.apk
```

Open **Orbit Workspace**, choose **Connect**, and paste a browser pairing URL from your existing
T3 server. The glasses must be able to reach that server, for example using Tailscale. Use HTTPS
where available. Pairing, authentication, and agent permissions are handled by the existing web
client. This shell stores the server origin, not the pairing URL or its one-time secret.

Choose **Spatial** to enter Full Space. The conversation remains in the main panel, with a separate
preview/reference panel on its right. Use **Preview** to open a reachable URL, the system panel
handle to move it, and **Reset panels** to restore placement. **Single window** exits Full Space.
On non-XR devices the same app works in a normal window; **Show / hide preview** toggles a second
column. A preview's `localhost` means the glasses, not the computer running your server.

## Dictation

Open a conversation, tap **Dictate**, grant microphone access, speak, and tap **Stop**. Android's
speech service may also finish after a pause. Review the transcript, then choose **Insert into chat**.
This appends to the visible conversation's draft; it never presses Send. Send explicitly in the
chat when ready. **Type** opens the keyboard for corrections, and **Discard** clears the native draft.

Dictation uses the speech service configured in Android, which may process audio over the network.
If Aura has no compatible speech service, use the web client's existing voice configuration or
Android keyboard dictation. The native draft is retained across interruptions and app restarts.
An interrupted recognition keeps the latest partial text. Review it carefully before inserting.

## Build

Requires JDK 17 and the Android SDK (API 36). From this directory:

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`. The fork workflow runs the same checks
on an Ubuntu Android build host. Its development signing key is cached; if that cache is lost,
Android will require uninstalling an earlier differently signed build before installing the new one.
Uninstalling removes saved connections and drafts. This is a development build, not a Play release.

## Prototype boundaries

This first version uses native Jetpack XR panels around WebViews, rather than modifying the React
Native mobile client. The companion is a preview/reference browser, not a synchronized detached
code inspector. Existing web features stay inside the server-provided client. Popup links open
in the companion; third-party sign-in flows may require pairing directly instead. File picker,
downloads, and web camera permission prompts are not implemented in this shell. Web microphone
access is supported only for the connected main client, with Android microphone permission;
it requires a secure origin (HTTPS). Preview pages cannot access the microphone.

The native transcript insertion targets T3's visible editable composer and fails without discarding
the draft if no single editor is found. A changed conversation requires returning to the original
conversation before insertion. Upstream editor changes may require updating the adapter.

XR rendering, pointing, microphone behavior, and end-to-end pairing must be checked on actual
Android XR hardware. Compilation and unit tests do not establish Aura compatibility. The first
device pass should cover pairing, a complete dictated message, stop/cancel/background interruption,
preview navigation, Full Space/Home Space transitions, and relaunching with a saved connection.
