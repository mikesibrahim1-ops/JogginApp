# Handover: Joggin iPhone app (SwiftUI)
_Updated 2026-12-15 17:26, folder: C:\Users\INFINITI\Documents\Kiro\JogginApp - Claude\ios_

## Main goals
- End goal: a separate iPhone version of Joggin that matches the Android app and works with Android users (same Firebase project, same backup format, same invite links).
- 2026-12-13: Buddy Link ported in 4 stages + live web link (all on `ios-app`, CI green, 55 tests).
- 2026-12-15: Android features that were missing on iOS, each on its own stacked branch (below).

## Rules
- Each feature on its own branch; merge only after the user has tested and accepted it. Do NOT merge any iOS branch until the user has tried it on an iPhone.
- Strip metadata from every image before upload (the buddy picture is re-encoded to a 128 px JPEG for this reason).
- `GoogleService-Info.plist` stays out of the public repo (gitignored), like Android's `google-services.json`.
- Match Android wording (EN + Greek) and Firestore document shapes exactly; `../firestore.rules` is the authority. No rules were changed for iOS.
- Port Android's unit tests along with the logic, so both apps are checked against the same cases.
- Use they/them.

## Branch stack (each built on the one before; none merged)
`ios-app` → `ios-history-compare` → `ios-live-compare` → `ios-finish-summary` → `ios-hand-drawn` → `ios-pin-menu` → `ios-locate-zoom`

| Branch | Commit | What |
|---|---|---|
| ios-history-compare | d6abeae | `SameRoute.swift` (port of SameRoute.kt): 🥇/🥈 on History rows, "Same route" banner, gold/silver corner, earlier best dotted purple with Show/Hide (`show_old_route`). `Heights.swift` (heightColouring port) + ⛰ Height switch with key. `Views/RouteMapView.swift` shared map + full-screen map. |
| ios-live-compare | 6da3b9a | `SameRoute.Live` (LiveRouteCompare port): checked at each whole km in `RunTracker`, banner at the top of the Track map, spoken after the km cue. `RunTracker.history` closure is set in `JogginApp` so walk-together starts get it too. |
| ios-finish-summary | 3f84418 | `Views/SummaryView.swift` (SummaryScreen port) opens after Finish; new-medal sheet follows Done. No Steps row (iOS doesn't count steps). `HeightChart`, `CornerMedal`, `BuddyRouteLegend` are shared views. |
| ios-hand-drawn | 65a88f3 | `ManualRoute.swift` (RouteDraft/build/hitTest port) + `Views/RouteEditorView.swift` (MapReader). ✍️ button in the History toolbar; By hand badge, ≈ figures, purple banner, dashed purple line, Edit. Share text says not GPS tracked. `RouteStore.saveManual` keeps date order. |
| ios-pin-menu | a3f175a | Tap a buddy's picture on the Track map → bubble: name, "updated N min ago", 🤝 invite (`walk.invite`, says why when blocked), 💪 cheer. Map tap closes it; results show as a 2.5 s note. |
| ios-locate-zoom | 4dce946 | Own locate button replaces `MapUserLocationButton`. First fix + locate → about 400 m across (≈ Android zoom 18); follows at the current zoom until the map is moved by hand. |

Tests added: `SameRouteTests.swift` (Android SameRouteTest cases + live compare + height colours + spoken text), `ManualRouteTests.swift` (Android ManualRouteTest cases incl. "counts for nothing" and backup round trip).

## Differences from Android (on purpose)
- Hand-drawn routes: tap sets the start and adds points, drag moves a point, tap the line inserts a point once finished (Android uses press-and-hold). The ✍️ button is in History, not on the Track map. Edit keeps the route id (Android makes a new id to refresh its map-picture cache; iOS has none).
- Summary: no Steps row.
- Live compare: the iOS "types" for a walk use distance / elapsed time for the walk→run check (Android averages point speeds).

## What failed
- CI 2026-12-15: `macos-26` jobs queued 15+ minutes; run 49593228154 was never given a machine ("The job was not acquired by Runner of type hosted"). Not a code fault. While queued, older runs were cancelled and the newest stacked branch pushed, so one run covers the whole stack.
- Earlier (still worth knowing): duplicate string names break the build (check `Strings.swift` and `Buddy/BuddyStrings.swift` first); `Section("title") {} footer: {}` doesn't exist; an enum named `ShareLink` hides SwiftUI's; a `reduce` inside `Float(...)` stalled the type checker.

## What's left over
- CI result for the stack is pending: run 49600536218 (`ios-locate-zoom`, macos-26) was in progress at 17:26. Nothing from 2026-12-15 has compiled yet, so expect possible small build errors (MapKit `MapReader`/`MapProxy.convert`, `onMapCameraChange`, map content builders).
- Branch `ci-macos-15` (6176dcd, off ios-locate-zoom): test of running CI on `macos-15` with Xcode 26 selected (`xcode-select` the newest `/Applications/Xcode_26*.app`). If it passes and starts faster, move that workflow change onto the stack; if Xcode 26 isn't there, stay on macos-26.
- Nothing that talks to Firebase has been tested (CI has no plist). Nothing has run on a real iPhone.
- Not on iOS yet: push alerts (need an APNs key from a paid Apple Developer account), https universal links (need paid account + associated domains), step counting, Android's buddy-focus zoom.
- Waiting on the user: Apple Developer account (~£79/yr) or a Mac with Xcode, to run on an iPhone.

## What's next
1. Read the CI results: `gh run list --workflow "iOS build" --limit 4`, then `gh run view <id> --log | Select-String ' error:|Executed \d+ tests, with|TEST '`. Fix build errors on the lowest branch they belong to and rebase the branches above, or fix on the top branch if simpler (say which).
2. Decide macos-15 vs macos-26 from the `ci-macos-15` run.
3. When the user has an Apple Developer account: add `GoogleService-Info.plist` as a CI secret, sign, TestFlight, then test with an Android phone (add by code, invite link, share switch, cheer, walk together, multiwalk, username search, picture, web link, pin bubble, same-route banner on a repeated walk, hand-drawn route).
4. Merge the stack only after the user has tried it and accepted it.

## Key files and commands
- Repo: `C:\Users\INFINITI\Documents\Kiro\JogginApp - Claude`; iOS code in `ios/Joggin/` (Buddy code in `ios/Joggin/Buddy/`, screens in `ios/Joggin/Views/`), tests in `ios/JogginTests/`, XcodeGen spec `ios/project.yml` (no .xcodeproj committed; new files are picked up by folder).
- Android sources ported from (`app/src/main/java/com/example/joggingapp/`): `SameRoute.kt`, `SameRouteViews.kt`, `Elevation.kt`, `ManualRoute.kt`, `RouteEditorScreen.kt`, `MarkerBubble.kt`, `MainActivity.kt` (SummaryScreen, RouteMap, buddy actions), `ForegroundLocationService.kt` (per-km compare), `Strings.kt`; Buddy Link from `FirebaseBuddyRepository.kt`, `BuddyLinkController.kt`, `RunTogether.kt`, `Usernames.kt`, `BuddyInvite.kt`.
- Firebase: project `joggin-a69a7`, iOS app "Joggin (iPhone)" `1:458512506238:ios:9bf73d5a2ffb0e507c272f`, bundle `uk.mariasmarket.joggin`. Config kept locally at `ios/Joggin/GoogleService-Info.plist` (gitignored).
- CI: workflow "iOS build" (`.github/workflows/ios.yml`), runs on pushes touching `ios/**`; full log artifact `ios-build-log`. Add `[skip ci]` to a commit message to skip a run (used for this note).
- Version: MARKETING_VERSION 0.2.
- Memory: `C:\Users\INFINITI\.claude\projects\C--Users-INFINITI\memory\joggin-ios-app.md`.
