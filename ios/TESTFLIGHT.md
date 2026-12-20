# Sending Joggin to testers with TestFlight

`.github/workflows/testflight.yml` signs the app and uploads it. No Mac needed.
First successful upload: 2026-12-20 (`testflight-2`).

## Once, after Apple approves the account
1. developer.apple.com > Certificates, Identifiers & Profiles > Identifiers: register the
   App ID `uk.joggin.app` (explicit, no extra capabilities for now).
2. App Store Connect > Apps > + > New App: iOS, that bundle ID, a name and any SKU.
3. App Store Connect > Users and Access > Integrations > App Store Connect API: make a team
   key with the **Admin** role (needed for Apple to create the signing certificate from CI).
   The `.p8` file can be downloaded once only. Never commit it or paste it into a chat.
4. GitHub repo > Settings > Secrets and variables > Actions, add:

| Secret | Value |
|---|---|
| `ASC_KEY_ID` | Key ID shown next to the key |
| `ASC_ISSUER_ID` | Issuer ID shown above the keys |
| `ASC_KEY_P8_BASE64` | the `.p8` file, as base64 |
| `APPLE_TEAM_ID` | Team ID, from developer.apple.com > Membership details |
| `FIREBASE_PLIST_BASE64` | `ios/Joggin/GoogleService-Info.plist`, as base64 |

Base64 to the clipboard in PowerShell:
`[Convert]::ToBase64String([IO.File]::ReadAllBytes("<full path>")) | Set-Clipboard`

## Each upload
Push a new tag on the commit to send (its "iOS build" run should be green first):
`git tag testflight-1` then `git push origin testflight-1`. Use the next number each time.
The build number is set by the workflow.

## Testers
TestFlight tab > External Testing: make a group and add the build. Apple reviews the first build
before external testers get it. Invite by email, or with a public link whose tester limit is the
exact number of people invited; turn the link off once they have joined.

Universal links are off in these builds (signed without Associated Domains).
