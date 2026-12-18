# Silo Kids

A separate Silo app for a young child's tablet. It installs beside the Silo
phone app (`org.siloserver.silo.kids`), signs in to the same Silo server, and
shows only what the chosen child profile is allowed to see. The server decides
what a profile may watch; this app does not keep a second set of content rules.

It is built for tablets in landscape. Every screen is drawn on a stage 1280
units wide (`KidsStage`), so layouts keep their proportions on any tablet.

## What it does

Set-up, which a grown-up does once:

1. **Find the server.** Servers on the same Wi-Fi are listed; a typed address
   also works. A plain-HTTP address asks for consent first.
2. **Sign in.** The tablet shows a QR code and a code, like a TV. Scan the QR,
   or open Silo on a phone and choose "Sign in a TV". A username and password
   form is the fallback.
3. **Choose the child.** Only profiles marked "Kids profile" are offered, with
   their age rating and libraries shown read-only. A profile PIN is asked for
   when the profile has one.
4. **Set a grown-ups PIN,** choose how much watching a day allows, and choose
   whether to pin the app to the screen.

The child's side:

- **Home** is the first tab and mixes every library in rows: "Keep watching"
  (up to ten cards, with "Next" on a next episode), Favourites, the profile's
  own Home rows from the Silo server, "Quick ones" (shows with short episodes
  and short films), and a row for each section. Shows, Films, Songs, and
  Stories each have a tab with their own rows and everything A to Z.
- Tapping a row's name says it aloud and opens the whole row. Shows and films
  are round: the backdrop fills the circle and the logo sits whole on top, or
  the name in the app's own letters where the server has no logo. Lists that
  arrive without logos or backdrops (Favourites, search, A to Z) borrow them
  from the server's rows when the same show or film appears there. An episode
  in any row but Keep watching shows as its show's circle. Stories and songs
  are round covers. A small badge says which kind each is. A Keep watching
  card plays straight away, and its episodes are wide pictures with their
  number.
- **An item's own page** opens before a film, story or song plays: its
  backdrop, title (the film's logo when the server has one), how long it lasts,
  and a big Play button (Listen for a story). A film has no cover, as its
  backdrop is its picture; stories and songs keep theirs. Along the bottom,
  "More like this" shows round tiles: the rest of a film's box set first, the
  film after it marked "Next film", then what the server finds similar. When
  films need a grown-up, the PIN is asked for at this page's Play button.
- **Find** has big letter keys in A to Z order and shows results from the first
  letter. A microphone appears only when the tablet has an app that can listen.
- **A show's page** has the show's backdrop and logo across the top, with a
  line about it and a Play button that names the episode it starts. Below,
  four to a line, each episode's picture is shown whole with its number, its
  name and how long it is. A tick marks a watched episode; a yellow outline,
  progress bar and minutes left mark the one to carry on with.
- **The player** has three buttons (back ten seconds, pause, next episode), a
  row of stars for the time left, and a screen lock. Dragging the ball on the
  bar moves through the film and shows a picture of where it will land; a tap
  on the bar does nothing, so a stray finger cannot lose the place. Pictures
  appear while streaming, not for saved downloads. A part-watched film or
  episode offers "Carry on" or "From the start" on its page; "From the start"
  goes through the same grown-up check as "Carry on". The soundtrack is the
  one in the profile's language, or the tablet's, even when the file flags a
  dub as its default. When an episode ends,
  "What next?" offers the next episode, the same one again, or Home. Nothing
  plays by itself unless a grown-up turns that on.
- **Stories** are audiobooks, played through the audiobook player the phone
  uses, so the place is kept across devices. **Songs** play one at a time.

Watch limits are kept on the tablet, in minutes:

- A daily allowance drains the stars as it is used. An episode that is already
  playing may finish up to an overrun (10 minutes by default) past the limit.
  An episode that would run further than that does not start: while there is
  time left, "That one is too long for today" offers Quick ones or Home.
- Bedtime works the same way, against a start and end time.
- Films follow one of three rules. "Free to watch" (the default): no PIN and no
  stars, but they stop at bedtime. "Ask a grown-up": the PIN starts a film,
  which then uses no stars, and films show a padlock. "Use stars": like a show,
  and only when the film fits in what is left.
- Stories and songs do not use the allowance, but the goodnight screen blocks
  them too.

The rules live in `limits/WatchBudget.kt`, with a test for each one in
`WatchBudgetTest`.

The grown-ups' side opens by holding the padlock for three seconds and entering
the PIN:

- **Today**: minutes watched, what was watched, "Add 15 minutes", and "Done for
  today".
- **Screen time**: the daily allowance for weekdays and weekends, what one
  star is worth, the overrun, bedtime, and the films rule.
- **Home rows**: a list for Home and for each tab. Switch rows off and move
  them up or down. Rows from Silo come from the profile's Home and libraries on
  the server; new ones are added at the bottom, switched on. The order is kept
  on the tablet, as the phone app keeps its own.
- **Look**: the colour of the child's side: Blue, Pink, Purple, Green, Red, or
  Sea.
- **Playback**: playing the next episode by itself, the screen lock, the
  loudest volume, button sounds, spoken names, and which sections Home shows.
- **This tablet**: pinning, downloads, "Only show downloads", crash reports,
  the PIN, the child profile, and sign-out.
- **Crash reports**: off until a grown-up switches them on. Then a crash or
  stop sends a report with recent app logs to the family's Silo server without
  asking, and never to Silo's hosted collector. The grown-ups PIN stands in for
  the adult profile Silo's shared diagnostics expect, because this app only
  runs a child's profile (`device/KidsCrashReports.kt`). Turning them off
  deletes reports not yet sent. Reports show on the server under Client
  Diagnostics.
- **Downloads**: save episodes, films, and stories to the tablet. A search box
  narrows the list of titles. "Download size" offers the original file or, when
  the server converts downloads for this account, its smaller presets, with
  roughly how much an hour takes; it applies to new downloads. Each download
  shows a progress bar, and one that failed has "Try again". Home switches to
  the saved items by itself when the server can't be reached.

## Not checked on a tablet yet

The tests draw every screen and start the real dependency graph, but nothing
here has played video on a device. Check these on the tablet before relying on
them: playback and resuming, the limits stopping an episode, downloads and
offline play, pinning, and the volume cap. Songs are the least certain: the
other Silo Android clients have no music player to share, so a song is played
as a single item through the video player with the picture hidden.

## Amazon Fire tablets

- Fire tablets do not let an app replace the home screen, so "Use as the home
  screen" is hidden there. Pinning is what keeps a child in the app. It needs
  App Pinning turned on in the tablet's settings.
- A sideloaded app normally shows only in the adult profile, not inside an
  Amazon Kids child profile. Run Silo Kids from the adult profile, pinned.
- The APK carries 32-bit and 64-bit ARM code, so it installs on every Fire
  tablet that runs Fire OS 7 or later.

## Build and test

```sh
./gradlew :androidKidsApp:assembleDebug      # APK in build/outputs/apk/debug/
./gradlew :androidKidsApp:installDebug       # install on a connected tablet
./gradlew :androidKidsApp:testDebugUnitTest  # tests; screen pictures in build/screens/
./gradlew :androidKidsApp:lintDebug
```

`KidsDependencyGraphTest` starts the app's real dependency graph, so a missing
binding fails the build instead of crashing on the tablet. `SetupScreensTest`
and `KidsScreensTest` draw each screen at 1280x800dp and save a picture of it.

### A build to keep on a tablet

Android only installs an update over an app signed with the same key, and with
a version code that is not lower. A debug build is signed with a key that
differs on every machine, so give the build a key of your own:

```sh
export SILO_RELEASE_KEYSTORE=/path/to/silo-kids.keystore
export SILO_RELEASE_KEYSTORE_PASSWORD=…
export SILO_RELEASE_KEY_ALIAS=silo-kids
./gradlew :androidKidsApp:assembleRelease \
  -PsiloVersionName=0.1.0 \
  -PsiloVersionCode=$(( ($(date +%s) - 1767225600) / 60 ))
```

The version code is the number of minutes since the start of 2026, so a later
build always installs over an earlier one. The release build is shrunk by R8
and runs much faster than a debug build on a slow tablet. With the keystore
set, `assembleDebug` is signed with the same key, so a debug build can replace
a release build without losing the tablet's set-up. Keep the keystore out of
the repository.

The version name lives in `androidKidsApp/VERSION`. To release, change it
and push to `kids`. The `Silo Kids Build` workflow then publishes it: when no
`kids-v<VERSION>` release exists, it tests, builds and signs the APK, checks
the signer, and creates that release with the APK attached. It runs on each
push to `kids`, by hand, and every hour; the hourly run does nothing unless a
release is due. Pushes from some tools don't start workflows, so the hourly
check is what catches those, and it only runs while the workflow is on the
repository's default branch. Without the secrets `SILO_KIDS_KEYSTORE_BASE64`,
`SILO_KIDS_KEYSTORE_PASSWORD`, and `SILO_KIDS_KEY_ALIAS`, it only builds the
debug APK and keeps it as a workflow artifact.

### After merging upstream

Merge `Silo-Server/silo-android` main into `kids` to pick up shared changes.
Upstream regenerates the phone and TV dependency lockfiles when it updates
dependencies, but never `androidKidsApp/gradle.lockfile`, so the kids build
then fails with "Did not resolve … which is part of the dependency lock
state". Run the `Silo Kids Lockfile` workflow by hand on the branch: it runs
`./gradlew resolveAndLockAll --write-locks` and commits the kids lockfile.
Its commit doesn't start other workflows, so run `Silo Kids Build` by hand
afterwards.

### Updates

The grown-ups Tablet page checks the GitHub releases of
`sysmoon14/silo-android` each time it opens (at most every half hour), and
offers a newer version with an Install button. Releases come from the workflow
above. One published by hand needs:

- tag `kids-vX.Y.Z`, not a draft or pre-release;
- asset named `silo-kids-X.Y.Z-CODE.apk`, where `CODE` is the version code.

Silo Kids downloads the APK, refuses it unless it is Silo Kids with a higher
version code and the same signing key, and hands it to Android, which asks the
grown-up to confirm. The first time, Android also asks for permission to
install apps from Silo Kids. A pinned app can't show Android's prompts, so the
app unpins first; it pins again when the child's side next opens.

Amazon Kids child profiles can't install apps, so the button says to update
from a grown-up's profile instead. The app is shared between profiles, so that
updates the child's copy too. Debug builds don't update themselves. Build with
`-PsiloKidsUpdateRepo=owner/repo` to look somewhere else.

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
