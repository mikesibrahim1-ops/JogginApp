# Joggin for iPhone

A separate SwiftUI app with the same tracking rules as the Android Joggin
(GPS filter, distance, moving time, splits, climb, calories, voice coach).

Version 0.1 covers: Walk / Run / Cycle tracking with the screen off, a live map,
History with route map + km splits, the voice coach (music ducked until the last cue
ends), English / Greek, light / dark, and the "Your data" section.
Not yet: Buddy Link, medals, targets, sharing, backup.

## Build
The project file is generated: on a Mac, `brew install xcodegen`, then in this folder
`xcodegen generate` and open `Joggin.xcodeproj`. Pick your team under Signing to run on an iPhone.

Every push that touches `ios/` is built and tested on GitHub's Mac runner
(`.github/workflows/ios.yml`), so the code can be checked without a Mac.
