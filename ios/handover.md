# Handover: Joggin iPhone app (SwiftUI), Buddy Link port
_Written 2026-12-13 00:19, folder: C:\Users\INFINITI\Documents\Kiro\JogginApp - Claude\ios_

## Main goals
- End goal: a separate iPhone version of Joggin that matches the Android app and can work with Android users (same Firebase project, same backup format, same invite links).
- This session: port Buddy Link from Android to iOS in stages (1 identity/requests/share, 2 cheers/block/report/delete/backup identity, 3 walk together + multiwalk, 4 usernames/pictures/location requests, then the live web link).

## Rules
- Each feature on its own branch; merge only after the user has tested and accepted it. Do NOT merge `ios-app` until the user has tried it on an iPhone.
- Strip metadata from every image before upload (the picture is re-encoded to a 128 px JPEG for this reason).
- `GoogleService-Info.plist` stays out of the public repo (gitignored), like Android's `google-services.json`.
- Match Android wording (EN + Greek) and Firestore document shapes exactly; the rules in `../firestore.rules` are the authority.
- Never deploy main's rules over newer live rules (Joggin rule from memory). No rules were changed this session.
- Use they/them; no em dashes rule applies to Maria's Market shop copy only.

## What we tried
- Firebase iOS SDK 13.3.0 via SPM in `project.yml` (FirebaseAuth + FirebaseFirestore, `-ObjC`). `FirebaseApp.configure()` runs only if the plist is bundled, so CI builds without it.
- CI `.github/workflows/ios.yml` moved to `runs-on: macos-26` (Firebase 13 needs Swift tools 6.2 / Xcode 26), SPM cache in `ios/SourcePackages`, 45 min job timeout.
- Stage 1 (3dcb96e): `Joggin/Buddy/BuddyCore.swift`, `BuddyIdentity.swift`, `BuddyService.swift`, `BuddyStrings.swift`, `Views/BuddiesView.swift`; anonymous auth + authMap + recovery key (port of `ensureSession`), add by code, `joggin://buddy/v1/<id>?exp=` links via `onOpenURL` (URL scheme in `Info.plist`), accept/decline/remove, per-buddy share switch, buddy dots on Track map, live position writes (10 s / 10 m / 60 s).
- Stage 2 (32d48f4): cheers (30 s, 20/day per buddy, banner), block/unblock, report (blocks first), Delete my Buddy Link data (Android order, retires ID), backup carries `buddyAppId` + `buddyRecoveryKey`, restore asks before adopting.
- Stage 3 (b8bc2b0): `Buddy/RunTogether.swift` (pure port incl. `MultiwalkGroup` mask), `Buddy/WalkTogether.swift`, `Views/WalkInviteSheet.swift`; walk-only share switch (UserDefaults `buddy_run_shares_temporary`), Route on for the walk only after clearing my trail, partner trails dotted on Track map, saved as Android `buddyPoints` / `groupRoutes`, drawn in History.
- Stage 4 (4fda6b0): `Buddy/Usernames.swift` (filter lists identical to `Usernames.kt` + rules; checked against a Python copy), go public/private, stats badge, find by username, `Views/BuddyProfileSections.swift` (PhotosPicker picture), buddy pictures on map/list, request location (2 min/buddy) and answering requests (once a minute, app open or recording).
- Web link (df1d7d6): `LiveWebLink` helpers in BuddyCore, service code in BuddyService, `Views/ShareLinkSection.swift`; `https://joggin-a69a7.web.app/s?t=<token>`, 1 hour, warn first, share/copy/ping/stop, follows a recording activity.

## What failed
- Stage 1 CI run 49043370759: `BuddyStrings.swift:16:9: error: invalid redeclaration of 'cancel'` (AppStrings already had it). Fixed in 32d48f4. Check `Strings.swift` before adding string names.
- Stage 3 CI run 49044340673: `WalkInviteSheet.swift:20: error: generic parameter 'Content' could not be inferred` / `missing argument label 'content:'` because `Section("title") { } footer: { }` doesn't exist. Use `Section { } header: { } footer: { }`. Fixed in df1d7d6.
- Stage 4 run 49044668312 cancelled (had the same Section error).
- Naming an enum `ShareLink` would hide SwiftUI's `ShareLink` view; it is called `LiveWebLink`.
- Earlier (round 4): a `reduce` inside `Float(...)` stalled the Swift type checker 15+ min; keep sums as plain loops.

## What's left over
- CI run 49044896024 (commit df1d7d6: stages 3, 4 + web link) was in progress at writing time: result not known. Stages 1+2 PASSED (run 49043753784, 43 tests).
- Nothing that talks to Firebase has been tested (CI has no plist). All Buddy Link behaviour is untested on a real device.
- Branch `ios-app` pushed, not merged. Working tree clean.
- Not built on iOS: push alerts (need APNs key from a paid Apple Developer account uploaded to Firebase; until then invites, cheers and requests only arrive while the app is open), https universal links for invites (need paid account + associated domains).
- Waiting on the user: Apple Developer account (~£79/yr) or a Mac with Xcode, to run on an iPhone.
- A `ScheduleWakeup` fallback was set in-session to re-check CI; it does not carry over.

## What's next
1. Check run 49044896024: `gh run view 49044896024 --log | Select-String ' error:|Executed \d+ tests, with|TEST '` (from the repo root). Fix any compile errors, push, repeat until green.
2. Update memory `joggin-ios-app.md` with the result.
3. When the user has an Apple Developer account: add `GoogleService-Info.plist` as a CI secret, sign, ship a TestFlight build, then test with an Android phone: add by code, invite link, share switch both ways, cheer, walk together, multiwalk, username search, picture, web link.
4. After that: create an APNs key, upload it to Firebase, add FirebaseMessaging + push handling; add associated domains for https invite links.
5. Merge `ios-app` only after the user has tried and accepted it.

## Key files and commands
- Repo: `C:\Users\INFINITI\Documents\Kiro\JogginApp - Claude`, branch `ios-app`, latest commit `df1d7d6`.
- iOS code: `ios/Joggin/` (Buddy code in `ios/Joggin/Buddy/`), tests in `ios/JogginTests/`, XcodeGen spec `ios/project.yml` (no .xcodeproj committed).
- Android sources ported from: `app/src/firebase/java/.../FirebaseBuddyRepository.kt`, `app/src/main/java/com/example/joggingapp/BuddyLinkController.kt`, `RunTogether.kt`, `Usernames.kt`, `BuddyInvite.kt`, `Strings.kt`; rules `firestore.rules`.
- Firebase: project `joggin-a69a7`, iOS app "Joggin (iPhone)" `1:458512506238:ios:9bf73d5a2ffb0e507c272f`, bundle `uk.mariasmarket.joggin`. Config file kept locally at `ios/Joggin/GoogleService-Info.plist` (gitignored).
- CI: workflow "iOS build", `gh run list --branch ios-app --workflow "iOS build" --limit 3`; full log artifact `ios-build-log`.
- Version: MARKETING_VERSION 0.2.
- Memory: `C:\Users\INFINITI\.claude\projects\C--Users-INFINITI\memory\joggin-ios-app.md`.
