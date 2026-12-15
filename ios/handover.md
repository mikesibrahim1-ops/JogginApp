# Handover: Joggin iPhone app (SwiftUI)
_Written 2026-12-15 23:08, folder: C:\Users\INFINITI\Documents\Kiro\JogginApp - Claude\ios_

## Main goals
- End goal: a separate iPhone version of Joggin that matches the Android app and works with Android users (same Firebase project, same backup format, same invite links).
- 2026-12-13: Buddy Link ported in 4 stages + live web link (all on `ios-app`, CI green, 55 tests).
- 2026-12-15: Android features that were missing on iOS, each on its own stacked branch (below). Every Android alert now has an iOS version, except push to a fully closed app.
- 2026-12-15 evening: a string-by-string comparison with Android `Strings.kt` found no more missing features (the leftovers are on purpose, see Differences). **The port is feature-complete; the whole stack builds and passes 98 tests. Next is a real iPhone.**
- 2026-12-15 late, this session's goal: test on an iPhone WITHOUT paying yet. User chose the free route: CI makes an unsigned .ipa, the user signs and installs it with Sideloadly (Windows) and a free Apple ID. The paid Apple Developer account (£79/yr) is postponed until TestFlight, closed-app push or the App Store is wanted.

## Rules
- Each feature on its own branch; merge only after the user has tested and accepted it. Do NOT merge any iOS branch until the user has tried it on an iPhone.
- Strip metadata from every image before upload (the buddy picture is re-encoded to a 128 px JPEG for this reason).
- `GoogleService-Info.plist` stays out of the public repo (gitignored), like Android's `google-services.json`.
- Match Android wording (EN + Greek) and Firestore document shapes exactly; `../firestore.rules` is the authority. No rules were changed for iOS.
- Port Android's unit tests along with the logic, so both apps are checked against the same cases.
- Ask before anything outward-facing or paid (Firebase Blaze, deploying Cloud Functions, Apple account).
- Use they/them.
- Never type the user's Apple ID password, pay, or accept Apple terms for them; they do sign-in, payment and Sideloadly sign-in themselves. Downloading Sideloadly is theirs to do too.

## What we tried
### Branch stack (each built on the one before; none merged, all pushed)
`ios-app` → `ios-history-compare` → `ios-live-compare` → `ios-finish-summary` → `ios-hand-drawn` → `ios-pin-menu` → `ios-locate-zoom` → `ios-steps` → `ios-local-alerts` → `ios-unlinked-online-alerts` → `ios-medal-alert` → `ios-buddy-focus` → `ios-universal-links` → `ios-themes` → `ios-share-map` → `ios-target-rings` → `ios-medals-screen` → `ios-buddy-page` → `ios-welcome` → `ios-save-battery` → `ios-history-sort-clear` → `ios-eyes-on-you` → `ios-height-range` → `ios-targets-extras` → `ios-share-route` → `ios-about-privacy` → `ios-buddy-status` → `ios-installable` (top)

| Branch | Commit | What |
|---|---|---|
| ios-history-compare | d6abeae | `SameRoute.swift` (port of SameRoute.kt): 🥇/🥈 on History rows, "Same route" banner, gold/silver corner, earlier best dotted purple with Show/Hide (`show_old_route`). `Heights.swift` (heightColouring port) + ⛰ Height switch with key. `Views/RouteMapView.swift` shared map + full-screen map. |
| ios-live-compare | 6da3b9a | `SameRoute.Live` (LiveRouteCompare port): checked at each whole km in `RunTracker`, banner at the top of the Track map, spoken after the km cue. `RunTracker.history` closure is set in `JogginApp` so walk-together starts get it too. |
| ios-finish-summary | 3f84418 | `Views/SummaryView.swift` (SummaryScreen port) opens after Finish; new-medal sheet follows Done. `HeightChart`, `CornerMedal`, `BuddyRouteLegend` are shared views. |
| ios-hand-drawn | 65a88f3 | `ManualRoute.swift` (RouteDraft/build/hitTest port) + `Views/RouteEditorView.swift` (MapReader). ✍️ button in the History toolbar; By hand badge, ≈ figures, purple banner, dashed purple line, Edit. Share text says not GPS tracked. `RouteStore.saveManual` keeps date order. |
| ios-pin-menu | a3f175a | Tap a buddy's picture on the Track map → bubble: name, "updated N min ago", 🤝 invite (`walk.invite`, says why when blocked), 💪 cheer. Map tap closes it; results show as a 2.5 s note. |
| ios-locate-zoom | 4dce946 | Own locate button replaces `MapUserLocationButton`. First fix + locate → about 400 m across (≈ Android zoom 18); follows at the current zoom until the map is moved by hand. |
| ios-steps | fec4282 | `CMPedometer` in `RunTracker` (counts banked across pauses), 👟 on the Track card, Steps row on the summary and detail, "Most steps" record, steps in share text. Motion permission text updated. |
| ios-local-alerts | 3654b7a | `LocalAlerts.swift`: local notifications only while the app is not active: buddy request, accepted, cheer, walk invite, walk accepted, quiet "location shared". Lock-screen placeholder when previews are hidden. |
| ios-unlinked-online-alerts | 928eb98 | `Buddy/BuddyTransitions.swift` (pure port of BuddyTransitions.kt + its tests) now decides all buddy alerts: re-requests within the cap, phone-side limit of 2 alerts per request per 24 h (UserDefaults `buddy_request_alert_log`), accepted waits 3 s for the name, new "Buddy unlinked" and "Buddy online". `BuddyLink.reqCount` added. |
| ios-medal-alert | e0e05b8 | `MedalWatch.swift`: "Achievement unlocked 🏅" per newly earned medal after any change to saved activities (first look after launch is silent; Finish-sheet medals skipped). Shows as a banner even in the foreground; tap opens that medal on the Medals tab (TabView now has tags, Medals = 3). It is the app's only `UNUserNotificationCenter` delegate. Permission is asked at the first medal. |
| ios-buddy-focus | a09a11e | Buddy-focus zoom (Android BuddyFocusBus): tapping a "Buddy online" alert (userInfo `buddyId`) or **Show on map** in a live buddy's ⋯ menu → `MedalWatch.focusBuddy(id)` → Track tab, about 1.6 km across (Android zoom 16) on that buddy, follows them as they move until the map is moved by hand or locate is tapped. Despite its name, `MedalWatch` now routes all notification taps. |
| ios-universal-links | 2deb459 | Prepared, NOT working yet. `Joggin/Joggin.entitlements` (`applinks:joggin-a69a7.web.app`, set by `CODE_SIGN_ENTITLEMENTS` in `project.yml`); `onOpenURL` already parses the https invite. `ios/apple-app-site-association.template` (path `/buddy` with an `id`), `firebase.json` serves it as JSON. `firebase-hosting/public/buddy/index.html`: on iPhone the button opens `joggin://` directly (Safari has no `intent://`). Hosting NOT deployed. |
| ios-themes | 0d4dd7f | `Theme.swift`: 4 app themes (key `app_theme`, Forest default, Android hex colours) as the app tint and Start button; route colour (`route_colour`, 6 colours) for the live line; light/dark/system. Options "🎨 App Theme". |
| ios-share-map | a707bdf | `RouteShare.swift`: share text with a 600x400 map picture (MKMapSnapshotter; dashed + purple banner for hand-drawn), switch `share_with_map` in Options. Counts as shared only when actually sent. |
| ios-target-rings | bfb7126 | `Views/TargetRingsView.swift`: up to 3 target rings above Start (`show_target_rings`), tap opens Targets. |
| ios-medals-screen | c213c4a | Medals screen like Android: motivation line, progress, completed strip, category + sort chips, level dots, levels sheet (`Medals.ladder`). |
| ios-buddy-page | ea58c36 | `Views/BuddyPageView.swift`: member since, buddies since, done together, last 5 together (`RunTogether.runsWith`). Opened from a row on each buddy card. |
| ios-welcome | 2b780aa | `Views/WelcomeView.swift`: name card on first open (can't be skipped), 3 s "Welcome, name" pill later; "👤 My Profile" name field in Options. |
| ios-save-battery | ad12ee3 | `Views/BatterySaverView.swift`: Save battery chip (`battery_saver`): screen dims after 15 s of no touch while running, buddy position every 30 s (`LiveWriteGate`). |
| ios-history-sort-clear | d3de7ff | History ⋯ menu: Newest/Oldest (`history_newest_first`), Clear all runs (with a confirm). |
| ios-eyes-on-you | 68ee8b2 | 👁 pill on Track when a buddy can see me (`BuddyService.hasWatchers`); tap opens Buddies. |
| ios-height-range | 11ba6bb | Height graph: "Lowest x, highest y from the start", dashed "Start height" line, touch-and-drag shows height + km. |
| ios-targets-extras | 384a19d | Completed targets grouped by Day/Week/Month (`Targets.groupCompleted` + test); "Add another" / "Save N targets" in the new-target sheet. |
| ios-share-route | 05f35df | "Share my route" switch (Ping/Route) on the Buddies tab with consent prompt, kept until switched off or data deleted (`buddy_share_route`), "Route sharing is on" reminder on each Buddy Link enable. Trail points only while recording. Live buddies in Route mode drawn purple on the Track map (`BuddyLiveRoute.currentSegment`, 30 min gap, tests ported), "Show history" on the buddy page. A walk together no longer switches the user's own Route off. |
| ios-about-privacy | dabdc7b | "Your data" card matches Android V1.80 (3 points, delete line); "👋 About me". |
| ios-buddy-status | 23bf1e2 | Buddy status line like Android: Online · sharing (green), Offline, You're not sharing with them, Not sharing with you yet. "Walking and running" under the stats badge switch. |
| ios-installable | 732bc5d | CI also builds a Release app for real iPhones, unsigned, with `CODE_SIGN_ENTITLEMENTS=""` (a free Apple ID can't sign Associated Domains), zipped as `Joggin-unsigned.ipa`, artifact `Joggin-unsigned-ipa` (14 days); its log is `ios/ipa.log` in `ios-build-log`. `ios/tools/Add-FirebasePlist.ps1 -Ipa <file>` adds the gitignored `ios/Joggin/GoogleService-Info.plist` into `Payload/Joggin.app/` and writes `Joggin.ipa` next to it (tested on a dummy zip only). Also removed a doubled `CODE_SIGN_ENTITLEMENTS` line in `project.yml`. |

Tests added 12-15: `SameRouteTests`, `ManualRouteTests`, `BuddyTransitionsTests`, steps in `RunStatsTests`, medal transitions + `testLadder` in `MedalsTests`, `runsWith` + `BuddyLiveRoute` segment cases in `RunTogetherTests`, `testGroupCompletedByDayAndMonth` in `TargetsTests`.

How missing features were found: every name in Android `Strings.kt` checked against the iOS sources; names missing on iOS were looked up one by one. The ones left are on purpose (below) or exist on iOS under another name (run-together, exercise types, tiers).

### Differences from Android (on purpose)
- Hand-drawn routes: tap sets the start and adds points, drag moves a point, tap the line inserts a point once finished (Android uses press-and-hold). The ✍️ button is in History, not on the Track map. Edit keeps the route id.
- Live compare: the iOS "types" for a walk use distance / elapsed time for the walk→run check (Android averages point speeds).
- Buddy focus stops following when the map is moved by hand (Android keeps re-centring on the buddy, which looked unintended).
- Clear all runs asks first (Android clears at once). Route colour is remembered (Android forgets it). The share map switch lives in Options. The buddy page shows stats only (actions stay on the card). No separate local profile photo (the buddy picture is used). Save battery text has no notification line.
- Not ported (Android-only or not needed): power/battery-optimisation warning, update check, notification channels, Share App (no App Store link yet), diagnostics log, the "no GPS data / timer-based" map placeholder.
- Buddy alerts are posted only when the app isn't on screen (the in-app banners/alerts cover the foreground). iOS can't force alerts hidden on the lock screen; it shows the placeholder only when the user's previews setting hides them.

### CI results
- **Pending: run 49670268851 on `ios-installable`** (tests + the new unsigned .ipa step), still queued at 23:07. The .ipa step has never run yet: not tested.
- Last green: whole stack up to `ios-buddy-status`, run 49613674908, 98 tests, 2026-12-15 18:39.
- Green up to `ios-local-alerts`: run 49603925772, 78 tests (covers everything from ios-app to ios-local-alerts).
- `ci-macos-15` (6176dcd): macos-15 + Xcode 26 PASSED (run 49602064063, 77 tests). Kept as a fallback; the stack stays on macos-26.
- Green up to `ios-universal-links`: run 49608737812, 88 tests.
- Run 49613674908 was started by hand (`gh workflow run`) because the top commit is this note with `[skip ci]`.

## What failed
- CI 2026-12-15: macOS runners often queue 5-15 min; run 49593228154 was never given a machine ("not acquired by Runner"). Not a code fault. Pattern used: cancel the queued run and push the newest stacked branch so one run covers the stack (cancelled runs show as "failed" in watchers).
- 12-15 small slips, fixed before CI: `tracker.state == .recording` (the states are idle/running/paused); an invented Midnight accent (Android's is C9A7F0); a bad text replace added a stray line to `RunTogether.swift` (reverted with `git checkout`).
- Editing tip (Windows): some files are CRLF and some LF; replace text after matching the file's line endings. Don't name a PowerShell helper `R` (built-in alias for Invoke-History).
- A run on a branch whose top commit has `[skip ci]` never starts: use `gh workflow run "iOS build" --ref <branch>`.
- Earlier (still worth knowing): duplicate string names break the build (check `Strings.swift` and `Buddy/BuddyStrings.swift` first); `Section("title") {} footer: {}` doesn't exist; an enum named `ShareLink` hides SwiftUI's; a `reduce` inside `Float(...)` stalled the type checker.

## What's left over
- Nothing that talks to Firebase has been tested (CI has no plist). Nothing has run on a real iPhone.
- Push to a fully closed app: NO Cloud Functions are deployed on `joggin-a69a7` (`firebase functions:list` is empty), so Android doesn't have it either. Needs the Blaze plan + deploy (user's decision), an APNs key (paid Apple account), and an `apns` alert block in `functions/index.js` (it sends data-only messages today) plus FCM on iOS.
- Universal links need, once there is a paid Apple account: put the real Team ID in place of `TEAMID` in `ios/apple-app-site-association.template`, copy it to `firebase-hosting/public/.well-known/apple-app-site-association` (no extension), then deploy hosting (ask the user first; live site). A free Apple ID cannot sign the associated-domains entitlement: remove the `CODE_SIGN_ENTITLEMENTS` line for a free-account build.
- Android `assetlinks.json`: branch `play-assetlinks` (off main, 445b161, pushed, NOT deployed) adds the Play build `uk.mariasmarket.joggin` with the debug key (24:0D…) and the upload key `joggin-release.jks` (45:60…), checked with keytool. Still missing: Google's Play app-signing SHA-256 (Play Console > Test and release > App integrity > App signing). On 12-15 Play Console only said "Complete account verifications to create apps", so no app and no key exist yet. Add it after the app is created and the first AAB uploaded; then deploy hosting (ask first).
- Waiting on the user: install Sideloadly + Apple Devices (or iTunes) on the laptop, have an iPhone to plug in, and an Apple ID (a spare one is safer). The paid Apple Developer account is optional for now.
- Free Apple ID limits: the app expires after 7 days (reinstall from Sideloadly), max 3 sideloaded apps; no closed-app push, no universal links. If Sideloadly complains about the bundle id `uk.mariasmarket.joggin`, let it change the id (Firebase may then warn but should work: not tested).
- Browser: a Brave tab was left open on https://developer.apple.com/programs/enroll/ at the user's request.

## What's next
1. Read run 49670268851: `gh run view 49670268851 --log | Select-String ' error:|Executed \d+ tests, with|TEST |BUILD |Joggin-unsigned.ipa'`. If the .ipa step fails, read `ios/ipa.log` in the `ios-build-log` artifact and fix it on `ios-installable`.
2. When green: `gh run download 49670268851 -n Joggin-unsigned-ipa -D $HOME\Downloads\joggin-ipa`, then `.\ios\tools\Add-FirebasePlist.ps1 -Ipa $HOME\Downloads\joggin-ipa\Joggin-unsigned.ipa` → `Joggin.ipa`.
3. User installs it with Sideloadly (iPhone on USB, their Apple ID), trusts the developer under Settings > General > VPN & Device Management, turns on Developer Mode (Settings > Privacy & Security), opens Joggin and grants location + motion.
4. Test with an Android phone (list in step 6), noting anything that differs from Android.
5. After any new change, read the newest CI result (push the top branch first; start a run by hand if the top commit says `[skip ci]`): `gh run list --workflow "iOS build" --limit 3`, then `gh run view <id> --log | Select-String ' error:|Executed \d+ tests, with|TEST '`. Fix any build error on the top branch (say which).
6. Later, if the user buys an Apple Developer account: add `GoogleService-Info.plist` as a CI secret, sign, TestFlight. Things to test on the phone (either route): (add by code, invite link, share switch, cheer, walk together, multiwalk, username search, picture, web link, pin bubble, same-route banner on a repeated walk, hand-drawn route, steps, each alert with the app in the background, tapping "Buddy online" and Show on map, an https invite link from Messages once universal links are live, themes, share picture, target rings, medal levels, buddy page, welcome card, save battery dimming, height graph scrub, grouped targets, Share my route both ways with the purple line, buddy status lines).
7. Merge the stack only after the user has tried it and accepted it.

## Key files and commands
- Repo: `C:\Users\INFINITI\Documents\Kiro\JogginApp - Claude`; iOS code in `ios/Joggin/` (Buddy code in `ios/Joggin/Buddy/`, screens in `ios/Joggin/Views/`), tests in `ios/JogginTests/`, XcodeGen spec `ios/project.yml` (no .xcodeproj committed; new files are picked up by folder).
- Android sources ported from (`app/src/main/java/com/example/joggingapp/`): `SameRoute.kt`, `SameRouteViews.kt`, `Elevation.kt`, `ManualRoute.kt`, `RouteEditorScreen.kt`, `MarkerBubble.kt`, `MainActivity.kt` (SummaryScreen, RouteMap, buddy actions, step counter, achievement alerts), `ForegroundLocationService.kt` (per-km compare), `BuddyNotifier.kt`, `BuddyTransitions.kt`, `AchievementTransitions.kt`, `Strings.kt`, `AchievementsScreen.kt` (medals screen, grouped targets), `ExerciseTargetsScreen.kt`, `ElevationGraph` (height range), `BuddyLiveRoute.kt` (current segment), `BuddyLinkSection.kt` (share-mode switch, dialogs), `BuddyPage.kt`, theme colours from `ui/theme`; Buddy Link from `FirebaseBuddyRepository.kt`, `BuddyLinkController.kt`, `RunTogether.kt`, `Usernames.kt`, `BuddyInvite.kt`.
- Firebase: project `joggin-a69a7`, iOS app "Joggin (iPhone)" `1:458512506238:ios:9bf73d5a2ffb0e507c272f`, bundle `uk.mariasmarket.joggin`. Config kept locally at `ios/Joggin/GoogleService-Info.plist` (gitignored).
- CI: workflow "iOS build" (`.github/workflows/ios.yml`), runs on pushes touching `ios/**`; full log artifact `ios-build-log`. `[skip ci]` in a commit message skips a run (used for this note); `gh workflow run "iOS build" --ref <branch>` starts one by hand.
- Installable app: artifact `Joggin-unsigned-ipa` from the iOS build; local script `ios/tools/Add-FirebasePlist.ps1`; Sideloadly: sideloadly.io (user downloads it).
- Version: MARKETING_VERSION 0.2.
- Memory: `C:\Users\INFINITI\.claude\projects\C--Users-INFINITI\memory\joggin-ios-app.md`.
