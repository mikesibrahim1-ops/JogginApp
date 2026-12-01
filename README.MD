# Joggin

An Android app that records walks, runs and rides, written in Kotlin with Jetpack Compose and
osmdroid maps. A foreground location service records the route. **Buddy Link** adds opt-in
live location sharing between two people, backed by Firebase.

Full documentation, with diagrams: [How Joggin works](https://claude.ai/artifact/A84oShfdLZqqKYgo2z35St)
and [How Joggin compares routes](https://claude.ai/artifact/9teu2P8z8evWkNXDBosBhf).

## Features

- **Activity tracking**: walk, run, cycle or a blend, with live map, distance, speed, calories,
  steps and climb. Pause and resume from the app or the notification. Optional voice coaching.
- **History**: activity cards, full screen maps, height graph, personal records, trends and
  sharing. Routes done without the phone can be drawn by hand.
- **Repeated routes**: ahead or behind each kilometre, gold and silver medals, and the earlier
  best drawn on the map.
- **Goals**: achievement badges and personal daily, weekly or monthly targets.
- **Buddy Link**: both sides agree and switch sharing on. Location only or live route,
  "run together", cheers, report and block, and a one-hour web link.
- **Usernames**: private by default; a permanent username lets a user be found by exact search.
- **Backup and restore** to a file, English and Greek, four themes and dark mode.

## Tech stack

- Kotlin, Jetpack Compose
- osmdroid (OpenStreetMap) for maps
- Firebase anonymous sign-in, Cloud Firestore and Hosting
- SharedPreferences and Gson for activities and targets
- `minSdk 24`, `targetSdk 36`

## Build

Two flavours: `sideload` (`com.example.joggingapp`, updates from GitHub Releases) and `play`
(`uk.mariasmarket.joggin`, updates from Google Play).

```
./gradlew testSideloadPublishUnitTest    # unit tests
./gradlew assembleSideloadPublish        # APK to hand out (not debuggable)
./gradlew assembleSideloadDebug          # debug build
```

The APK to hand out is at
`app/build/outputs/apk/sideload/publish/app-sideload-publish.apk`.
It is signed with the debug key of the building computer; an APK signed with another key will
not install over it, so keep that key.

### Firebase

Buddy Link's Firebase code is in `app/src/firebase/` and is compiled only when
`app/google-services.json` is present. Without it the app builds and Buddy Link does nothing.

Firestore rules (run from `firebase-hosting/`):

```
firebase deploy --only firestore:rules --project joggin-a69a7
```

The two rules files must stay identical. Cloud Functions in `firebase-hosting/functions/` are
not deployed (the project is on the free plan).

## Distribution

The sideload APK is published to GitHub Releases as `joggin.apk`; the install page at
<https://joggin-a69a7.web.app/get> links to the latest release. `archive-build.ps1` keeps
recent builds in `builds/`.

Each feature is developed on its own branch and merged after testing on a phone.

## Repository layout

- `app/src/main/`: the app
- `app/src/firebase/`: Buddy Link back-end code
- `app/src/test/`: unit tests
- `firebase-hosting/`: Firebase config, deploy copy of the rules, functions and web pages
- `firestore.rules`: Firestore security rules
- `.kiro/specs/`: design notes and release notes
