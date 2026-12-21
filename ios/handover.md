# Handover: Joggin iPhone app (SwiftUI)
_Updated 2026-12-21, folder: C:\Users\INFINITII\Documents\Kiro\JogginApp - Claude\ios (older notes below spell the user folder `INFINITI`; the real paths are under `INFINITII`)_

## Main goals
- **2026-12-19, current goal: get Joggin to a REMOTE tester through TestFlight.** The user was offered free alternatives and chose TestFlight (paid Apple Developer account, £79/yr). **Apple approved build 0.2 for beta testing (seen 12-21) and the `Friends` public link is on, limit 2. Next: What's next, step 7.**
- End goal: a separate iPhone version of Joggin that matches the Android app and works with Android users (same Firebase project, same backup format, same invite links).
- 2026-12-13: Buddy Link ported in 4 stages + live web link (all on `ios-app`, CI green, 55 tests).
- 2026-12-15: Android features that were missing on iOS, each on its own stacked branch (below). Every Android alert now has an iOS version, except push to a fully closed app.
- 2026-12-15 evening: a string-by-string comparison with Android `Strings.kt` found no more missing features (the leftovers are on purpose, see Differences). **The port is feature-complete; the whole stack builds and passes 98 tests. Next is a real iPhone.**
- 2026-12-18 (free route, now optional): get the laptop ready to put Joggin on an iPhone. DONE: `Joggin.ipa`, iTunes, Apple USB support, iCloud and Sideloadly are all in place. Waiting on the user: restart the laptop, plug in an iPhone, sideload.
- 2026-12-15 late (replaced by TestFlight on 12-19): test on an iPhone WITHOUT paying yet. User chose the free route: CI makes an unsigned .ipa, the user signs and installs it with Sideloadly (Windows) and a free Apple ID. The paid Apple Developer account (£79/yr) is postponed until TestFlight, closed-app push or the App Store is wanted.

- **2026-12-20: the app ID changed to `uk.joggin.app`** (it had the name of the user's separate Maria's Market project in it). iPhone: branch `ios-app-id`, on top of `ios-testflight`. Google Play: branch `play-app-id`, on top of `play-assetlinks`. DONE 12-20: both apps registered in Firebase, local config files and the GitHub secret replaced, iPhone build green (run 50642734113, commit 206af8c, 98 tests), Play bundle rebuilt. Builds made before this have the old ID. The old Firebase apps were left in place.

## Rules
- **Joggin and Maria's Market are two separate projects: never mix their names, IDs or accounts.**
- Each feature on its own branch; merge only after the user has tested and accepted it. Do NOT merge any iOS branch until the user has tried it on an iPhone.
- Strip metadata from every image before upload (the buddy picture is re-encoded to a 128 px JPEG for this reason).
- `GoogleService-Info.plist` stays out of the public repo (gitignored), like Android's `google-services.json`.
- Match Android wording (EN + Greek) and Firestore document shapes exactly; `../firestore.rules` is the authority. No rules were changed for iOS.
- Port Android's unit tests along with the logic, so both apps are checked against the same cases.
- Ask before anything outward-facing or paid (Firebase Blaze, deploying Cloud Functions, Apple account).
- Use they/them.
- Never type the user's Apple ID password, pay, or accept Apple terms for them; they do sign-in, payment and Sideloadly sign-in themselves. (Sideloadly was downloaded and installed by Claude on 12-18 at the user's request.)
- Testers are hand-picked only: the user is not comfortable with random people having the app. Changed 2026-12-20: the user wants to forward a TestFlight link from their phone, so use the public link with the tester limit set to the exact number of people, then turn it off once they have joined.

## What we tried
### Branch stack (each built on the one before; none merged, all pushed)
`ios-app` → `ios-history-compare` → `ios-live-compare` → `ios-finish-summary` → `ios-hand-drawn` → `ios-pin-menu` → `ios-locate-zoom` → `ios-steps` → `ios-local-alerts` → `ios-unlinked-online-alerts` → `ios-medal-alert` → `ios-buddy-focus` → `ios-universal-links` → `ios-themes` → `ios-share-map` → `ios-target-rings` → `ios-medals-screen` → `ios-buddy-page` → `ios-welcome` → `ios-save-battery` → `ios-history-sort-clear` → `ios-eyes-on-you` → `ios-height-range` → `ios-targets-extras` → `ios-share-route` → `ios-about-privacy` → `ios-buddy-status` → `ios-installable` → `ios-testflight` → `ios-app-id` (top)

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
| ios-testflight | 633d1ce | `.github/workflows/testflight.yml`: starts on a pushed `testflight-*` tag (the manual button would need the file on `main`). Archives unsigned, signs at export with an App Store Connect API key, checks the signature, uploads with altool. Build number = run number.attempt. No entitlements, so universal links are off. Never keeps the signed .ipa as an artifact (public repo, holds the Firebase config). `ios/TESTFLIGHT.md`: one-time Apple steps, the 5 secrets, how to upload. `Assets.xcassets` app icon (there was none), upscaled from Android's 192 px icon, so slightly soft; no larger original found. `PrivacyInfo.xcprivacy` (UserDefaults, CA92.1). `ios.yml`: ignores tags, and fails if the icon or privacy manifest is missing from the built app. |

Tests added 12-15: `SameRouteTests`, `ManualRouteTests`, `BuddyTransitionsTests`, steps in `RunStatsTests`, medal transitions + `testLadder` in `MedalsTests`, `runsWith` + `BuddyLiveRoute` segment cases in `RunTogetherTests`, `testGroupCompletedByDayAndMonth` in `TargetsTests`.

How missing features were found: every name in Android `Strings.kt` checked against the iOS sources; names missing on iOS were looked up one by one. The ones left are on purpose (below) or exist on iOS under another name (run-together, exercise types, tiers).

### Differences from Android (on purpose)
- Hand-drawn routes: tap sets the start and adds points, drag moves a point, tap the line inserts a point once finished (Android uses press-and-hold). The ✍️ button is in History, not on the Track map. Edit keeps the route id.
- Live compare: the iOS "types" for a walk use distance / elapsed time for the walk→run check (Android averages point speeds).
- Buddy focus stops following when the map is moved by hand (Android keeps re-centring on the buddy, which looked unintended).
- Clear all runs asks first (Android clears at once). Route colour is remembered (Android forgets it). The share map switch lives in Options. The buddy page shows stats only (actions stay on the card). No separate local profile photo (the buddy picture is used). Save battery text has no notification line.
- Not ported (Android-only or not needed): power/battery-optimisation warning, update check, notification channels, Share App (no App Store link yet), diagnostics log, the "no GPS data / timer-based" map placeholder.
- Buddy alerts are posted only when the app isn't on screen (the in-app banners/alerts cover the foreground). iOS can't force alerts hidden on the lock screen; it shows the placeholder only when the user's previews setting hides them.

### Laptop set-up for sideloading (2026-12-18)
- Downloaded the CI artifact again and added the Firebase plist: `C:\Users\INFINITI\Downloads\Joggin-iPhone\Joggin.ipa` (8,365,155 bytes, plist checked inside). Same CI run as the 12-15 copy in `Downloads\joggin-ipa\`, so either works; the user was given the `Joggin-iPhone` path.
- iTunes 12.13.12.3: `winget install --id Apple.iTunes --exact --source winget`.
- Apple Mobile Device Support 20.0.1.47: unpacked from the same iTunes installer (`/extract`) and its msi run as admin. Service "Apple Mobile Device Service" is Running.
- iCloud 7.21.0.23 (Apple's web version, linked from sideloadly.io): unpacked, then AppleApplicationSupport (32 + 64), Bonjour64 and iCloud64 msi installed. iCloud64 returned 3010 = restart needed. Apple Software Update was left out.
- Sideloadly (site says v0.80.0): installed silently (`/S`) to `C:\Users\INFINITI\AppData\Local\Sideloadly\sideloadly.exe`, Start menu shortcut present. Its installer is NOT digitally signed; Defender found no threats; the user approved it knowing that. Not opened yet.

### CI results
- **Last green: `ios-testflight` at 28f0459, run 50632602226, 2026-12-20 13:53 UTC.** Tests passed and the unsigned .ipa was built with the app icon and privacy manifest inside. Its `Joggin-unsigned-ipa` artifact (9,267,218 bytes, kept 14 days, to about 01-03) is newer than the copies in Downloads and has the privacy fixes. Not downloaded; the Firebase plist must be added with `Add-FirebasePlist.ps1`.
- **Run 49670268851 on `ios-installable` PASSED** 23:33: 98 tests + unsigned .ipa built (8,364,561 bytes). Downloaded to `C:\Users\INFINITI\Downloads\joggin-ipa\Joggin-unsigned.ipa`; `Add-FirebasePlist.ps1` then wrote **`C:\Users\INFINITI\Downloads\joggin-ipa\Joggin.ipa`** (checked: `Payload/Joggin.app/GoogleService-Info.plist` is inside, 91 entries). Ready for Sideloadly; not yet installed on any phone.
- Green: whole stack up to `ios-buddy-status`, run 49613674908, 98 tests, 2026-12-15 18:39.
- Green up to `ios-local-alerts`: run 49603925772, 78 tests (covers everything from ios-app to ios-local-alerts).
- `ci-macos-15` (6176dcd): macos-15 + Xcode 26 PASSED (run 49602064063, 77 tests). Kept as a fallback; the stack stays on macos-26.
- Green up to `ios-universal-links`: run 49608737812, 88 tests.
- Run 49613674908 was started by hand (`gh workflow run`) because the top commit is this note with `[skip ci]`.

### Privacy fixes (2026-12-20, on `ios-testflight`, commit 6e1601c, built, NOT tested: CI has no Firebase, so check both on a real iPhone)
Found while checking the code for Apple's privacy answers; both already worked on Android:
- `deleteMyData` now stops a live web link first (it went on showing the last position until it expired, up to 1 hour) and resets `buddy_show_stats`.
- `pruneOldPositions` (new, runs when Buddy Link starts): removes my last position after 24 h and trail points after 7 days. iOS never did this, though the draft privacy policy promises it.

## What failed
- 12-21: writing this file from Git Bash, Python or PowerShell gave "Permission denied" (cause not confirmed); Claude's Edit tool worked. Use that for this file.
- 12-20, first TestFlight upload (`testflight-1`, run 50645705472): Apple error 90035, "not properly signed", for the 5 placeholder frameworks Xcode embeds for Firebase (absl, grpc, grpcpp, openssl_grpc, FirebaseFirestoreInternal). The export leaves them unsigned if they arrive unsigned. Fixed in f958a4c: ad hoc signature before the export, and every part is checked before the upload.
- 12-20, App Store Connect: a build can't be added to an external group until the encryption question is answered, and review notes can't be saved without the contact details.
- 12-20, Windows: `gradlew.bat` must be started as `.\gradlew.bat`. When a build fails, old test results and the old bundle stay in place and look like new ones: check the dates.
- Apple's warning 90725: from April 2027 uploads need the iOS 27 SDK (Xcode 27).
- 12-20, pushing: Claude's session can't show the GitHub sign-in (`GCM_INTERACTIVE=never`, `GIT_TERMINAL_PROMPT=0`). Dead ends: a window opened with `Start-Process -UseNewEnvironment` (it leaves out settings Windows needs; PowerShell ISE crashed that way), browser sign-in from ISE (never completed), and a first device code ("User canceled device code authentication", after which Git waited at a hidden username prompt).
- 12-20, what worked: `Start-Process powershell.exe` after removing `GCM_INTERACTIVE` and `GIT_ASKPASS` and setting `GCM_GITHUB_AUTHMODES=device`, running the push in that window. The user types the code at https://github.com/login/device and leaves the small code window open until it closes itself. Whether the sign-in was saved for next time was not checked: try a normal push first.
- 12-19: Git was missing from the laptop (cause unknown). Reinstalled 2.56.1 with winget: `C:\Program Files\Git\cmd\git.exe`; use the full path if `git` isn't recognised.
- 12-19: pushing from Claude's session failed (no saved GitHub sign-in). **Solved 12-20: normal `git push` now works from Claude's session**, and `gh` is installed and signed in (call it by its full path, What's next step 4).
- 12-18: winget's silent iTunes install skips Apple Mobile Device Support, so no iPhone would be seen over USB. Fixed as above.
- 12-18: the first admin prompt for that msi ended with "The operation was canceled by the user"; the second try worked.
- CI 2026-12-15: macOS runners often queue 5-15 min; run 49593228154 was never given a machine ("not acquired by Runner"). Not a code fault. Pattern used: cancel the queued run and push the newest stacked branch so one run covers the stack (cancelled runs show as "failed" in watchers).
- 12-15 small slips, fixed before CI: `tracker.state == .recording` (the states are idle/running/paused); an invented Midnight accent (Android's is C9A7F0); a bad text replace added a stray line to `RunTogether.swift` (reverted with `git checkout`).
- Editing tip (Windows): some files are CRLF and some LF; replace text after matching the file's line endings. Don't name a PowerShell helper `R` (built-in alias for Invoke-History).
- A run on a branch whose top commit has `[skip ci]` never starts: use `gh workflow run "iOS build" --ref <branch>`.
- Earlier (still worth knowing): duplicate string names break the build (check `Strings.swift` and `Buddy/BuddyStrings.swift` first); `Section("title") {} footer: {}` doesn't exist; an enum named `ShareLink` hides SwiftUI's; a `reduce` inside `Float(...)` stalled the type checker.

## What's left over
- Nothing has run on a real iPhone, and nothing that talks to Firebase has been tested (the CI tests have no plist). The testers will be the first to run the app. The privacy fixes need checking on a phone too.
- Push to a fully closed app: NO Cloud Functions are deployed on `joggin-a69a7` (`firebase functions:list` is empty), so Android doesn't have it either. Needs the Blaze plan + deploy (user's decision), an APNs key (paid Apple account), and an `apns` alert block in `functions/index.js` (it sends data-only messages today) plus FCM on iOS.
- Universal links (the paid Apple account now exists; still to do): turn on Associated Domains for the App ID, sign with the entitlements, put the real Team ID in place of `TEAMID` in `ios/apple-app-site-association.template`, copy it to `firebase-hosting/public/.well-known/apple-app-site-association` (no extension), then deploy hosting (ask the user first; live site). A free Apple ID cannot sign the associated-domains entitlement: remove the `CODE_SIGN_ENTITLEMENTS` line for a free-account build.
- Android `assetlinks.json`: branch `play-app-id` (on top of `play-assetlinks`, pushed, NOT deployed) adds the Play build `uk.joggin.app` with the debug key (24:0D…) and the upload key `joggin-release.jks` (45:60…), checked with keytool. Still missing: Google's Play app-signing SHA-256 (Play Console > Test and release > App integrity > App signing). On 12-15 Play Console only said "Complete account verifications to create apps", so no app and no key exist yet. Add it after the app is created and the first AAB uploaded; then deploy hosting (ask first).
- The user has backed up the App Store Connect key (12-20). The Desktop copy stays until both testers have joined and the link is turned OFF (the scripts read it); then remind them to delete it and empty the Recycle Bin.
- The privacy policy isn't published, so TestFlight has no policy address. The App Store will need one.
- The user was told on 12-18 that GitHub keeps the CI .ipa for 90 days; it is 14 days (about 12-29). The local copies are not affected. Correct this if it comes up.
- Can be tidied once sideloading works (ask first): installers in `Downloads\Joggin-iPhone\installers\`, and the duplicate folder `Downloads\joggin-ipa\`.
- Free Apple ID limits: the app expires after 7 days (reinstall from Sideloadly), max 3 sideloaded apps; no closed-app push, no universal links. If Sideloadly complains about the bundle id `uk.joggin.app`, let it change the id (Firebase may then warn but should work: not tested).

## What's next
**TestFlight (current):**
1. DONE 12-20: `ios-testflight` pushed (see What failed for how) and the build passed.
2. DONE 12-20: the user enrolled, paid, and says Apple has approved the membership.
3. DONE 12-20 (user): App ID `uk.joggin.app` registered, app created in App Store Connect with the name Joggin.
4. DONE 12-20: Admin API key made (the user keeps the `.p8`; it was on their Desktop) and all 5 GitHub secrets set. The key never goes in the chat or the repo. GitHub CLI (`C:\Program Files\GitHub CLI\gh.exe`) and Firebase CLI (winget `Google.FirebaseCLI`) are installed and signed in.
5. Drafted 12-20: tester notes, review notes and privacy answers, in `Documents\Joggin documentation\App Store - TestFlight texts and privacy answers DRAFT.md` (its last section lists what is still open). The export-compliance (encryption) question is the user's to answer; it was left out of Info.plist on purpose. The app uses CryptoKit and Firebase.
6. DONE 12-20: **version 0.2 uploaded to App Store Connect** (`testflight-2`, f958a4c, run 50646596750, "UPLOAD SUCCEEDED"). Apple processed it the same day. For later uploads use `testflight-3` and so on, never on a `[skip ci]` commit, and ask first.
7. **Now: waiting for the 2 testers to join.** On 12-21 the user sent the link to both; Apple showed 0 joined when checked just after. When the user comes back: check `/v1/betaGroups/<id>/betaTesters` for 2 testers. The testers are not very technical: keep anything meant for them short and plain (Claude drafted a 4-step message; first try is just recording a walk, Buddy Link later). DONE 12-21: beta review `APPROVED`, public link turned on with a limit of 1, raised to 2 the same day (the user wants a second tester), join page opens. The link is not written here (public repo): `publicLink` on the group shows it. The build's external state still read `BETA_APPROVED`, not `IN_BETA_TESTING`, right after; if the tester sees no Install button, check that first. **Still to do: turn the link off once both testers have joined.** This is TestFlight approval only, not the App Store. Build 0.2 (2.1) was submitted 12-20 at 16:19 UTC; the user answered the encryption question and saved the contact details. It is in the External Testing group `Friends` (two testers, the first in the UK). The user allowed Claude to use the App Store Connect key (the `.p8` on their Desktop) for Joggin's TestFlight set-up; app Apple ID 6849872911. The build expires 2027-03-20. The testers need iOS 17 or later (the user was told to check this first). Scripts: `Documents\Joggin documentation\App Store Connect scripts\` (`read.py` shows the state; set `OPENSSL_EXE` to `C:\Program Files\Git\ucrt64\bin\openssl.exe`; `asc.py` expects the key on the Desktop). `Friends` group ID `3f057ceb-cb53-4621-84fc-472a841ef182`: PATCH `/v1/betaGroups/<id>` with `publicLinkEnabled`, `publicLinkLimitEnabled`, `publicLinkLimit`.
8. Then: collect the testers' feedback (location, motion/steps and that a recorded walk saves; Buddy Link between the two of them after that), fix on new branches on top of `ios-app-id`, and merge only once the user accepts it. Optional: try the app on a borrowed iPhone through the free route, with the .ipa from run 50642734113 (new app ID).

**Free route (optional now):**
1. User restarts the laptop (finishes the iCloud install).
2. User plugs in the iPhone, unlocks it, taps Trust, opens Sideloadly from the Start menu and checks the iPhone is listed. If not, check that "Apple Mobile Device Service" is running.
3. User installs a new `Joggin.ipa` (the copies in Downloads have the OLD app ID) with Sideloadly (they type the Apple ID, password and code themselves), trusts the developer under Settings > General > VPN & Device Management, turns on Developer Mode (Settings > Privacy & Security), opens Joggin and grants location + motion.
4. Test with an Android phone (list in step 6), noting anything that differs from Android.
5. After any new change, read the newest CI result (push the top branch first; start a run by hand if the top commit says `[skip ci]`): `gh run list --workflow "iOS build" --limit 3`, then `gh run view <id> --log | Select-String ' error:|Executed \d+ tests, with|TEST '`. Fix any build error on the top branch (say which).
6. Things to test on the phone (either route): (add by code, invite link, share switch, cheer, walk together, multiwalk, username search, picture, web link, pin bubble, same-route banner on a repeated walk, hand-drawn route, steps, each alert with the app in the background, tapping "Buddy online" and Show on map, an https invite link from Messages once universal links are live, themes, share picture, target rings, medal levels, buddy page, welcome card, save battery dimming, height graph scrub, grouped targets, Share my route both ways with the purple line, buddy status lines).
7. Merge the stack only after the user has tried it and accepted it.

## Key files and commands
- Repo: `C:\Users\INFINITI\Documents\Kiro\JogginApp - Claude`; iOS code in `ios/Joggin/` (Buddy code in `ios/Joggin/Buddy/`, screens in `ios/Joggin/Views/`), tests in `ios/JogginTests/`, XcodeGen spec `ios/project.yml` (no .xcodeproj committed; new files are picked up by folder).
- Android sources ported from (`app/src/main/java/com/example/joggingapp/`): `SameRoute.kt`, `SameRouteViews.kt`, `Elevation.kt`, `ManualRoute.kt`, `RouteEditorScreen.kt`, `MarkerBubble.kt`, `MainActivity.kt` (SummaryScreen, RouteMap, buddy actions, step counter, achievement alerts), `ForegroundLocationService.kt` (per-km compare), `BuddyNotifier.kt`, `BuddyTransitions.kt`, `AchievementTransitions.kt`, `Strings.kt`, `AchievementsScreen.kt` (medals screen, grouped targets), `ExerciseTargetsScreen.kt`, `ElevationGraph` (height range), `BuddyLiveRoute.kt` (current segment), `BuddyLinkSection.kt` (share-mode switch, dialogs), `BuddyPage.kt`, theme colours from `ui/theme`; Buddy Link from `FirebaseBuddyRepository.kt`, `BuddyLinkController.kt`, `RunTogether.kt`, `Usernames.kt`, `BuddyInvite.kt`.
- Firebase: project `joggin-a69a7`, iOS app "Joggin (iPhone)" `1:458512506238:ios:9bf73d5a2ffb0e507c272f` has the OLD bundle ID; the one in use is "Joggin iPhone" `1:458512506238:ios:9b887a9fab83e0357c272f`, bundle `uk.joggin.app`. Config kept locally at `ios/Joggin/GoogleService-Info.plist` (gitignored).
- CI: workflow "iOS build" (`.github/workflows/ios.yml`), runs on pushes touching `ios/**`; full log artifact `ios-build-log`. `[skip ci]` in a commit message skips a run (used for this note); `gh workflow run "iOS build" --ref <branch>` starts one by hand.
- Installable app: artifact `Joggin-unsigned-ipa` from the iOS build; local script `ios/tools/Add-FirebasePlist.ps1`; Sideloadly: `C:\Users\INFINITI\AppData\Local\Sideloadly\sideloadly.exe`.
- If the .ipa must be rebuilt (the CI artifact expires about 12-29): `gh workflow run "iOS build" --ref ios-app-id`, then `gh run download <id> -n Joggin-unsigned-ipa -D <folder>`, then `Add-FirebasePlist.ps1 -Ipa <folder>\Joggin-unsigned.ipa`.
- Version: MARKETING_VERSION 0.2.
- Memory: `C:\Users\INFINITI\.claude\projects\C--Users-INFINITI\memory\joggin-ios-app.md`.
