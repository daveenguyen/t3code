# Orbit Native — Android XR build

This fork adds an XR presentation mode to the existing React Native Android app. It is separate
from the earlier `apps/android-xr` WebView prototype. The package is
`dev.daveenguyen.orbitnative`, so it installs alongside both that prototype and the official app.

## Use

Connect or pair through the mobile app's existing environment setup. On Android XR, choose
**Open spatial workspace** above the workspace. Open a thread, then its files or changes. The
conversation stays in the center while the selected file or diff appears in the right panel.
Opening a thread preview adds a left panel. Both inspectors use the same navigation, permissions,
connection runtime, and thread state as the conversation. Use the system panel handle to move
an inspector. **Exit spatial workspace** returns to the normal Android layout.

On XR devices the composer has a prominent **Dictate a prompt** action. Tap it to start, then
**Stop dictation and review**. The existing transcription session inserts the text into the
conversation draft; sending remains a separate action. Configure a supported transcription
destination in the mobile app's Voice settings. Automatic focus after opening files or quoting
messages is suppressed on XR; tap the editor when you want the keyboard.

## Build and delivery

The `Android XR native client` workflow generates the Expo Android project and builds a bundled,
signed ARM64 release APK. It needs no Metro server. Its public T3 Connect configuration comes from
the hosted client; no account token is embedded. OTA updates are disabled so an upstream mobile
update cannot replace this fork's JavaScript without its matching native XR module.

To build locally with the repository's Node/pnpm versions, JDK 17, and Android SDK:

```sh
APP_VARIANT=preview T3CODE_ANDROID_XR=1 T3CODE_MOBILE_UPDATES_ENABLED=0 pnpm exec expo prebuild --platform android --no-install
cd android
./gradlew :app:assembleRelease -PreactNativeArchitectures=arm64-v8a --max-workers=2
```

Run the prebuild command from `apps/mobile`. Configure the public relay/Clerk values in the
repository environment if testing T3 Connect locally; direct pairing also remains available.
The workflow caches its development signing key. Losing that key requires uninstalling the old
fork before installing a differently signed build, which deletes local connections and drafts.

## Verification boundaries

Aura successfully displayed separate panels in the earlier prototype, as reported by the user.
This React Native panel host also needs a hardware pass: pointing/tapping, scrolling code, opening
and closing previews, switching threads, dictation review, T3 Connect sign-in, and returning to
Home Space. Static checks and compilation do not establish those runtime behaviors.

The XR view uses a React root touch dispatcher, following React Native's modal-host contract,
while keeping children in the original React tree. Fixed Yoga dimensions match the panel's pixel
dimensions. The inspector context reports the spatial pane as visible without allocating its
width inside the main window; otherwise preview components suppress their content as offscreen.
