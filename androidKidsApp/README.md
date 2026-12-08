# Silo Kids

A separate Silo app for a young child's tablet. It installs beside the Silo
phone app (`org.siloserver.silo.kids`), signs in to the same Silo server, and
shows only what the chosen child profile is allowed to see. The server decides
what a profile may watch; this app does not keep a second set of content rules.

It is built for tablets in landscape. Every screen is drawn on a stage 1280
units wide (`KidsStage`), so layouts keep their proportions on any tablet.

## What works today

Set-up, which a parent does once:

1. **Find the server.** Servers on the same Wi-Fi are listed; a typed address
   also works. A plain-HTTP address asks for consent first.
2. **Sign in.** The tablet shows a QR code and a code, like a TV. Scan the QR,
   or open Silo on a phone and choose "Sign in a TV". A username and password
   form is the fallback.
3. **Choose the child.** Only profiles marked "Kids profile" are offered, with
   their age rating and libraries shown read-only. A profile PIN is asked for
   when the profile has one.

Home is a placeholder until the next milestone.

## Build and test

```sh
./gradlew :androidKidsApp:assembleDebug      # APK in build/outputs/apk/debug/
./gradlew :androidKidsApp:installDebug       # install on a connected tablet
./gradlew :androidKidsApp:testDebugUnitTest  # tests; screen pictures in build/screens/
./gradlew :androidKidsApp:lintDebug
```

`KidsDependencyGraphTest` starts the app's real dependency graph, so a missing
binding fails the build instead of crashing on the tablet. `SetupScreensTest`
draws each screen at 1280x800dp and saves a picture of it.

The `Silo Kids Build` workflow runs the same tasks on each push to the `kids`
branch and keeps the APK as a workflow artifact.

## Conventions

- Each screen is a pair: `XScreen(viewModel)` wires state, and
  `XContent(state, callbacks)` draws it and can be rendered in a test.
- Navigation replaces the current screen rather than stacking, so Back never
  returns a child to set-up.
- Dialogs are drawn inside the stage (`KidsOverlay`), never as system dialogs.
- All user-facing text lives in `strings.xml`.

## Name

"Silo" is a trademark of the Silo project. This build is for private use. A
build shared with other people needs a different name or the project's
permission; see `TRADEMARK.md`.

Fonts: Fredoka and Nunito, under the SIL Open Font License (`licenses/`).
