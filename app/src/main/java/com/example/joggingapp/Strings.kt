package com.example.joggingapp

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf

// ── Language ──────────────────────────────────────────────────────────────────

enum class Language(val code: String, val displayName: String, val nativeName: String, val flag: String) {
    ENGLISH("en", "English", "English", "🇬🇧"),
    GREEK  ("el", "Greek",   "Ελληνικά", "🇬🇷"),
}

// ── String table ──────────────────────────────────────────────────────────────
// Every user-facing string in the app lives here. Add a field, then supply both
// the English and Greek value in the two instances below.

// NOTE: Plain class (not a `data class`) with an empty constructor and body-level
// `var` properties. A `data class` with 226 primary-constructor parameters makes the
// Kotlin compiler emit a constructor / copy$default whose single invoke passes all
// 226 arguments; on some ART verifiers that invoke exceeds the per-method argument-
// register limit and throws `java.lang.VerifyError: Rejecting invocation, expected N
// argument registers` on launch. Assigning each property one at a time (see the
// buildEnglishStrings/buildGreekStrings builders below) avoids any large invoke.
// Nothing relies on the generated equals/hashCode/copy/componentN of AppStrings.
class AppStrings {
    // Name entry
    var welcomeTitle: String = ""
    var whatsYourName: String = ""
    var enterYourName: String = ""
    var letsGo: String = ""
    // Tracker controls
    var hintAchievements: String = ""
    var hintOptions: String = ""
    // Map focus button while the phone's Location setting is off
    var mapLocationOff: String = ""
    // Edge tabs (in place of the swipe hints)
    var tabMedals: String = ""
    var tabMap: String = ""
    var tabActivity: String = ""
    var tabOpenOptions: String = ""
    var tabOpenMedals: String = ""
    var tabOpenActivity: String = ""
    var tabBackToMap: String = ""
    var statTime: String = ""
    var statDistanceKm: String = ""
    var statKmh: String = ""
    var resume: String = ""
    var pause: String = ""
    var endRun: String = ""
    // Foreground-service notification labels
    var notifRunning: String = ""
    var notifPaused: String = ""
    var notifChannelName: String = ""
    var steps: String = ""
    // Activity modes
    var walk: String = ""
    var run: String = ""
    var cycle: String = ""
    // Past runs page
    var pastRuns: String = ""
    var newest: String = ""
    var oldest: String = ""
    var noRunsYet: String = ""
    var pastRunsCount: (Int) -> String = { _ -> "" }   // "3 past runs"
    // Welcome bubble
    var welcomeUser: (String) -> String = { _ -> "" }  // "Welcome, X 👋"
    // History card
    var noGpsData: String = ""
    var timerBasedActivity: String = ""
    var today: String = ""
    var duration: String = ""
    var km: String = ""
    var kcal: String = ""
    var na: String = ""
    var stepsCount: (Int) -> String = { _ -> "" }       // "👟 N steps"
    var share: String = ""
    var remove: String = ""
    // Editable run title
    var titlePlaceholder: String = ""          // TextField placeholder
    // Summary screen
    var complete: (String) -> String = { _ -> "" }      // "Run Complete"
    var activity: String = ""                   // summary stat row label: "Activity"
    var time: String = ""
    var distance: String = ""
    var avgSpeed: String = ""
    var maxSpeed: String = ""
    var minSpeed: String = ""
    var calories: String = ""
    var done: String = ""
    // Map markers
    var start: String = ""
    var finish: String = ""
    // Options pane — headers
    var options: String = ""
    var appTheme: String = ""
    var routeColour: String = ""
    var sharing: String = ""
    var includeMapWhenSharing: String = ""
    // Flash labels shown for ~3s when a toggle is tapped (AppToggle).
    var toggleMapShareOn: String = ""
    var toggleMapShareOff: String = ""
    var toggleBuddyLinkOn: String = ""
    var toggleBuddyLinkOff: String = ""
    var toggleShareRouteOn: String = ""
    var toggleShareRouteOff: String = ""
    var buddyLinkExplain: String = ""
    var shareRouteExplain: String = ""
    var mapShareExplain: String = ""
    var clearAllRuns: String = ""
    var recentRunsChartDesc: String = ""
    // Records / Trends tabs of the 📊 panel
    var statsTabRecent: String = ""
    var statsTabRecords: String = ""
    var statsTabTrends: String = ""
    var recFastest1k: String = ""
    var recFastest5k: String = ""
    var recLongestDist: String = ""
    var recLongestTime: String = ""
    var recMostSteps: String = ""
    var shareSwitchLabel: String = ""
    var shareSwitchExplain: String = ""
    var shareBothOn: String = ""
    var shareWaiting: (String) -> String = { _ -> "" }
    var shareTheyAsk: (String) -> String = { _ -> "" }
    var shareSwitchOnFirst: (String) -> String = { _ -> "" }
    var shareOff: String = ""
    var shareWarnTitle: String = ""
    var shareWarnBody: String = ""
    var climb: String = ""
    var descent: String = ""
    var statClimbM: String = ""
    var unitMetres: String = ""
    var elevationTitle: String = ""
    var elevationRange: (String, String) -> String = { _, _ -> "" }
    var recBiggestClimb: String = ""
    var sameRoute: String = ""
    var routeAhead: (String) -> String = { _ -> "" }
    var routeBehind: (String) -> String = { _ -> "" }
    var routeLevel: String = ""
    var routeNewBest: (String) -> String = { _ -> "" }
    var routeSlower: (String) -> String = { _ -> "" }
    var routeTied: String = ""
    var coachSeconds: (Int) -> String = { _ -> "" }
    var medalGold: String = ""
    var medalSilver: String = ""
    var oldRouteTitle: String = ""
    var oldRouteShow: String = ""
    var oldRouteHide: String = ""
    var trendClimbWeek: String = ""
    var trendClimbMonth: String = ""
    var recNone: String = ""
    var trendWeeklyTitle: String = ""
    var trendThisWeek: String = ""
    var trendThisMonth: String = ""
    var trendCurrentStreak: String = ""
    var trendLongestStreak: String = ""
    var trendDays: (Int) -> String = { _ -> "" }
    var trendWeekOf: (String, String) -> String = { _, _ -> "" }   // (week start date, distance)
    var showAllRuns: String = ""
    var showRecentOnly: String = ""
    var shareApp: String = ""
    var shareAppWithFriends: String = ""
    var shareAppSubtitle: String = ""
    // ── "Your data" privacy statement (Options pane) ──
    var privacyTitle: String = ""
    var privacyLead: String = ""
    var privacyCollectsIntro: String = ""
    /** (bold label, rest of the sentence) per bullet. */
    var privacyPoints: List<Pair<String, String>> = emptyList()
    var privacyNoTracking: String = ""
    var privacyWhy: String = ""
    var privacyDelete: String = ""
    var backupRuns: String = ""
    var backupRunsSubtitle: String = ""
    var restoreRuns: String = ""
    var restoreRunsSubtitle: String = ""
    var restoredCount: (Int) -> String = { _ -> "" }    // "Restored N run(s)"
    var restoredWithExercise: (Int, Int) -> String = { _, _ -> "" }  // "Restored N run(s) + M exercise item(s)"
    var restoreFailed: String = ""
    // Restore: confirm before taking on the Buddy Link identity in a backup (2026-11-25)
    var restoreBuddyTitle: String = ""
    var restoreBuddyBody: (String) -> String = { _ -> "" }
    var restoreBuddyAdopt: String = ""
    var restoreBuddySkip: String = ""
    // Route colour names
    var colorLightGreen: String = ""
    var colorBlue: String = ""
    var colorOrange: String = ""
    var colorRed: String = ""
    var colorPurple: String = ""
    var colorWhite: String = ""
    // Profile
    var myProfile: String = ""
    var profilePicture: String = ""
    var tapToChangePhoto: String = ""
    var rotatePhoto: String = ""
    var yourName: String = ""
    var save: String = ""
    var cancel: String = ""
    var tapToSetName: String = ""
    // Language
    var language: String = ""
    // Diagnostics
    var diagnostics: String = ""
    var aboutMeTitle: String = ""
    var aboutMeBody: String = ""
    var all: String = ""
    var noLogEntries: String = ""
    var shareLog: String = ""
    var clearLog: String = ""
    // Achievements screen
    var myAchievements: String = ""
    var percentComplete: (Int) -> String = { _ -> "" }          // "42% complete"
    var progressCount: (Int, Int) -> String = { _, _ -> "" }       // "5 / 37"
    var completedMedals: (Int) -> String = { _ -> "" }          // "🏅 Completed Medals (N)"
    var earnedOn: (String) -> String = { _ -> "" }              // "✓ Earned MMM dd"
    var dismiss: String = ""
    var sortLabel: String = ""
    var sortDefault: String = ""
    var sortAlmostDone: String = ""
    var sortEarned: String = ""
    var sortOutstanding: String = ""
    var achEarnedHeader: String = ""
    var achOutstandingHeader: String = ""
    var achNoneInCategory: String = ""   // shown when a slicer filters to an empty list
    var trophyCaseWaiting: String = ""
    var completeFirstActivity: String = ""
    var startAnActivity: String = ""
    var unitKm: String = ""
    var unitDays: String = ""
    // Category labels
    var catAll: String = ""
    var catWalking: String = ""
    var catRunning: String = ""
    var catCycling: String = ""
    var levelNotYet: String = ""
    var levelAllEarned: String = ""
    var levelWhatCounts: String = ""
    var levelsEarned: (Int, Int) -> String = { _, _ -> "" }
    var levelToGo: (String, String) -> String = { _, _ -> "" }           // (amount left, medal)
    var levelBestSoFar: (String, String, String) -> String = { _, _, _ -> "" }   // (best, target, medal)
    var levelRule: (String) -> String = { _ -> "" }                       // by requirementUnit
    var saverChip: String = ""
    var saverChipOn: String = ""
    var saverTitle: String = ""
    var saverExplain: String = ""
    var saverTurnOn: String = ""
    var saverTurnOff: String = ""
    var saverPhoneSettings: String = ""
    var saverTapForMap: String = ""
    var powerWarnTitle: String = ""
    var powerWarnBody: String = ""
    var powerWarnSettings: String = ""
    var powerWarnStart: String = ""
    var catClimbing: String = ""
    var hillBoost: String = ""
    // Options > App Theme
    var darkMode: String = ""
    // Routes added by hand
    var manualButton: String = ""
    var manualAddTitle: String = ""
    var manualEditTitle: String = ""
    var manualHintStart: String = ""
    var manualHintDraw: String = ""
    var manualHintFinished: String = ""
    var manualHintSelected: String = ""
    var manualUndo: String = ""
    var manualDeletePoint: String = ""
    var manualFinish: String = ""
    var manualAddMore: String = ""
    var manualWhen: String = ""
    var manualRoughTime: String = ""
    var manualHours: String = ""
    var manualMinutes: String = ""
    var manualNotCounted: String = ""
    var manualDiscard: String = ""
    var manualDiscardYes: String = ""
    var manualKeepEditing: String = ""
    var manualBadge: String = ""
    var manualBanner: String = ""
    var manualEditRoute: String = ""
    var catStreaks: String = ""
    var catSpecial: String = ""
    // Tier labels
    var tierBronze: String = ""
    var tierSilver: String = ""
    var tierGold: String = ""
    var tierSpecial: String = ""
    // Motivational quotes
    var motivations: List<String> = emptyList()
    // Toasts
    // ── Buddy Link ──────────────────────────────────────────────────────────
    var buddyLink: String = ""                 // section title
    var buddyLinkEnable: String = ""           // master toggle label
    var buddyLinkConsentTitle: String = ""
    var buddyLinkConsentBody: String = ""      // what's shared / with whom / how to stop
    var buddyLinkConsentAgree: String = ""
    var buddyLinkConsentDecline: String = ""
    // Invite share body: (name, appLink joggin://, httpsLink https://) -> message
    var buddyInviteShareBody: (String, String, String) -> String = { _, _, _ -> "" }
    var buddyInviteDialogTitle: String = ""    // Accept/Ignore dialog title
    var buddyInviteDialogBody: (String) -> String = { _ -> "" } // "{who} invited you…"
    var buddyInviteAccept: String = ""         // dialog accept action
    var buddyInviteIgnore: String = ""         // dialog ignore action
    var buddyInvites: String = ""              // "Invites" section header
    var buddyInviteRemove: String = ""         // remove/dismiss an invite
    var buddyInviteFrom: (String) -> String = { _ -> "" } // invite-row label "From {who}"
    var buddyInviteAcceptedToast: String = ""  // "Buddy added" note after accept
    var buddyInviteRequestSent: (String) -> String = { _ -> "" } // "Request sent — {who} needs to accept"
    var buddyInviteNeedsEnable: String = ""    // shown when invite arrives before enable
    var buddyBuddies: String = ""              // "Buddies"
    var buddyBlocked: String = ""              // "Blocked"
    var buddyAccept: String = ""
    var buddyDecline: String = ""
    var buddyRemove: String = ""
    var buddyBlock: String = ""
    var buddyUnblock: String = ""
    var buddyRemoveConfirm: String = ""        // confirm unlink
    var buddyBlockConfirm: String = ""         // confirm block
    var reportAction: String = ""
    var reportTitle: (String) -> String = { "" }
    var reportExplain: String = ""
    var reportName: String = ""
    var reportPicture: String = ""
    var reportHarassment: String = ""
    var reportOther: String = ""
    var reportSent: String = ""
    var reportFailed: String = ""
    var reportClose: String = ""
    var usernameTitle: String = ""
    var usernameHint: String = ""
    var usernameRules: String = ""
    var usernamePrivate: String = ""
    var usernamePublic: String = ""
    var usernamePublicLabel: String = ""
    var usernameConfirmTitle: String = ""
    var usernameConfirmBody: (String) -> String = { "" }
    var usernameConfirm: String = ""
    var usernameCancel: String = ""
    var usernamePermanent: (String) -> String = { "" }
    var usernameTaken: String = ""
    var usernameFailed: String = ""
    var usernameFindTitle: String = ""
    var usernameSearch: String = ""
    var usernameSearching: String = ""
    var usernameNotFound: String = ""
    var usernameIsYou: String = ""
    var usernameAddBuddy: String = ""
    var statsBadgeSwitch: String = ""
    var statsBadgeExplain: String = ""
    var statsBadgeTitle: String = ""
    var statsBadgeKm: String = ""
    var statsBadgeActivities: String = ""
    var statsBadgeAchievements: String = ""
    var statsBadgeOnFoot: String = ""
    var usernameAlreadyBuddy: String = ""
    var usernameRequestSent: String = ""
    var usernameConnected: String = ""
    var buddyDeleteData: String = ""           // "Delete my Buddy Link data"
    var buddyDeleteConfirm: String = ""        // confirm delete-all
    var buddyDeleteFailed: String = ""         // delete-all failed, how to retry
    var buddyHistoryShow: String = ""          // "Show history" toggle label
    var buddyHistoryHide: String = ""          // "Hide history" toggle label
    var buddyStatusSharing: String = ""        // "Sharing"
    var buddyStatusUnavailable: String = ""    // "Unavailable"
    var buddyStatusPending: String = ""        // "Waiting to accept"
    var buddyRequestLocation: String = ""      // "Request location now"
    var buddyBroadcastOn: String = ""          // "Buddy Link active — broadcast on"
    var buddyEyesOnYou: String = ""            // eye-indicator label / tooltip
    var buddyUnlinkedWarning: (String) -> String = { _ -> "" } // "{name} stopped sharing"
    var buddyPermissionNeeded: String = ""     // background-location required note
    var buddyOpenSettings: String = ""         // action label to open app location settings
    var buddyEnablePending: String = ""        // neutral toggle flash while checking permissions
    var buddyEventsChannelName: String = ""    // notification channel for social events
    var buddyNotifRequestTitle: String = ""    // "New buddy request"
    var buddyNotifLockScreen: String = ""      // lock-screen text of a hidden buddy notification
    var buddyCheerButton: String = ""          // cheer button in a buddy pin's map bubble
    var buddyNotifRequestBody: String = ""     // "Someone wants to link with you"
    var buddyNotifRequestFrom: (String) -> String = { _ -> "" } // "{name} wants to buddy up"
    // ── V1.48 code-based invite flow ──────────────────────────────────────────
    var buddyYourCode: String = ""             // "Your Buddy code"
    var buddyCodeCopy: String = ""             // "Copy"
    var buddyCodeCopied: String = ""           // "Code copied"
    var buddyCodeShare: String = ""            // "Share"
    var buddyShareSubject: String = ""         // EXTRA_SUBJECT for share invite
    var buddyEnterCodeHint: String = ""        // input hint
    var buddyConnect: String = ""              // "Connect" button
    var buddyShowCode: String = ""             // "Show Buddy Code" reveal pill
    var buddyAddByCode: String = ""            // "Add a buddy by code" reveal control
    var multiwalkTitle: String = ""            // collapsible Buddy Link sub-section
    var multiwalkCaption: String = ""          // line under its title
    var buddyInviteSent: String = ""           // "Invite sent"
    var buddyCodeInvalid: String = ""          // "That code isn't valid"
    var buddyCodeUnknown: String = ""          // no one found with that code
    var buddyAlreadyConnected: String = ""     // already connected / pending
    var buddySelfInvite: String = ""           // "That's your own code"
    var buddyMemberSince: (String) -> String = { _ -> "" } // "Member since {date}"
    var buddyNotifAcceptedTitle: String = ""   // "Buddy request accepted"
    var buddyNotifAcceptedBody: (String) -> String = { _ -> "" } // "{name} is now your buddy"
    var buddyNotifUnlinkedTitle: String = ""   // "Buddy unlinked"
    var buddyNotifOnlineTitle: String = ""     // "Buddy online"
    var buddyNotifOnlineBody: (String) -> String = { _ -> "" } // "Your buddy, {name}, is online"
    var buddyToggleDesc: (Boolean) -> String = { _ -> "" }   // a11y: "Buddy Link, on/off. Double-tap to toggle."
    var buddyActionDesc: (String, String) -> String = { _, _ -> "" } // a11y: "{action} {name}"
    // ── V1.6x tap-to-locate ────────────────────────────────────────────────────
    var buddyLocateLinkOff: (String) -> String = { _ -> "" }     // their Buddy Link is off
    var buddyLocateSharingOff: (String) -> String = { _ -> "" }  // not sharing right now (app-state-neutral)
    var buddyLocateUnavailable: (String) -> String = { _ -> "" } // no / stale fix
    var buddyLocateDesc: (String) -> String = { _ -> "" }        // a11y contentDescription for the locate tap
    // ── S1 Live Cheer ───────────────────────────────────────────────────────────
    var buddyCheerDesc: (String) -> String = { _ -> "" }         // a11y contentDescription for the cheer tap
    var buddyCheerSent: (String) -> String = { _ -> "" }         // "💪 Cheer sent to {name}!"
    var buddyCheerCooldown: String = ""                          // rate-limited: cooling down
    var buddyCheerDailyCap: String = ""                          // rate-limited: daily cap reached
    var buddyCheerReceived: (String) -> String = { _ -> "" }     // in-app line: "💪 {name} is cheering you on!"
    var buddyNotifCheerTitle: (String) -> String = { _ -> "" }   // push title: "💪 {name} is cheering you on!"
    var buddyNotifCheerBody: String = ""                         // push body
    // ── Run together ────────────────────────────────────────────────────────────
    var runTogetherJoin: (Int, String) -> String = { _, _ -> "" }         // button + send dialog title
    var runTogetherSendBody: (String) -> String = { _ -> "" }             // send dialog: what happens
    var runTogetherSend: String = ""                                      // send dialog confirm
    var runTogetherInviteTitle: (Int, String) -> String = { _, _ -> "" }  // invite dialog title
    var runTogetherInviteBody: (String) -> String = { _ -> "" }           // invite dialog: what happens
    var runTogetherAccept: String = ""                                    // invite dialog confirm
    var runTogetherNotNow: String = ""                                    // invite dialog dismiss
    var runTogetherWaiting: (String) -> String = { _ -> "" }              // waiting for an answer
    var runTogetherWaitingGroup: (Int, Int) -> String = { _, _ -> "" }   // multiwalk: joined, still waiting
    var runTogetherSendTo: (Int) -> String = { _ -> "" }                  // send box button for several
    var runTogetherMaxPicked: (Int) -> String = { _ -> "" }               // send box: most you can tick
    var runTogetherAlsoInvited: (List<String>, Int) -> String = { _, _ -> "" } // invite: who else (buddies, others)
    var multiwalkStart: String = ""                                       // Multiwalk sub-section button
    var runTogetherDeclined: (String) -> String = { _ -> "" }             // buddy said no
    var runTogetherNoAnswer: (String) -> String = { _ -> "" }             // invite timed out
    var runTogetherSendFailed: String = ""                                // invite couldn't be sent
    var runTogetherNotifAccepted: (String) -> String = { _ -> "" }        // accepted while backgrounded
    var runTogetherChoose: (Int) -> String = { _ -> "" }                  // home button, several buddies online
    var runTogetherPickTitle: (Int) -> String = { _ -> "" }               // picker title
    var runTogetherNobodyOnline: String = ""                              // picker, nobody left online
    // V1.76 buddy rows + buddy page
    var runTogetherInvite: (Int) -> String = { _ -> "" }                  // row button: "Invite to a walk"
    var inviteBlockOther: String = ""                                     // another invite is out
    var inviteBlockBusy: String = ""                                      // already on an activity
    var buddyStatusOnline: String = ""                                    // row status, live
    var buddyStatusIDontShare: String = ""                                // row status, my switch off
    var buddyStatusTheyDontShare: String = ""                             // row status, their switch off
    var buddyStatusOffline: String = ""                                   // row status, both on, not live
    var buddyOpenPageDesc: (String) -> String = { _ -> "" }               // a11y: the row opens the page
    var buddyPageBack: String = ""
    var buddyPageStats: String = ""
    var buddyStatMemberSince: String = ""
    var buddyStatBuddiesSince: String = ""
    var buddyStatRunsTogether: String = ""
    var buddyTogetherCount: (Int) -> String = { _ -> "" }
    var buddyPageSharing: String = ""                                     // "Sharing & location"
    var buddyShowOnMap: String = ""
    var buddyPageRecentRuns: String = ""
    var buddyPageNoRuns: String = ""
    var buddyPageManage: String = ""                                      // report / remove / block heading
    var heightColours: String = ""                                        // map switch: colour route by height
    var heightFromStart: String = ""
    var heightStartLine: String = ""
    var buddyRouteLegend: (String) -> String = { _ -> "" }                // "••• Ana's route" under a map
    var targetRingsHomeTitle: String = ""                                 // options: rings on home card
    var targetRingsHomeOn: String = ""
    var targetRingsHomeOff: String = ""
    var targetRingsHomeExplain: String = ""
    // ── S2 Live-tracking share link (for non-app viewers) ────────────────────────
    var shareLiveTitle: String = ""                              // card title
    var shareLiveCreate: String = ""                             // create pill label
    var shareLiveLabelHint: String = ""                          // optional-label field hint
    var shareLiveRemaining: (String) -> String = { _ -> "" }     // "Live for {remaining}"
    var shareLiveStop: String = ""                               // stop-sharing control
    var shareLiveCopy: String = ""                               // copy-link pill
    var shareLiveShareSubject: String = ""                       // EXTRA_SUBJECT + chooser title
    var shareLiveShareBody: (String) -> String = { _ -> "" }     // share-sheet body (interpolates URL)
    var shareLiveSharePill: String = ""        // short "Share" pill label on the active share card
    var buddyPhotoLabel: String = ""
    var buddyPhotoExplain: String = ""
    var buddyPhotoOn: String = ""
    var buddyPhotoOff: String = ""
    var shareLinkPing: String = ""
    var shareLinkPingSent: String = ""
    var shareLinkPingFailed: String = ""
    var shareLiveStopPill: String = ""         // short "Stop" pill label on the active share card
    var shareLinkCreated: String = ""                            // status: link created
    var shareLinkCopied: String = ""                             // status: link copied
    var shareLinkStopped: String = ""                            // status: sharing stopped
    var shareLinkCreateFailed: String = ""                       // status: create failed
    var shareLinkStopFailed: String = ""                         // status: stop failed
    var achievementChannelName: String = ""    // notification channel for achievement unlocks
    var achievementNotifTitle: String = ""     // "Achievement unlocked 🏅"
    var achievementNotifBody: (String) -> String = { _ -> "" } // "You earned \"{name}\"!"
    var buddyRequestCooldown: String = ""      // "Requested — please wait" (rate-limit)
    var buddyEventsLowChannelName: String = "" // low-importance channel name
    var cheerChannelName: String = ""          // pop-up channel for cheers
    var buddyNotifLocationSharedTitle: String = "" // "Location shared"
    var buddyNotifLocationSharedBody: String = ""  // "A buddy requested your location just now"
    var buddyLinkExpired: String = ""          // "Invite expired — ask for a new one"
    var buddyLinkInvalid: String = ""          // malformed / unknown id
    var buddyUnavailableBackend: String = ""   // backend unreachable, non-blocking
    var buddyChannelName: String = ""          // notification channel name for broadcast service
    var buddyJustNow: String = ""              // "updated just now" (fresh fix)
    var buddyMinutesAgo: (Int) -> String = { _ -> "" }  // "updated N min ago"
    // ── Buddy Link share mode (Ping / Route) ──────────────────────────────────
    var buddyShareModeLabel: String = ""       // row label for the mode switch
    var buddyShareModePing: String = ""        // sublabel/state when PING
    var buddyShareModeRoute: String = ""       // sublabel/state when ROUTE
    var buddyRouteConsentTitle: String = ""    // consent dialog title (switch to Route)
    var buddyRouteConsentBody: String = ""     // consent body
    var buddyRouteConsentAgree: String = ""    // consent confirm
    var buddyRouteConsentDecline: String = ""  // consent cancel
    var buddyRouteActiveTitle: String = ""     // re-alert title
    var buddyRouteActiveBody: String = ""      // re-alert body
    var buddyRouteActiveAck: String = ""       // re-alert dismiss ("Got it")
    var buddyShareModeDesc: (Boolean) -> String = { _ -> "" } // a11y: "Share route, on/off. Double-tap to toggle."
    // ── Exercise Targets ──────────────────────────────────────────────────────
    var exerciseTargets: String = ""           // section / screen title
    // Voice coaching (spoken cue every km during an activity)
    var voiceCoachTitle: String = ""
    var voiceCoachOn: String = ""
    var voiceCoachOff: String = ""
    var voiceCoachExplain: String = ""
    // Units (Options pane): miles default, kilometres optional
    var unitsTitle: String = ""
    var unitsMiles: String = ""
    var unitsKilometres: String = ""
    var unitsKmExplain: String = ""
    var unitMiles: String = ""
    var statMph: String = ""
    var statDistanceMi: String = ""
    var voiceCoachExplainMiles: String = ""
    var coachMileCue: (Int, String, String) -> String = { _, _, _ -> "" }   // (miles, total time, last-mile split)
    var exAmountMi: String = ""
    var exProgressMi: (String, String) -> String = { _, _ -> "" }
    var statsBadgeMi: String = ""
    var coachKmCue: (Int, String, String) -> String = { _, _, _ -> "" }   // (km, total time, last-km split)
    var coachMinutesSeconds: (Int, Int) -> String = { _, _ -> "" }
    var coachHoursMinutes: (Int, Int) -> String = { _, _ -> "" }
    // Safety alert (stopped-moving SMS)
    var exerciseTargetsSubtitle: String = ""   // options-pane row subtitle
    var exerciseTargetsEmpty: String = ""      // empty-state message
    var exTypeSitups: String = ""
    var exTypePushups: String = ""
    var exTypeSquats: String = ""
    var exTypeBicepCurls: String = ""
    var exTypeTricepDips: String = ""
    var exTypeLunges: String = ""
    var exTypeCrunches: String = ""
    var exTypeBurpees: String = ""
    var exTypeJumpingJacks: String = ""
    var exTypePlank: String = ""
    var exTypeWalking: String = ""
    var exTypeRunning: String = ""
    var exPeriodDaily: String = ""
    var exPeriodWeekly: String = ""
    var exPeriodMonthly: String = ""
    var exAddTarget: String = ""               // "Add target" button
    var exNewTarget: String = ""               // add-form heading
    var exExerciseLabel: String = ""           // "Exercise"
    var exPeriodLabel: String = ""             // "Period"
    var exAmountReps: String = ""              // amount field label for manual types
    var exAmountKm: String = ""                // amount field label for distance types
    var exLogReps: String = ""                 // "Log" button on a manual target
    var exDeductReps: String = ""              // "Deduct" button when entering a negative value
    var exLogRepsTitle: (String) -> String = { _ -> "" }// dialog title "Log {exercise}"
    var exProgressReps: (Int, Int) -> String = { _, _ -> "" }   // "{cur} / {goal} reps"
    var exProgressKm: (String, String) -> String = { _, _ -> "" }// "{cur} / {goal} km"
    var exDone: String = ""                    // "Goal met!" badge
    var exAutoTracked: String = ""             // note under distance targets
    var exLogAmountHint: String = ""           // placeholder in the log dialog ("Reps done")
    var exCongratsTitle: String = ""           // completion celebration title
    var exCongratsBody: (String) -> String = { _ -> "" }// "You hit your {exercise} target!"
    var exPersonalTargets: String = ""         // "Personal Targets" tab/section title
    var exPersonalTargetsEmpty: String = ""    // empty state for achieved list
    var exAchievedOn: (String) -> String = { _ -> "" }  // "Achieved {date}"
    var exTargetSummary: (String, String, String) -> String = { _, _, _ -> "" } // "{amount} {type} · {period}"
    var exAddAnother: String = ""              // batch form: stage this row + start another
    var exSaveAll: (Int) -> String = { _ -> "" }        // "Save N targets"
    var exStagedCount: (Int) -> String = { _ -> "" }    // "N target(s) to add"
    var exBadgePersonal: String = ""           // Achievements badge → personal targets view
    var exBadgeAchievements: String = ""       // badge back to achievements view
    var exGroupBy: String = ""                 // "Group by" label on the personal-targets sort control
    var exGroupDay: String = ""                // group-by option: Day
    var exGroupWeek: String = ""               // group-by option: Week
    var exGroupMonth: String = ""              // group-by option: Month
    var exWeekOf: (String) -> String = { _ -> "" }      // weekly bucket header, "Week of {date}"
    // ── App section / update check (v1.47) ────────────────────────────────────
    var appVersionLabel: (String) -> String = { _ -> "" } // "Version 1.47"
    var updateIconLabel: String = ""           // short label under the 🔄 icon on the options-pane bottom row
    var checkingIconLabel: String = ""         // short label under the 🔄 icon while checking
    var upToDate: String = ""                  // "You're up to date"
    var updateAvailable: String = ""           // dialog title "Update available"
    var updateVersionAvailable: (String) -> String = { _ -> "" } // "Version X.Y available"
    var updateAction: String = ""              // "Update" button
    var updateLater: String = ""               // "Later" / dismiss
    var updateCheckFailed: String = ""         // "Couldn't check for updates"
}

// ── English ───────────────────────────────────────────────────────────────────

val EnglishStrings: AppStrings = buildEnglishStrings()

private fun buildEnglishStrings(): AppStrings = AppStrings().apply {
    welcomeTitle = "👋 Welcome to Joggin!"
    whatsYourName = "What's your name?"
    enterYourName = "Enter your name"
    letsGo = "Let's go!"
    hintAchievements = "Achievements"
    hintOptions = "Options"
    mapLocationOff = "Turn on Location to centre the map"
    tabMedals = "Medals"
    tabMap = "Map"
    tabActivity = "Activity"
    tabOpenOptions = "Open options"
    tabOpenMedals = "Open achievements"
    tabOpenActivity = "Open activity history"
    tabBackToMap = "Back to the map"
    statTime = "Time"
    statDistanceKm = "Dist (km)"
    statKmh = "km/h"
    resume = "Resume"
    pause = "Pause"
    endRun = "End Run"
    notifRunning = "Joggin"
    notifPaused = "Paused"
    notifChannelName = "Joggin Tracking"
    steps = "steps"
    walk = "Walk"
    run = "Run"
    cycle = "Cycle"
    pastRuns = "Activity History"
    newest = "Newest"
    oldest = "Oldest"
    noRunsYet = "No runs yet.\nComplete your first activity!"
    pastRunsCount = { n -> "$n past runs" }
    welcomeUser = { name -> "Welcome, $name 👋" }
    noGpsData = "No GPS data"
    timerBasedActivity = "Timer-based activity"
    today = "Today"
    duration = "Duration"
    km = "km"
    kcal = "kcal"
    na = "N/A"
    stepsCount = { n -> "👟 $n steps" }
    share = "Share"
    remove = "Remove"

    titlePlaceholder = "Name this run"
    complete = { label -> "$label Complete" }
    activity = "Activity"
    time = "Time"
    distance = "Distance"
    avgSpeed = "Avg Speed"
    maxSpeed = "Max Speed"
    minSpeed = "Min Speed"
    calories = "Calories"
    done = "Done"
    start = "Start"
    finish = "Finish"
    options = "Options"
    appTheme = "App Theme"
    routeColour = "Route colour"
    sharing = "Sharing"
    includeMapWhenSharing = "Include map when sharing"
    toggleMapShareOn = "Map shared with friends"
    toggleMapShareOff = "Map hidden when sharing"
    toggleBuddyLinkOn = "Buddy Link on"
    toggleBuddyLinkOff = "Buddy Link off"
    toggleShareRouteOn = "Route shared"
    toggleShareRouteOff = "Location only"
    buddyLinkExplain = "Lets a chosen friend see where you are."
    shareRouteExplain = "Your buddy sees the path you take, not just a dot."
    mapShareExplain = "Adds a map picture to the activity you share."
    clearAllRuns = "Clear all runs"
    recentRunsChartDesc = "Show recent runs summary"
    statsTabRecent = "Recent"
    statsTabRecords = "Records"
    statsTabTrends = "Trends"
    recFastest1k = "Fastest 1 km"
    recFastest5k = "Fastest 5 km"
    recLongestDist = "Longest distance"
    recLongestTime = "Longest time"
    recMostSteps = "Most steps"
    shareSwitchLabel = "Share location"
    shareSwitchExplain = "Sharing works both ways: you and a buddy see each other's location and route only when you have both switched it on."
    shareBothOn = "On both ways: you can see each other"
    shareWaiting = { n -> "Waiting for $n to switch you on. Neither of you can see the other yet." }
    shareTheyAsk = { n -> "$n has switched you on. Switch on to see each other." }
    shareSwitchOnFirst = { n -> "Switch on sharing with $n to see each other." }
    shareOff = "Off: neither of you can see the other"
    shareWarnTitle = "This link is one-way"
    shareWarnBody = "Anyone who gets this link can see your location for up to 1 hour, and you will not see theirs. It shows where you are now, follows you only while an activity is running, and otherwise changes when you send a new ping. Send it only to someone you know and trust. You can stop it at any time."
    climb = "Climb"
    descent = "Descent"
    statClimbM = "m climb"
    unitMetres = "m"
    elevationTitle = "Elevation"
    elevationRange = { low, high -> "Lowest $low, highest $high from the start" }
    recBiggestClimb = "Biggest climb"
    sameRoute = "Same route"
    routeAhead = { t -> "$t ahead of your best" }
    routeBehind = { t -> "$t behind your best" }
    routeLevel = "Level with your best"
    routeNewBest = { t -> "New best, $t faster" }
    routeSlower = { t -> "$t slower than your best" }
    routeTied = "You matched your best time"
    coachSeconds = { s -> if (s == 1) "1 second" else "$s seconds" }
    medalGold = "🥇 Gold medal: your fastest time on this route"
    medalSilver = "🥈 Silver medal: your second fastest time on this route"
    oldRouteTitle = "Compared with your best before"
    oldRouteShow = "Show route"
    oldRouteHide = "Hide route"
    trendClimbWeek = "Climb this week"
    trendClimbMonth = "Climb this month"
    recNone = "No records yet for this activity"
    trendWeeklyTitle = "Distance per week"
    trendThisWeek = "This week"
    trendThisMonth = "This month"
    trendCurrentStreak = "Current streak"
    trendLongestStreak = "Longest streak"
    trendDays = { n -> if (n == 1) "1 day" else "$n days" }
    trendWeekOf = { date, dist -> "Week of $date: $dist" }
    showAllRuns = "Show all"
    showRecentOnly = "Show less"
    shareApp = "Share App"
    shareAppWithFriends = "Share Joggin with friends"
    shareAppSubtitle = "Send a download link via WhatsApp, SMS, etc."
    privacyTitle = "Your data"
    privacyLead = "Joggin does not sell your data. Not to advertisers, not to data brokers, not to anyone."
    privacyCollectsIntro = "The app only collects what it needs to work:"
    privacyPoints = listOf(
        "Your location and route:" to "to measure distance, pace, height and splits, and to draw your map.",
        "Your username, buddies and shared location:" to "only when you use buddy features. Your location is shared only with buddies you've accepted and anyone who has a share link you created. If you go public, anyone using Joggin can find your profile.",
        "Cheers, invites and alerts:" to "so they can reach your buddies' phones.",
    )
    privacyNoTracking = "No adverts. No tracking. No analytics. No profiling."
    privacyWhy = "Many free apps are paid for with your personal information. Joggin is made for people who don't want that trade."
    privacyDelete = "You can remove your account data at any time with \"Delete my Buddy Link data\"."
    backupRuns = "Backup Runs"
    backupRunsSubtitle = "Export all runs as a JSON file for recovery. Keep it private: it can restore your Buddy Link."
    restoreRuns = "Restore Runs"
    restoreRunsSubtitle = "Pick a backup file to import runs"
    restoredCount = { n -> "Restored $n run(s)" }
    restoredWithExercise = { runs, exercise -> "Restored $runs run(s) + $exercise exercise item(s)" }
    restoreFailed = "Failed to restore — invalid file"
    restoreBuddyTitle = "Restore Buddy Link too?"
    restoreBuddyBody = { id -> "This backup also holds a Buddy Link account ($id). Restoring it brings back that account's buddies, and they will see your location whenever you share. Only do this if the backup is your own." }
    restoreBuddyAdopt = "Restore buddies"
    restoreBuddySkip = "Runs only"
    colorLightGreen = "Light Green"
    colorBlue = "Blue"
    colorOrange = "Orange"
    colorRed = "Red"
    colorPurple = "Purple"
    colorWhite = "White"
    myProfile = "My Profile"
    profilePicture = "Profile picture"
    tapToChangePhoto = "Tap to change photo"
    rotatePhoto = "Rotate"
    yourName = "Your name"
    save = "Save"
    cancel = "Cancel"
    tapToSetName = "Tap to set your name"
    language = "Language"
    diagnostics = "Diagnostics"
    aboutMeTitle = "About me"
    aboutMeBody = "Hi! I'm an independent developer, and my focus is simple: to get everyone exercising and feeling healthier.\n\n" +
        "I also hope Joggin helps you meet new and wonderful people who share a love of exercise, so we can set goals and motivate one another.\n\n" +
        "Whether you walk, run or ride, every step counts. Thank you for being here, and enjoy the journey!"
    all = "All"
    noLogEntries = "No log entries yet"
    shareLog = "📤 Share Log"
    clearLog = "🗑 Clear Log"
    myAchievements = "My Achievements"
    percentComplete = { p -> "$p% complete" }
    progressCount = { e, t -> "$e / $t" }
    completedMedals = { n -> "🏅 Completed Medals ($n)" }
    earnedOn = { date -> "✓ Earned $date" }
    dismiss = "Dismiss"
    sortLabel = "Sort:"
    sortDefault = "Default"
    sortAlmostDone = "Almost Done"
    sortEarned = "Earned"
    sortOutstanding = "Outstanding"
    achEarnedHeader = "Earned"
    achOutstandingHeader = "Outstanding"
    achNoneInCategory = "Nothing here yet"
    trophyCaseWaiting = "Your trophy case is waiting!"
    completeFirstActivity = "Complete your first activity\nto start earning badges."
    startAnActivity = "Start an Activity"
    unitKm = "km"
    unitDays = "days"
    catAll = "All"
    catWalking = "Walking"
    catRunning = "Running"
    catCycling = "Cycling"
    levelNotYet = "Not earned yet"
    levelAllEarned = "You have earned every level here. 🎉"
    levelWhatCounts = "What counts"
    levelsEarned = { done, all -> "$done of $all levels earned" }
    levelToGo = { left, medal -> "$left to go to reach $medal" }
    levelBestSoFar = { best, target, medal -> "Next: $medal. Your best is $best of $target" }
    levelRule = { unit ->
        when (unit) {
            "km_single" -> "The distance of one activity. Hills don't add extra."
            "km_total" -> "The distance of every activity added together. Each 10 m you climb adds an extra 0.1 km."
            "km_day" -> "All activities of this type on the same day added together. Hills don't add extra."
            "days_streak" -> "The most days in a row on which you recorded an activity."
            "m_single" -> "The metres climbed in one activity: walk, run or ride."
            "m_total" -> "The metres climbed in all your activities added together."
            else -> "A one-off medal. It has no levels."
        }
    }
    saverChip = "Save battery"
    saverChipOn = "Saving battery"
    saverTitle = "Save battery"
    saverExplain = "When this is on:\n\n• During an activity the screen turns black and dim after 15 seconds, showing time and distance. Tap to see the map.\n• Buddies get your live position every 30 seconds instead of 10.\n• The notification updates every 5 seconds.\n\nYour route, distance, climb and voice coaching are recorded as normal.\n\nTip: locking your screen saves the most."
    saverTurnOn = "Turn on"
    saverTurnOff = "Turn off"
    saverPhoneSettings = "Phone battery settings"
    saverTapForMap = "Saving battery · tap to show the map"
    powerWarnTitle = "Phone power saving is on"
    powerWarnBody = "It may stop your route recording when the screen is off. Turn it off in your battery settings for a complete route. You can use Save battery in Joggin instead."
    powerWarnSettings = "Open battery settings"
    powerWarnStart = "Start anyway"
    catClimbing = "Climbing"
    hillBoost = "Hill boost"
    darkMode = "Dark mode"
    manualButton = "Add a route by hand"
    manualAddTitle = "Add a route"
    manualEditTitle = "Edit route"
    manualHintStart = "Press and hold on the map to set your start."
    manualHintDraw = "Tap to add points. Hold to place or move one.\nTap the green start to close a loop."
    manualHintFinished = "Hold a point or the line to move it."
    manualHintSelected = "Delete this point, or tap the map to deselect."
    manualUndo = "Undo"
    manualDeletePoint = "Delete point"
    manualFinish = "Finished"
    manualAddMore = "Add points"
    manualWhen = "When"
    manualRoughTime = "Rough time"
    manualHours = "Hours"
    manualMinutes = "Mins"
    manualNotCounted = "Saved as added by hand. It does not count towards achievements, targets, records or medals."
    manualDiscard = "Discard your changes to this route?"
    manualDiscardYes = "Discard"
    manualKeepEditing = "Keep editing"
    manualBadge = "By hand"
    manualBanner = "ADDED BY HAND • not tracked by GPS"
    manualEditRoute = "Edit"
    catStreaks = "Streaks"
    catSpecial = "Special"
    tierBronze = "BRONZE"
    tierSilver = "SILVER"
    tierGold = "GOLD"
    tierSpecial = "SPECIAL"
    motivations = listOf(
        "Keep going! You're crushing it! 🔥",
        "Every step counts — you're doing great! 💪",
        "Legends are made one activity at a time! ⚡",
        "Your next badge is just around the corner! 🏅",
    )

    // ── Buddy Link ──────────────────────────────────────────────────────────
    buddyLink = "Buddy Link"
    buddyLinkEnable = "Enable Buddy Link"
    buddyLinkConsentTitle = "Share your location with a buddy"
    buddyLinkConsentBody = "When on, your linked buddy can see where you are so they can keep you safe, only while you both have Buddy Link on and location enabled. Live updates are sent only while an activity is running. Otherwise your location is sent once when you open the app, or when a buddy asks while it is open. Either of you can stop or unlink at any time."
    buddyLinkConsentAgree = "I understand, enable"
    buddyLinkConsentDecline = "Not now"
    buddyInviteShareBody = { name, appLink, httpsLink ->
        "$name wants to link with you on Joggin as a safety buddy.\n\n" +
        "Already have Joggin installed? Tap to open the app and connect:\n$appLink\n\n" +
        "Otherwise tap this link (install Joggin first, then tap again):\n$httpsLink"
    }
    buddyInviteDialogTitle = "Buddy invite"
    buddyInviteDialogBody = { who -> "$who invited you to be safety buddies on Joggin. Accept to share location while you're both out." }
    buddyInviteAccept = "Accept"
    buddyInviteIgnore = "Ignore"
    buddyInvites = "Invites"
    buddyInviteRemove = "Remove"
    buddyInviteFrom = { who -> "From $who" }
    buddyInviteAcceptedToast = "Buddy added"
    buddyInviteRequestSent = { who -> "Request sent — $who needs to accept" }
    buddyInviteNeedsEnable = "Turn on Buddy Link to accept this invite."
    buddyBuddies = "Buddies"
    buddyBlocked = "Blocked"
    buddyAccept = "Accept"
    buddyDecline = "Decline"
    buddyRemove = "Remove"
    buddyBlock = "Block"
    buddyUnblock = "Unblock"
    buddyRemoveConfirm = "Unlink this buddy? Location sharing stops for both of you."
    buddyBlockConfirm = "Block them? They can't find you by username or send you requests, and a buddy won't see your location or cheers. You can unblock them at any time."
    reportAction = "Report"
    reportTitle = { name -> "Report $name" }
    reportExplain = "Choose a reason. The report goes to the developer and they are blocked straight away. They aren't told who reported them."
    reportName = "Offensive name"
    reportPicture = "Offensive picture"
    reportHarassment = "Harassment or unwanted requests"
    reportOther = "Something else"
    reportSent = "Report sent. They are now blocked."
    reportFailed = "They are blocked, but the report wasn't sent. Check your connection and try again."
    reportClose = "Close"
    usernameTitle = "Username"
    usernameHint = "Choose a username"
    usernameRules = "3 to 20 letters, numbers or _. You can't change it later."
    usernamePrivate = "Private: nobody can find you by searching"
    usernamePublic = "Public: anyone who types your username can find you"
    usernamePublicLabel = "Public"
    usernameConfirmTitle = "Go public?"
    usernameConfirmBody = { name -> "Anyone who types @$name will see that name and your initial, or your profile picture if Show my picture to others is on. They can send you a buddy request. Your location and activities are not shown. You can go private again at any time." }
    usernameConfirm = "Go public"
    usernameCancel = "Cancel"
    usernamePermanent = { name -> "@$name will be your username for good: you can't change it later." }
    usernameTaken = "That username isn't available"
    usernameFailed = "Couldn't save. Check your connection and try again"
    usernameFindTitle = "Find someone by username"
    usernameSearch = "Search"
    usernameSearching = "Searching…"
    usernameNotFound = "No public user with that username"
    usernameIsYou = "That's you"
    usernameAddBuddy = "Add buddy"
    statsBadgeSwitch = "Show my stats badge"
    statsBadgeExplain = "Anyone who finds your username sees your total distance, activities and achievements (walking and running only)"
    statsBadgeTitle = "Badge of honour"
    statsBadgeKm = "km in total"
    statsBadgeActivities = "activities"
    statsBadgeAchievements = "achievements"
    statsBadgeOnFoot = "Walking and running"
    usernameAlreadyBuddy = "Already your buddy"
    usernameRequestSent = "Request sent"
    usernameConnected = "You're now buddies"
    buddyDeleteData = "Delete my Buddy Link data"
    buddyDeleteConfirm = "Delete all your Buddy Link data (identity, links, shared location) and turn Buddy Link off? This can't be undone."
    buddyDeleteFailed = "Your Buddy Link data wasn't fully deleted. Check your connection, turn Buddy Link on and try again."
    buddyHistoryShow = "Show history"
    buddyHistoryHide = "Hide history"
    buddyStatusSharing = "Sharing"
    buddyStatusUnavailable = "Unavailable"
    buddyStatusPending = "Waiting to accept"
    buddyRequestLocation = "Request location now"
    buddyBroadcastOn = "Buddy Link active — broadcast on"
    buddyEyesOnYou = "A buddy can see your location"
    buddyUnlinkedWarning = { name -> "$name stopped sharing their location" }
    buddyPermissionNeeded = "Buddy Link needs location permission. Allow it in Settings, then turn Buddy Link on again."
    buddyOpenSettings = "Open Settings"
    buddyEnablePending = "Checking permissions…"
    buddyEventsChannelName = "Buddy Link updates"
    buddyNotifRequestTitle = "New buddy request"
    buddyNotifLockScreen = "New Buddy Link update. Unlock to see it."
    buddyCheerButton = "💪  Send a cheer"
    buddyNotifRequestBody = "Someone wants to link with you on Buddy Link"
    buddyNotifRequestFrom = { name -> "$name wants to buddy up" }
    buddyYourCode = "Your Buddy code"
    buddyCodeCopy = "Copy"
    buddyCodeCopied = "Code copied"
    buddyCodeShare = "Send Buddy Invite"
    buddyShareSubject = "Add me on Joggin as a safety buddy"
    buddyEnterCodeHint = "Enter a friend's code"
    buddyConnect = "Add Buddy"
    buddyShowCode = "Show Buddy Code"
    buddyAddByCode = "Add a buddy by code"
    multiwalkTitle = "Multiwalk"
    multiwalkCaption = "Use this to add buddies privately, without being found in search"
    buddyInviteSent = "Invite sent"
    buddyCodeInvalid = "That code isn't valid"
    buddyCodeUnknown = "No one found with that code"
    buddyAlreadyConnected = "You're already connected or a request is pending"
    buddySelfInvite = "That's your own code"
    buddyMemberSince = { date -> "Member since $date" }
    buddyNotifAcceptedTitle = "Buddy request accepted"
    buddyNotifAcceptedBody = { name -> "$name is now your buddy" }
    buddyNotifUnlinkedTitle = "Buddy unlinked"
    buddyNotifOnlineTitle = "Buddy online"
    buddyNotifOnlineBody = { name -> "Your buddy, $name, is online" }
    buddyToggleDesc = { on -> "Buddy Link, ${if (on) "on" else "off"}. Double-tap to toggle." }
    buddyActionDesc = { action, name -> "$action $name" }
    buddyLocateLinkOff = { name -> "$name's Buddy Link is off, so their location can't be shown." }
    buddyLocateSharingOff = { name -> "$name isn't sharing their location right now — their GPS may be off or their app isn't open. Ask them to turn on location and open the app." }
    buddyLocateUnavailable = { name -> "$name's location is unavailable — no recent fix (last seen too long ago). Ask them to open the app." }
    buddyLocateDesc = { name -> "Locate $name. Double-tap to centre the map on their location, or hear why it can't be shown." }
    buddyCheerDesc = { name -> "Cheer $name. Double-tap to send encouragement." }
    buddyCheerSent = { name -> "💪 Cheer sent to $name!" }
    buddyCheerCooldown = "Hold on a moment before cheering again."
    buddyCheerDailyCap = "You've sent plenty of cheers today."
    buddyCheerReceived = { name -> "💪 $name is cheering you on!" }
    buddyNotifCheerTitle = { name -> "💪 $name is cheering you on!" }
    buddyNotifCheerBody = "Tap to open Joggin."
    runTogetherJoin = { type, name -> when (type) {
        1 -> "Join a run together with: $name"
        2 -> "Join a ride together with: $name"
        else -> "Join a walk together with: $name"
    } }
    runTogetherSendBody = { name -> "$name gets an invite. If they accept, the activity starts on both phones. $name sees your route live on their map until your activity ends, and their phone keeps a copy of it with that activity in their history. Buddies who already see your location can also see this route while the activity lasts." }
    runTogetherChoose = { type -> when (type) {
        1 -> "Join a run together…"
        2 -> "Join a ride together…"
        else -> "Join a walk together…"
    } }
    runTogetherPickTitle = { type -> when (type) {
        1 -> "Who do you want to run with?"
        2 -> "Who do you want to ride with?"
        else -> "Who do you want to walk with?"
    } }
    runTogetherNobodyOnline = "You have no buddies to invite yet. Add one with their Buddy code."
    runTogetherInvite = { type -> when (type) {
        1 -> "Invite to a run"
        2 -> "Invite to a ride"
        else -> "Invite to a walk"
    } }
    inviteBlockOther = "You already have an invite out. Wait for the answer, or cancel it first."
    inviteBlockBusy = "Finish your current activity first."
    buddyStatusOnline = "Online · sharing"
    buddyStatusIDontShare = "You're not sharing with them"
    buddyStatusTheyDontShare = "Not sharing with you yet"
    buddyStatusOffline = "Offline"
    buddyOpenPageDesc = { name -> "Open $name's page" }
    buddyPageBack = "Back"
    buddyPageStats = "Stats"
    buddyStatMemberSince = "Member since"
    buddyStatBuddiesSince = "Buddies since"
    buddyStatRunsTogether = "Done together"
    buddyTogetherCount = { n -> if (n == 1) "1 activity" else "$n activities" }
    buddyPageSharing = "Sharing & location"
    buddyShowOnMap = "Show on map"
    buddyPageRecentRuns = "Recent activities together"
    buddyPageNoRuns = "No activities together yet. Send an invite!"
    buddyPageManage = "Report, remove or block"
    buddyRouteLegend = { name -> "$name's route" }
    heightColours = "Height"
    heightFromStart = "0 m = where you started"
    heightStartLine = "Start height"
    targetRingsHomeTitle = "Rings on the home screen"
    targetRingsHomeOn = "Show"
    targetRingsHomeOff = "Hide"
    targetRingsHomeExplain = "Shows your exercise target progress as rings above the start button."
    runTogetherSend = "Send invite"
    runTogetherInviteTitle = { type, name -> when (type) {
        1 -> "$name wants to run together"
        2 -> "$name wants to ride together"
        else -> "$name wants to walk together"
    } }
    runTogetherInviteBody = { name -> "If you accept, your activity starts now. $name sees your route live on their map until your activity ends, and their phone keeps a copy of it with that activity in their history. Buddies who already see your location can also see this route while the activity lasts." }
    runTogetherAccept = "Accept and start"
    runTogetherNotNow = "Not now"
    runTogetherWaiting = { name -> "Waiting for $name…" }
    runTogetherWaitingGroup = { joined, waiting -> if (joined == 0) "Waiting for $waiting buddies…" else "$joined joined · waiting for $waiting" }
    runTogetherSendTo = { n -> "Send to $n" }
    runTogetherMaxPicked = { n -> "Up to $n buddies in one multiwalk." }
    runTogetherAlsoInvited = { names, others ->
        val parts = names + (if (others == 1) listOf("1 other") else if (others > 1) listOf("$others others") else emptyList())
        "Also invited: ${parts.joinToString(", ")}." + (if (names.isNotEmpty()) " Your buddies among them who accept also see your route live and keep a copy in their history." else "") + if (others > 0) " You only see people on the map who are your buddies." else ""
    }
    multiwalkStart = "Start a multiwalk"
    runTogetherDeclined = { name -> "$name can't join right now." }
    runTogetherNoAnswer = { name -> "$name didn't answer." }
    runTogetherSendFailed = "The invite couldn't be sent. Check your connection and try again."
    runTogetherNotifAccepted = { name -> "$name accepted. Open Joggin to start." }
    shareLiveTitle = "Share my location"
    shareLiveCreate = "Create share link"
    shareLiveLabelHint = "Optional label (e.g. Evening run)"
    shareLiveRemaining = { remaining -> "Link active for $remaining" }
    shareLiveStop = "Stop sharing"
    shareLiveCopy = "Copy link"
    shareLiveShareSubject = "My location on Joggin"
    shareLiveShareBody = { url -> "See where I am: $url" }
    shareLiveSharePill = "Share"
    shareLiveStopPill = "Stop"
    buddyPhotoLabel = "Show my picture to others"
    buddyPhotoExplain = "Buddies see your profile picture on their map, and so does anyone who finds your username while you are public. Off: they see your initial, and the picture is removed from the server."
    buddyPhotoOn = "Picture shared"
    buddyPhotoOff = "Picture private"
    shareLinkPing = "Send new ping"
    shareLinkPingSent = "Ping sent"
    shareLinkPingFailed = "Couldn't send the ping. Check location and connection."
    shareLinkCreated = "Share link created"
    shareLinkCopied = "Link copied"
    shareLinkStopped = "Sharing stopped"
    shareLinkCreateFailed = "Couldn't create the link — try again"
    shareLinkStopFailed = "Couldn't stop sharing — try again"
    achievementChannelName = "Achievements"
    achievementNotifTitle = "Achievement unlocked 🏅"
    achievementNotifBody = { name -> "You earned \"$name\"!" }
    buddyRequestCooldown = "Requested — please wait"
    buddyEventsLowChannelName = "Buddy Link activity"
    cheerChannelName = "Cheers"
    buddyNotifLocationSharedTitle = "Location shared"
    buddyNotifLocationSharedBody = "A buddy requested your location just now"
    buddyLinkExpired = "This invite has expired — ask your buddy for a new one"
    buddyLinkInvalid = "This invite link is not valid"
    buddyUnavailableBackend = "Buddy Link is temporarily unavailable"
    buddyChannelName = "Buddy Link"
    buddyJustNow = "updated just now"
    buddyMinutesAgo = { min -> "updated $min min ago" }
    buddyShareModeLabel = "Share my route"
    buddyShareModePing = "Location only (ping)"
    buddyShareModeRoute = "Route (path)"
    buddyRouteConsentTitle = "Share your route?"
    buddyRouteConsentBody = "During your activities, your buddy sees the actual path you take, drawn live on their map. This stays on for future activities until you turn Buddy Link off or switch back to location-only."
    buddyRouteConsentAgree = "I understand, share route"
    buddyRouteConsentDecline = "Cancel"
    buddyRouteActiveTitle = "Route sharing is on"
    buddyRouteActiveBody = "Buddy Link is on and you're sharing your route. Your buddy can see the path you take until you switch back to location-only or turn Buddy Link off."
    buddyRouteActiveAck = "Got it"
    buddyShareModeDesc = { route -> "Share route, ${if (route) "on" else "off"}. Double-tap to toggle." }
    exerciseTargets = "Exercise Targets"
    voiceCoachTitle = "Voice coaching"
    voiceCoachOn = "Every km"
    voiceCoachOff = "Off"
    voiceCoachExplain = "Every kilometre, hear your distance, total time and last-km time — even with the screen off."
    unitsTitle = "Units"
    unitsMiles = "Miles"
    unitsKilometres = "Kilometres"
    unitsKmExplain = "Distances in km and speeds in km/h."
    unitMiles = "mi"
    statMph = "mph"
    statDistanceMi = "Dist (mi)"
    voiceCoachExplainMiles = "Every mile, hear your distance, total time and last-mile time — even with the screen off."
    coachMileCue = { mi, total, split ->
        "${if (mi == 1) "1 mile" else "$mi miles"}. Time $total. Last mile $split."
    }
    exAmountMi = "Target distance (miles)"
    exProgressMi = { cur, goal -> "$cur / $goal mi" }
    statsBadgeMi = "miles in total"
    coachKmCue = { km, total, split ->
        "${if (km == 1) "1 kilometre" else "$km kilometres"}. Time $total. Last kilometre $split."
    }
    coachMinutesSeconds = { m, s ->
        val mins = if (m == 1) "1 minute" else "$m minutes"
        val secs = if (s == 1) "1 second" else "$s seconds"
        if (m == 0) secs else if (s == 0) mins else "$mins $secs"
    }
    coachHoursMinutes = { h, m ->
        val hrs = if (h == 1) "1 hour" else "$h hours"
        if (m == 0) hrs else "$hrs ${if (m == 1) "1 minute" else "$m minutes"}"
    }
    exerciseTargetsSubtitle = "Set at-home goals and track your progress"
    exerciseTargetsEmpty = "No targets yet. Add one to start tracking your at-home exercises and distance goals."
    exTypeSitups = "Sit-ups"
    exTypePushups = "Push-ups"
    exTypeSquats = "Squats"
    exTypeBicepCurls = "Bicep curls"
    exTypeTricepDips = "Tricep dips"
    exTypeLunges = "Lunges"
    exTypeCrunches = "Crunches"
    exTypeBurpees = "Burpees"
    exTypeJumpingJacks = "Jumping jacks"
    exTypePlank = "Plank (seconds)"
    exTypeWalking = "Walking"
    exTypeRunning = "Running"
    exPeriodDaily = "Daily"
    exPeriodWeekly = "Weekly"
    exPeriodMonthly = "Monthly"
    exAddTarget = "Add target"
    exNewTarget = "New target"
    exExerciseLabel = "Exercise"
    exPeriodLabel = "Period"
    exAmountReps = "Target reps"
    exAmountKm = "Target distance (km)"
    exLogReps = "Log"
    exDeductReps = "Deduct"
    exLogRepsTitle = { ex -> "Log $ex" }
    exProgressReps = { cur, goal -> "$cur / $goal reps" }
    exProgressKm = { cur, goal -> "$cur / $goal km" }
    exDone = "Goal met! 🎉"
    exAutoTracked = "Auto-tracked from your runs"
    exLogAmountHint = "Reps done (use - to deduct)"
    exCongratsTitle = "🎉 Target smashed!"
    exCongratsBody = { ex -> "You completed your $ex target. Nice work!" }
    exPersonalTargets = "Personal Targets"
    exPersonalTargetsEmpty = "No completed targets yet. Hit a target and it'll be recorded here with the date."
    exAchievedOn = { date -> "Achieved $date" }
    exTargetSummary = { amount, type, period -> "$amount $type · $period" }
    exAddAnother = "Add another"
    exSaveAll = { n -> if (n == 1) "Save 1 target" else "Save $n targets" }
    exStagedCount = { n -> if (n == 1) "1 target to add" else "$n targets to add" }
    exBadgePersonal = "🎯 Personal"
    exBadgeAchievements = "🏆 Medals"
    exGroupBy = "Group by"
    exGroupDay = "Day"
    exGroupWeek = "Week"
    exGroupMonth = "Month"
    exWeekOf = { date -> "Week of $date" }
    // ── App section / update check (v1.47) ────────────────────────────────────
    appVersionLabel = { v -> "Version $v" }
    updateIconLabel = "Update"
    checkingIconLabel = "Checking…"
    upToDate = "You're up to date"
    updateAvailable = "Update available"
    updateVersionAvailable = { v -> "Version $v available" }
    updateAction = "Update"
    updateLater = "Later"
    updateCheckFailed = "Couldn't check for updates"
}

// ── Greek (formal Modern Greek, monotonic) ─────────────────────────────────────

val GreekStrings: AppStrings = buildGreekStrings()

private fun buildGreekStrings(): AppStrings = AppStrings().apply {
    welcomeTitle = "👋 Καλώς ήρθατε στο Joggin!"
    whatsYourName = "Πώς σας λένε;"
    enterYourName = "Εισαγάγετε το όνομά σας"
    letsGo = "Πάμε!"
    hintAchievements = "Επιτεύγματα"
    hintOptions = "Επιλογές"
    mapLocationOff = "Ενεργοποιήστε την Τοποθεσία για να κεντραριστεί ο χάρτης"
    tabMedals = "Μετάλλια"
    tabMap = "Χάρτης"
    tabActivity = "Ιστορικό"
    tabOpenOptions = "Άνοιγμα επιλογών"
    tabOpenMedals = "Άνοιγμα επιτευγμάτων"
    tabOpenActivity = "Άνοιγμα ιστορικού"
    tabBackToMap = "Πίσω στον χάρτη"
    statTime = "Χρόνος"
    statDistanceKm = "Απόστ. (χλμ)"
    statKmh = "χλμ/ώρα"
    resume = "Συνέχεια"
    pause = "Παύση"
    endRun = "Τερματισμός"
    notifRunning = "Τζόγκιν"
    notifPaused = "Σε παύση"
    notifChannelName = "Παρακολούθηση Τζόγκιν"
    steps = "βήματα"
    walk = "Περπάτημα"
    run = "Τρέξιμο"
    cycle = "Ποδήλατο"
    pastRuns = "Προηγούμενες Δραστηριότητες"
    newest = "Νεότερες"
    oldest = "Παλαιότερες"
    noRunsYet = "Καμία δραστηριότητα ακόμη.\nΟλοκληρώστε την πρώτη σας δραστηριότητα!"
    pastRunsCount = { n -> "$n προηγούμενες δραστηριότητες" }
    welcomeUser = { name -> "Καλώς ήρθατε, $name 👋" }
    noGpsData = "Χωρίς δεδομένα GPS"
    timerBasedActivity = "Δραστηριότητα με χρονόμετρο"
    today = "Σήμερα"
    duration = "Διάρκεια"
    km = "χλμ"
    kcal = "θερμ."
    na = "Μ/Δ"
    stepsCount = { n -> "👟 $n βήματα" }
    share = "Κοινοποίηση"
    remove = "Διαγραφή"

    titlePlaceholder = "Ονομάστε αυτό το δρομολόγιο"
    complete = { label -> "$label — Ολοκληρώθηκε" }
    activity = "Δραστηριότητα"
    time = "Χρόνος"
    distance = "Απόσταση"
    avgSpeed = "Μέση Ταχύτητα"
    maxSpeed = "Μέγιστη Ταχύτητα"
    minSpeed = "Ελάχιστη Ταχύτητα"
    calories = "Θερμίδες"
    done = "Τέλος"
    start = "Αφετηρία"
    finish = "Τερματισμός"
    options = "Επιλογές"
    appTheme = "Θέμα Εφαρμογής"
    routeColour = "Χρώμα Διαδρομής"
    sharing = "Κοινοποίηση"
    includeMapWhenSharing = "Συμπερίληψη χάρτη στην κοινοποίηση"
    toggleMapShareOn = "Κοινή χρήση χάρτη με φίλους"
    toggleMapShareOff = "Απόκρυψη χάρτη κατά την κοινοποίηση"
    toggleBuddyLinkOn = "Σύνδεσμος Φίλου ενεργός"
    toggleBuddyLinkOff = "Σύνδεσμος Φίλου ανενεργός"
    toggleShareRouteOn = "Κοινή χρήση διαδρομής"
    toggleShareRouteOff = "Μόνο τοποθεσία"
    buddyLinkExplain = "Επιτρέπει σε έναν φίλο που επιλέγεις να βλέπει πού βρίσκεσαι."
    shareRouteExplain = "Ο φίλος σου βλέπει τη διαδρομή σου, όχι μόνο ένα σημείο."
    mapShareExplain = "Προσθέτει μια εικόνα χάρτη στη δραστηριότητα που κοινοποιείς."
    clearAllRuns = "Διαγραφή όλων"
    recentRunsChartDesc = "Εμφάνιση σύνοψης πρόσφατων δραστηριοτήτων"
    statsTabRecent = "Πρόσφατα"
    statsTabRecords = "Ρεκόρ"
    statsTabTrends = "Τάσεις"
    recFastest1k = "Ταχύτερο 1 χλμ"
    recFastest5k = "Ταχύτερα 5 χλμ"
    recLongestDist = "Μεγαλύτερη απόσταση"
    recLongestTime = "Μεγαλύτερη διάρκεια"
    recMostSteps = "Περισσότερα βήματα"
    shareSwitchLabel = "Κοινή χρήση τοποθεσίας"
    shareSwitchExplain = "Η κοινή χρήση είναι αμφίδρομη: εσείς και ένας φίλος βλέπετε την τοποθεσία και τη διαδρομή ο ένας του άλλου μόνο όταν την έχετε ενεργοποιήσει και οι δύο."
    shareBothOn = "Ενεργή και από τις δύο πλευρές: βλέπετε ο ένας τον άλλο"
    shareWaiting = { n -> "Αναμονή να σας ενεργοποιήσει ο/η $n. Κανείς δεν βλέπει τον άλλο ακόμα." }
    shareTheyAsk = { n -> "Ο/Η $n σας ενεργοποίησε. Ενεργοποιήστε για να βλέπετε ο ένας τον άλλο." }
    shareSwitchOnFirst = { n -> "Ενεργοποιήστε την κοινή χρήση με τον/την $n για να βλέπετε ο ένας τον άλλο." }
    shareOff = "Ανενεργή: κανείς δεν βλέπει τον άλλο"
    shareWarnTitle = "Αυτός ο σύνδεσμος είναι μονόδρομος"
    shareWarnBody = "Όποιος λάβει τον σύνδεσμο μπορεί να βλέπει την τοποθεσία σας για έως 1 ώρα, χωρίς εσείς να βλέπετε τη δική του. Δείχνει πού βρίσκεστε τώρα, σας ακολουθεί μόνο όσο τρέχει μια δραστηριότητα και αλλιώς αλλάζει όταν στέλνετε νέο στίγμα. Στείλτε τον μόνο σε άτομο που γνωρίζετε και εμπιστεύεστε. Μπορείτε να τον διακόψετε όποτε θέλετε."
    climb = "Ανάβαση"
    descent = "Κατάβαση"
    statClimbM = "μ ανάβαση"
    unitMetres = "μ"
    elevationTitle = "Υψόμετρο"
    elevationRange = { low, high -> "Χαμηλότερο $low, υψηλότερο $high από την αρχή" }
    recBiggestClimb = "Μεγαλύτερη ανάβαση"
    sameRoute = "Ίδια διαδρομή"
    routeAhead = { t -> "$t μπροστά από το καλύτερό σας" }
    routeBehind = { t -> "$t πίσω από το καλύτερό σας" }
    routeLevel = "Ισόπαλα με το καλύτερό σας"
    routeNewBest = { t -> "Νέο ρεκόρ, $t ταχύτερα" }
    routeSlower = { t -> "$t πιο αργά από το καλύτερό σας" }
    routeTied = "Ισοφαρίσατε τον καλύτερο χρόνο σας"
    coachSeconds = { s -> if (s == 1) "1 δευτερόλεπτο" else "$s δευτερόλεπτα" }
    medalGold = "🥇 Χρυσό μετάλλιο: ο ταχύτερος χρόνος σας σε αυτή τη διαδρομή"
    medalSilver = "🥈 Ασημένιο μετάλλιο: ο δεύτερος ταχύτερος χρόνος σας σε αυτή τη διαδρομή"
    oldRouteTitle = "Σύγκριση με την προηγούμενη καλύτερη"
    oldRouteShow = "Εμφάνιση"
    oldRouteHide = "Απόκρυψη"
    trendClimbWeek = "Ανάβαση εβδομάδας"
    trendClimbMonth = "Ανάβαση μήνα"
    recNone = "Δεν υπάρχουν ρεκόρ ακόμα για αυτή τη δραστηριότητα"
    trendWeeklyTitle = "Απόσταση ανά εβδομάδα"
    trendThisWeek = "Αυτή την εβδομάδα"
    trendThisMonth = "Αυτόν τον μήνα"
    trendCurrentStreak = "Τρέχον σερί"
    trendLongestStreak = "Μεγαλύτερο σερί"
    trendDays = { n -> if (n == 1) "1 ημέρα" else "$n ημέρες" }
    trendWeekOf = { date, dist -> "Εβδομάδα $date: $dist" }
    showAllRuns = "Εμφάνιση όλων"
    showRecentOnly = "Εμφάνιση λιγότερων"
    shareApp = "Κοινοποίηση Εφαρμογής"
    shareAppWithFriends = "Μοιραστείτε το Joggin με φίλους"
    shareAppSubtitle = "Στείλτε σύνδεσμο λήψης μέσω WhatsApp, SMS κ.λπ."
    privacyTitle = "Τα δεδομένα σας"
    privacyLead = "Το Joggin δεν πουλά τα δεδομένα σας. Ούτε σε διαφημιστές, ούτε σε μεσίτες δεδομένων, ούτε σε κανέναν."
    privacyCollectsIntro = "Η εφαρμογή συλλέγει μόνο ό,τι χρειάζεται για να λειτουργήσει:"
    privacyPoints = listOf(
        "Την τοποθεσία και τη διαδρομή σας:" to "για τη μέτρηση απόστασης, ρυθμού, υψομέτρου και χρόνων ανά χιλιόμετρο, και για να σχεδιάσει τον χάρτη σας.",
        "Το όνομα χρήστη, τους φίλους σας και την κοινή τοποθεσία:" to "μόνο όταν χρησιμοποιείτε τις λειτουργίες φίλων. Την τοποθεσία σας βλέπουν μόνο φίλοι που έχετε αποδεχτεί και όποιος έχει σύνδεσμο κοινής χρήσης που δημιουργήσατε. Αν γίνετε δημόσιοι, όποιος χρησιμοποιεί το Joggin μπορεί να βρει το προφίλ σας.",
        "Ενθαρρύνσεις, προσκλήσεις και ειδοποιήσεις:" to "για να φτάνουν στα τηλέφωνα των φίλων σας.",
    )
    privacyNoTracking = "Χωρίς διαφημίσεις. Χωρίς παρακολούθηση. Χωρίς αναλύσεις. Χωρίς προφίλ."
    privacyWhy = "Πολλές δωρεάν εφαρμογές πληρώνονται με τα προσωπικά σας στοιχεία. Το Joggin φτιάχτηκε για όσους δεν θέλουν αυτή την ανταλλαγή."
    privacyDelete = "Μπορείτε να διαγράψετε τα δεδομένα του λογαριασμού σας ανά πάσα στιγμή με το «Διαγραφή των δεδομένων μου Buddy Link»."
    backupRuns = "Αντίγραφο Ασφαλείας"
    backupRunsSubtitle = "Εξαγωγή όλων των δραστηριοτήτων σε αρχείο JSON. Κρατήστε το ιδιωτικό: μπορεί να επαναφέρει τον Σύνδεσμο Φίλου σας."
    restoreRuns = "Επαναφορά Δραστηριοτήτων"
    restoreRunsSubtitle = "Επιλέξτε ένα αρχείο αντιγράφου για εισαγωγή"
    restoredCount = { n -> "Επαναφέρθηκαν $n δραστηριότητες" }
    restoredWithExercise = { runs, exercise -> "Επαναφέρθηκαν $runs δραστηριότητες + $exercise στοιχεία άσκησης" }
    restoreFailed = "Η επαναφορά απέτυχε — μη έγκυρο αρχείο"
    restoreBuddyTitle = "Επαναφορά και του Buddy Link;"
    restoreBuddyBody = { id -> "Αυτό το αντίγραφο περιέχει και λογαριασμό Buddy Link ($id). Με την επαναφορά επιστρέφουν οι φίλοι αυτού του λογαριασμού και θα βλέπουν την τοποθεσία σας όποτε τη μοιράζεστε. Κάντε το μόνο αν το αντίγραφο είναι δικό σας." }
    restoreBuddyAdopt = "Επαναφορά φίλων"
    restoreBuddySkip = "Μόνο δραστηριότητες"
    colorLightGreen = "Ανοιχτό Πράσινο"
    colorBlue = "Μπλε"
    colorOrange = "Πορτοκαλί"
    colorRed = "Κόκκινο"
    colorPurple = "Μοβ"
    colorWhite = "Λευκό"
    myProfile = "Το Προφίλ μου"
    profilePicture = "Φωτογραφία προφίλ"
    tapToChangePhoto = "Πατήστε για αλλαγή φωτογραφίας"
    rotatePhoto = "Περιστροφή"
    yourName = "Το όνομά σας"
    save = "Αποθήκευση"
    cancel = "Άκυρο"
    tapToSetName = "Πατήστε για να ορίσετε το όνομά σας"
    language = "Γλώσσα"
    diagnostics = "Διαγνωστικά"
    aboutMeTitle = "Σχετικά με εμένα"
    aboutMeBody = "Γεια σας! Είμαι ανεξάρτητος προγραμματιστής και ο στόχος μου είναι απλός: να ασκούνται όλοι και να νιώθουν πιο υγιείς.\n\n" +
        "Ελπίζω επίσης το Joggin να σας βοηθήσει να γνωρίσετε νέους και υπέροχους ανθρώπους που αγαπούν την άσκηση, ώστε να βάζουμε στόχους και να παρακινούμε ο ένας τον άλλον.\n\n" +
        "Είτε περπατάτε, είτε τρέχετε, είτε κάνετε ποδήλατο, κάθε βήμα μετράει. Σας ευχαριστώ που είστε εδώ και καλή διαδρομή!"
    all = "Όλα"
    noLogEntries = "Δεν υπάρχουν καταχωρίσεις ακόμη"
    shareLog = "📤 Κοινοποίηση Αρχείου"
    clearLog = "🗑 Διαγραφή Αρχείου"
    myAchievements = "Τα Επιτεύγματά μου"
    percentComplete = { p -> "$p% ολοκληρώθηκε" }
    progressCount = { e, t -> "$e / $t" }
    completedMedals = { n -> "🏅 Ολοκληρωμένα Μετάλλια ($n)" }
    earnedOn = { date -> "✓ Κερδήθηκε $date" }
    dismiss = "Κλείσιμο"
    sortLabel = "Ταξινόμηση:"
    sortDefault = "Προεπιλογή"
    sortAlmostDone = "Σχεδόν Έτοιμα"
    sortEarned = "Κερδισμένα"
    sortOutstanding = "Εκκρεμή"
    achEarnedHeader = "Κερδισμένα"
    achOutstandingHeader = "Σε εξέλιξη"
    achNoneInCategory = "Τίποτα εδώ ακόμα"
    trophyCaseWaiting = "Η προθήκη τροπαίων σας περιμένει!"
    completeFirstActivity = "Ολοκληρώστε την πρώτη σας δραστηριότητα\nγια να κερδίσετε διακριτικά."
    startAnActivity = "Ξεκινήστε Δραστηριότητα"
    unitKm = "χλμ"
    unitDays = "ημέρες"
    catAll = "Όλα"
    catWalking = "Περπάτημα"
    catRunning = "Τρέξιμο"
    catCycling = "Ποδηλασία"
    levelNotYet = "Δεν έχει κερδηθεί ακόμα"
    levelAllEarned = "Κερδίσατε όλα τα επίπεδα. 🎉"
    levelWhatCounts = "Τι μετράει"
    levelsEarned = { done, all -> "$done από $all επίπεδα" }
    levelToGo = { left, medal -> "Απομένουν $left για: $medal" }
    levelBestSoFar = { best, target, medal -> "Επόμενο: $medal. Το καλύτερό σας είναι $best από $target" }
    levelRule = { unit ->
        when (unit) {
            "km_single" -> "Η απόσταση μίας δραστηριότητας. Οι ανηφόρες δεν μετράνε επιπλέον."
            "km_total" -> "Η απόσταση όλων των δραστηριοτήτων μαζί. Κάθε 10 μ ανάβασης προσθέτουν 0,1 χλμ."
            "km_day" -> "Όλες οι δραστηριότητες αυτού του είδους την ίδια ημέρα. Οι ανηφόρες δεν μετράνε επιπλέον."
            "days_streak" -> "Οι περισσότερες συνεχόμενες ημέρες με δραστηριότητα."
            "m_single" -> "Τα μέτρα ανάβασης σε μία δραστηριότητα: περπάτημα, τρέξιμο ή ποδήλατο."
            "m_total" -> "Τα μέτρα ανάβασης σε όλες τις δραστηριότητες μαζί."
            else -> "Μοναδικό μετάλλιο, χωρίς επίπεδα."
        }
    }
    saverChip = "Εξοικονόμηση"
    saverChipOn = "Εξοικονόμηση ενεργή"
    saverTitle = "Εξοικονόμηση μπαταρίας"
    saverExplain = "Όταν είναι ενεργή:\n\n• Κατά τη δραστηριότητα η οθόνη γίνεται μαύρη και χαμηλής φωτεινότητας μετά από 15 δευτερόλεπτα, με τον χρόνο και την απόσταση. Πατήστε για τον χάρτη.\n• Οι φίλοι λαμβάνουν τη θέση σας κάθε 30 δευτερόλεπτα αντί για 10.\n• Η ειδοποίηση ανανεώνεται κάθε 5 δευτερόλεπτα.\n\nΗ διαδρομή, η απόσταση, η ανάβαση και η φωνητική καθοδήγηση καταγράφονται κανονικά.\n\nΣυμβουλή: το κλείδωμα της οθόνης εξοικονομεί τα περισσότερα."
    saverTurnOn = "Ενεργοποίηση"
    saverTurnOff = "Απενεργοποίηση"
    saverPhoneSettings = "Ρυθμίσεις μπαταρίας τηλεφώνου"
    saverTapForMap = "Εξοικονόμηση μπαταρίας · πατήστε για τον χάρτη"
    powerWarnTitle = "Η εξοικονόμηση του τηλεφώνου είναι ενεργή"
    powerWarnBody = "Μπορεί να διακόψει την καταγραφή της διαδρομής όταν η οθόνη είναι σβηστή. Απενεργοποιήστε τη στις ρυθμίσεις μπαταρίας για πλήρη διαδρομή. Μπορείτε να χρησιμοποιήσετε την Εξοικονόμηση του Joggin."
    powerWarnSettings = "Ρυθμίσεις μπαταρίας"
    powerWarnStart = "Έναρξη παρόλα αυτά"
    catClimbing = "Ανάβαση"
    hillBoost = "Μπόνους ανηφόρας"
    darkMode = "Σκοτεινή λειτουργία"
    manualButton = "Προσθήκη διαδρομής με το χέρι"
    manualAddTitle = "Νέα διαδρομή"
    manualEditTitle = "Επεξεργασία διαδρομής"
    manualHintStart = "Πατήστε παρατεταμένα στον χάρτη για την αφετηρία."
    manualHintDraw = "Πατήστε για νέα σημεία. Κρατήστε για τοποθέτηση ή μετακίνηση.\nΠατήστε την πράσινη αφετηρία για κλειστή διαδρομή."
    manualHintFinished = "Κρατήστε ένα σημείο ή τη γραμμή για μετακίνηση."
    manualHintSelected = "Διαγράψτε το σημείο ή πατήστε τον χάρτη για αποεπιλογή."
    manualUndo = "Αναίρεση"
    manualDeletePoint = "Διαγραφή σημείου"
    manualFinish = "Τέλος"
    manualAddMore = "Νέα σημεία"
    manualWhen = "Πότε"
    manualRoughTime = "Χρόνος περίπου"
    manualHours = "Ώρες"
    manualMinutes = "Λεπτά"
    manualNotCounted = "Αποθηκεύεται ως χειροκίνητη. Δεν μετράει σε επιτεύγματα, στόχους, ρεκόρ ή μετάλλια."
    manualDiscard = "Απόρριψη των αλλαγών στη διαδρομή;"
    manualDiscardYes = "Απόρριψη"
    manualKeepEditing = "Συνέχεια"
    manualBadge = "Με το χέρι"
    manualBanner = "ΠΡΟΣΤΕΘΗΚΕ ΜΕ ΤΟ ΧΕΡΙ • χωρίς καταγραφή GPS"
    manualEditRoute = "Αλλαγή"
    catStreaks = "Σερί"
    catSpecial = "Ειδικά"
    tierBronze = "ΧΑΛΚΙΝΟ"
    tierSilver = "ΑΣΗΜΕΝΙΟ"
    tierGold = "ΧΡΥΣΟ"
    tierSpecial = "ΕΙΔΙΚΟ"
    motivations = listOf(
        "Συνεχίστε! Τα πάτε περίφημα! 🔥",
        "Κάθε βήμα μετράει — τα καταφέρνετε υπέροχα! 💪",
        "Οι θρύλοι δημιουργούνται μία δραστηριότητα τη φορά! ⚡",
        "Το επόμενο διακριτικό σας είναι πολύ κοντά! 🏅",
    )

    // ── Buddy Link ──────────────────────────────────────────────────────────
    buddyLink = "Σύνδεσμος Φίλου"
    buddyLinkEnable = "Ενεργοποίηση Συνδέσμου Φίλου"
    buddyLinkConsentTitle = "Μοιραστείτε την τοποθεσία σας με έναν φίλο"
    buddyLinkConsentBody = "Όταν είναι ενεργό, ο συνδεδεμένος φίλος σας βλέπει πού βρίσκεστε για την ασφάλειά σας, μόνο όσο και οι δύο έχετε τον Σύνδεσμο Φίλου ενεργό και την τοποθεσία ανοιχτή. Ζωντανές ενημερώσεις στέλνονται μόνο όσο τρέχει μια δραστηριότητα. Διαφορετικά η τοποθεσία σας στέλνεται μία φορά όταν ανοίγετε την εφαρμογή ή όταν τη ζητήσει φίλος ενώ είναι ανοιχτή. Ο καθένας μπορεί να το σταματήσει ή να αποσυνδεθεί ανά πάσα στιγμή."
    buddyLinkConsentAgree = "Κατάλαβα, ενεργοποίηση"
    buddyLinkConsentDecline = "Όχι τώρα"
    buddyInviteShareBody = { name, appLink, httpsLink ->
        "Ο/Η $name θέλει να συνδεθεί μαζί σας στο Joggin ως φίλος ασφαλείας.\n\n" +
        "Έχετε ήδη το Joggin; Πατήστε για να ανοίξει η εφαρμογή και να συνδεθείτε:\n$appLink\n\n" +
        "Διαφορετικά πατήστε αυτόν τον σύνδεσμο (εγκαταστήστε πρώτα το Joggin και ξαναπατήστε):\n$httpsLink"
    }
    buddyInviteDialogTitle = "Πρόσκληση φίλου"
    buddyInviteDialogBody = { who -> "Ο/Η $who σας προσκάλεσε να γίνετε φίλοι ασφαλείας στο Joggin. Αποδεχτείτε για να μοιράζεστε την τοποθεσία σας όσο είστε έξω." }
    buddyInviteAccept = "Αποδοχή"
    buddyInviteIgnore = "Αγνόηση"
    buddyInvites = "Προσκλήσεις"
    buddyInviteRemove = "Αφαίρεση"
    buddyInviteFrom = { who -> "Από $who" }
    buddyInviteAcceptedToast = "Ο φίλος προστέθηκε"
    buddyInviteRequestSent = { who -> "Το αίτημα στάλθηκε — ο/η $who πρέπει να το αποδεχτεί" }
    buddyInviteNeedsEnable = "Ενεργοποιήστε τον Σύνδεσμο Φίλου για να αποδεχτείτε αυτή την πρόσκληση."
    buddyBuddies = "Φίλοι"
    buddyBlocked = "Αποκλεισμένοι"
    buddyAccept = "Αποδοχή"
    buddyDecline = "Απόρριψη"
    buddyRemove = "Αφαίρεση"
    buddyBlock = "Αποκλεισμός"
    buddyUnblock = "Άρση αποκλεισμού"
    buddyRemoveConfirm = "Αποσύνδεση αυτού του φίλου; Η κοινή χρήση τοποθεσίας σταματά και για τους δύο."
    buddyBlockConfirm = "Να γίνει αποκλεισμός; Δεν θα μπορεί να σας βρει με το όνομα χρήστη ούτε να σας στείλει αίτημα, και ένας φίλος δεν θα βλέπει την τοποθεσία ή τα cheers σας. Μπορείτε να άρετε τον αποκλεισμό οποτεδήποτε."
    reportAction = "Αναφορά"
    reportTitle = { name -> "Αναφορά: $name" }
    reportExplain = "Επιλέξτε λόγο. Η αναφορά στέλνεται στον προγραμματιστή και γίνεται αμέσως αποκλεισμός. Δεν ενημερώνεται ποιος έκανε την αναφορά."
    reportName = "Προσβλητικό όνομα"
    reportPicture = "Προσβλητική φωτογραφία"
    reportHarassment = "Παρενόχληση ή ανεπιθύμητα αιτήματα"
    reportOther = "Κάτι άλλο"
    reportSent = "Η αναφορά στάλθηκε. Έγινε αποκλεισμός."
    reportFailed = "Έγινε αποκλεισμός, αλλά η αναφορά δεν στάλθηκε. Ελέγξτε τη σύνδεση και δοκιμάστε ξανά."
    reportClose = "Κλείσιμο"
    usernameTitle = "Όνομα χρήστη"
    usernameHint = "Επιλέξτε όνομα χρήστη"
    usernameRules = "3 έως 20 λατινικοί χαρακτήρες, αριθμοί ή _. Δεν αλλάζει αργότερα."
    usernamePrivate = "Ιδιωτικό: κανείς δεν μπορεί να σας βρει με αναζήτηση"
    usernamePublic = "Δημόσιο: όποιος πληκτρολογήσει το όνομά σας μπορεί να σας βρει"
    usernamePublicLabel = "Δημόσιο"
    usernameConfirmTitle = "Να γίνει δημόσιο;"
    usernameConfirmBody = { name -> "Όποιος πληκτρολογήσει @$name θα βλέπει αυτό το όνομα και το αρχικό σας, ή τη φωτογραφία προφίλ σας αν είναι ενεργή η επιλογή «Η φωτογραφία μου σε άλλους». Μπορεί να σας στείλει αίτημα φιλίας. Η τοποθεσία και οι δραστηριότητές σας δεν εμφανίζονται. Μπορείτε να το κάνετε ξανά ιδιωτικό όποτε θέλετε." }
    usernameConfirm = "Δημόσιο"
    usernameCancel = "Άκυρο"
    usernamePermanent = { name -> "Το @$name θα είναι το μόνιμο όνομα χρήστη σας: δεν αλλάζει αργότερα." }
    usernameTaken = "Αυτό το όνομα χρήστη δεν είναι διαθέσιμο"
    usernameFailed = "Η αποθήκευση απέτυχε. Ελέγξτε τη σύνδεση και δοκιμάστε ξανά"
    usernameFindTitle = "Εύρεση με όνομα χρήστη"
    usernameSearch = "Αναζήτηση"
    usernameSearching = "Αναζήτηση…"
    usernameNotFound = "Δεν υπάρχει δημόσιος χρήστης με αυτό το όνομα"
    usernameIsYou = "Αυτός είστε εσείς"
    usernameAddBuddy = "Προσθήκη φίλου"
    statsBadgeSwitch = "Εμφάνιση του σήματος στατιστικών"
    statsBadgeExplain = "Όποιος βρει το όνομα χρήστη σας βλέπει τη συνολική σας απόσταση, δραστηριότητες και επιτεύγματα (μόνο περπάτημα και τρέξιμο)"
    statsBadgeTitle = "Τιμητικό σήμα"
    statsBadgeKm = "χλμ συνολικά"
    statsBadgeActivities = "δραστηριότητες"
    statsBadgeAchievements = "επιτεύγματα"
    statsBadgeOnFoot = "Περπάτημα και τρέξιμο"
    usernameAlreadyBuddy = "Είναι ήδη φίλος σας"
    usernameRequestSent = "Το αίτημα στάλθηκε"
    usernameConnected = "Είστε πλέον φίλοι"
    buddyDeleteData = "Διαγραφή των δεδομένων μου Buddy Link"
    buddyDeleteConfirm = "Διαγραφή όλων των δεδομένων Buddy Link (ταυτότητα, συνδέσεις, κοινόχρηστη τοποθεσία) και απενεργοποίηση του Buddy Link; Δεν αναιρείται."
    buddyDeleteFailed = "Τα δεδομένα σας Buddy Link δεν διαγράφηκαν πλήρως. Ελέγξτε τη σύνδεσή σας, ενεργοποιήστε το Buddy Link και δοκιμάστε ξανά."
    buddyHistoryShow = "Εμφάνιση ιστορικού"
    buddyHistoryHide = "Απόκρυψη ιστορικού"
    buddyStatusSharing = "Κοινή χρήση"
    buddyStatusUnavailable = "Μη διαθέσιμος"
    buddyStatusPending = "Αναμονή αποδοχής"
    buddyRequestLocation = "Αίτηση τοποθεσίας τώρα"
    buddyBroadcastOn = "Σύνδεσμος Φίλου ενεργός — μετάδοση ενεργή"
    buddyEyesOnYou = "Ένας φίλος βλέπει την τοποθεσία σας"
    buddyUnlinkedWarning = { name -> "Ο/Η $name σταμάτησε την κοινή χρήση τοποθεσίας" }
    buddyPermissionNeeded = "Ο Σύνδεσμος Φίλου χρειάζεται άδεια τοποθεσίας. Επιτρέψτε την στις Ρυθμίσεις και ενεργοποιήστε ξανά τον Σύνδεσμο Φίλου."
    buddyEventsChannelName = "Ενημερώσεις Συνδέσμου Φίλου"
    buddyNotifRequestTitle = "Νέο αίτημα φίλου"
    buddyNotifLockScreen = "Νέα ενημέρωση Buddy Link. Ξεκλειδώστε για να τη δείτε."
    buddyCheerButton = "💪  Στείλε ενθάρρυνση"
    buddyNotifRequestBody = "Κάποιος θέλει να συνδεθεί μαζί σας στον Σύνδεσμο Φίλου"
    buddyNotifRequestFrom = { name -> "Ο/Η $name θέλει να γίνετε φίλοι" }
    buddyYourCode = "Ο κωδικός σας Buddy"
    buddyCodeCopy = "Αντιγραφή"
    buddyCodeCopied = "Ο κωδικός αντιγράφηκε"
    buddyCodeShare = "Αποστολή πρόσκλησης φίλου"
    buddyShareSubject = "Πρόσθεσέ με στο Joggin ως φίλο ασφαλείας"
    buddyEnterCodeHint = "Εισαγάγετε τον κωδικό ενός φίλου"
    buddyConnect = "Προσθήκη φίλου"
    buddyShowCode = "Εμφάνιση κωδικού Buddy"
    buddyAddByCode = "Προσθήκη φίλου με κωδικό"
    multiwalkTitle = "Πολλαπλή βόλτα"
    multiwalkCaption = "Χρησιμοποιήστε το για να προσθέσετε φίλους ιδιωτικά, χωρίς να σας βρίσκουν στην αναζήτηση"
    buddyInviteSent = "Η πρόσκληση στάλθηκε"
    buddyCodeInvalid = "Μη έγκυρος κωδικός"
    buddyCodeUnknown = "Δεν βρέθηκε κανείς με αυτόν τον κωδικό"
    buddyAlreadyConnected = "Είστε ήδη συνδεδεμένοι ή εκκρεμεί αίτημα"
    buddySelfInvite = "Αυτός είναι ο δικός σας κωδικός"
    buddyMemberSince = { date -> "Μέλος από $date" }
    buddyNotifAcceptedTitle = "Το αίτημα φίλου έγινε αποδεκτό"
    buddyNotifAcceptedBody = { name -> "Ο/Η $name είναι πλέον φίλος σας" }
    buddyNotifUnlinkedTitle = "Αποσύνδεση φίλου"
    buddyNotifOnlineTitle = "Ο φίλος είναι συνδεδεμένος"
    buddyNotifOnlineBody = { name -> "Ο/Η $name, ο φίλος σου, είναι συνδεδεμένος" }
    buddyToggleDesc = { on -> "Σύνδεσμος Φίλου, ${if (on) "ενεργός" else "ανενεργός"}. Πατήστε δύο φορές για εναλλαγή." }
    buddyActionDesc = { action, name -> "$action $name" }
    buddyCheerDesc = { name -> "Ενθάρρυνε τον/την $name. Πατήστε δύο φορές για αποστολή ενθάρρυνσης." }
    buddyCheerSent = { name -> "💪 Η ενθάρρυνση στάλθηκε στον/στην $name!" }
    buddyCheerCooldown = "Περίμενε λίγο πριν ενθαρρύνεις ξανά."
    buddyCheerDailyCap = "Έχεις στείλει αρκετές ενθαρρύνσεις σήμερα."
    buddyCheerReceived = { name -> "💪 Ο/Η $name σε ενθαρρύνει!" }
    buddyNotifCheerTitle = { name -> "💪 Ο/Η $name σε ενθαρρύνει!" }
    buddyNotifCheerBody = "Πάτησε για άνοιγμα του Joggin."
    runTogetherJoin = { type, name -> when (type) {
        1 -> "Κοινό τρέξιμο με: $name"
        2 -> "Κοινή ποδηλασία με: $name"
        else -> "Κοινό περπάτημα με: $name"
    } }
    runTogetherSendBody = { name -> "Ο/Η $name θα λάβει πρόσκληση. Αν την αποδεχτεί, η δραστηριότητα ξεκινά και στα δύο τηλέφωνα. Ο/Η $name βλέπει τη διαδρομή σας ζωντανά στον χάρτη μέχρι να τελειώσει η δραστηριότητά σας, και το τηλέφωνό του/της κρατά ένα αντίγραφό της με εκείνη τη δραστηριότητα στο ιστορικό. Όσοι φίλοι βλέπουν ήδη την τοποθεσία σας μπορούν επίσης να δουν αυτή τη διαδρομή όσο διαρκεί η δραστηριότητα." }
    runTogetherChoose = { type -> when (type) {
        1 -> "Κοινό τρέξιμο…"
        2 -> "Κοινή ποδηλασία…"
        else -> "Κοινό περπάτημα…"
    } }
    runTogetherPickTitle = { type -> when (type) {
        1 -> "Με ποιον θέλετε να τρέξετε;"
        2 -> "Με ποιον θέλετε να κάνετε ποδήλατο;"
        else -> "Με ποιον θέλετε να περπατήσετε;"
    } }
    runTogetherNobodyOnline = "Δεν έχετε ακόμη φίλους για πρόσκληση. Προσθέστε έναν με τον κωδικό Buddy του."
    runTogetherInvite = { type -> when (type) {
        1 -> "Πρόσκληση για τρέξιμο"
        2 -> "Πρόσκληση για ποδήλατο"
        else -> "Πρόσκληση για περπάτημα"
    } }
    inviteBlockOther = "Έχετε ήδη στείλει πρόσκληση. Περιμένετε την απάντηση ή ακυρώστε την πρώτα."
    inviteBlockBusy = "Ολοκληρώστε πρώτα την τρέχουσα δραστηριότητα."
    buddyStatusOnline = "Συνδεδεμένος · κοινή χρήση"
    buddyStatusIDontShare = "Δεν μοιράζεστε τοποθεσία μαζί του/της"
    buddyStatusTheyDontShare = "Δεν μοιράζεται ακόμη μαζί σας"
    buddyStatusOffline = "Εκτός σύνδεσης"
    buddyOpenPageDesc = { name -> "Άνοιγμα σελίδας: $name" }
    buddyPageBack = "Πίσω"
    buddyPageStats = "Στατιστικά"
    buddyStatMemberSince = "Μέλος από"
    buddyStatBuddiesSince = "Φίλοι από"
    buddyStatRunsTogether = "Κάναμε μαζί"
    buddyTogetherCount = { n -> if (n == 1) "1 δραστηριότητα" else "$n δραστηριότητες" }
    buddyPageSharing = "Κοινή χρήση και τοποθεσία"
    buddyShowOnMap = "Εμφάνιση στον χάρτη"
    buddyPageRecentRuns = "Πρόσφατες κοινές δραστηριότητες"
    buddyPageNoRuns = "Καμία κοινή δραστηριότητα ακόμη. Στείλτε πρόσκληση!"
    buddyPageManage = "Αναφορά, αφαίρεση ή αποκλεισμός"
    buddyRouteLegend = { name -> "Διαδρομή: $name" }
    heightColours = "Υψόμετρο"
    heightFromStart = "0 μ = η αφετηρία σου"
    heightStartLine = "Ύψος εκκίνησης"
    targetRingsHomeTitle = "Δακτύλιοι στην αρχική οθόνη"
    targetRingsHomeOn = "Εμφάνιση"
    targetRingsHomeOff = "Απόκρυψη"
    targetRingsHomeExplain = "Δείχνει την πρόοδο των στόχων άσκησης ως δακτυλίους πάνω από το κουμπί έναρξης."
    runTogetherSend = "Αποστολή πρόσκλησης"
    runTogetherInviteTitle = { type, name -> when (type) {
        1 -> "Ο/Η $name θέλει να τρέξετε μαζί"
        2 -> "Ο/Η $name θέλει να κάνετε ποδήλατο μαζί"
        else -> "Ο/Η $name θέλει να περπατήσετε μαζί"
    } }
    runTogetherInviteBody = { name -> "Αν αποδεχτείτε, η δραστηριότητά σας ξεκινά τώρα. Ο/Η $name βλέπει τη διαδρομή σας ζωντανά στον χάρτη μέχρι να τελειώσει η δραστηριότητά σας, και το τηλέφωνό του/της κρατά ένα αντίγραφό της με εκείνη τη δραστηριότητα στο ιστορικό. Όσοι φίλοι βλέπουν ήδη την τοποθεσία σας μπορούν επίσης να δουν αυτή τη διαδρομή όσο διαρκεί η δραστηριότητα." }
    runTogetherAccept = "Αποδοχή και έναρξη"
    runTogetherNotNow = "Όχι τώρα"
    runTogetherWaiting = { name -> "Αναμονή για τον/την $name…" }
    runTogetherWaitingGroup = { joined, waiting -> if (joined == 0) "Αναμονή για $waiting φίλους…" else "$joined μπήκαν · αναμονή για $waiting" }
    runTogetherSendTo = { n -> "Αποστολή σε $n" }
    runTogetherMaxPicked = { n -> "Έως $n φίλοι σε μία πολλαπλή βόλτα." }
    runTogetherAlsoInvited = { names, others ->
        val parts = names + (if (others == 1) listOf("1 ακόμη") else if (others > 1) listOf("$others ακόμη") else emptyList())
        "Προσκλήθηκαν επίσης: ${parts.joinToString(", ")}." + (if (names.isNotEmpty()) " Όσοι φίλοι σας από αυτούς αποδεχτούν βλέπουν επίσης τη διαδρομή σας ζωντανά και κρατούν αντίγραφο στο ιστορικό τους." else "") + if (others > 0) " Στον χάρτη βλέπετε μόνο όσους είναι φίλοι σας." else ""
    }
    multiwalkStart = "Έναρξη πολλαπλής βόλτας"
    runTogetherDeclined = { name -> "Ο/Η $name δεν μπορεί να συμμετάσχει τώρα." }
    runTogetherNoAnswer = { name -> "Ο/Η $name δεν απάντησε." }
    runTogetherSendFailed = "Η πρόσκληση δεν στάλθηκε. Ελέγξτε τη σύνδεσή σας και δοκιμάστε ξανά."
    runTogetherNotifAccepted = { name -> "Ο/Η $name αποδέχτηκε. Ανοίξτε το Joggin για έναρξη." }
    shareLiveTitle = "Κοινή χρήση τοποθεσίας"
    shareLiveCreate = "Δημιουργία συνδέσμου"
    shareLiveLabelHint = "Προαιρετική ετικέτα (π.χ. Βραδινό τρέξιμο)"
    shareLiveRemaining = { remaining -> "Σύνδεσμος ενεργός για $remaining" }
    shareLiveStop = "Διακοπή κοινής χρήσης"
    shareLiveCopy = "Αντιγραφή συνδέσμου"
    shareLiveShareSubject = "Η τοποθεσία μου στο Joggin"
    shareLiveShareBody = { url -> "Δες πού βρίσκομαι: $url" }
    shareLiveSharePill = "Κοινοποίηση"
    shareLiveStopPill = "Διακοπή"
    buddyPhotoLabel = "Η φωτογραφία μου σε άλλους"
    buddyPhotoExplain = "Οι φίλοι βλέπουν τη φωτογραφία προφίλ σας στον χάρτη τους, όπως και όποιος βρει το όνομα χρήστη σας όσο είστε δημόσιοι. Απενεργοποιημένο: βλέπουν το αρχικό σας και η φωτογραφία αφαιρείται από τον διακομιστή."
    buddyPhotoOn = "Κοινή φωτογραφία"
    buddyPhotoOff = "Ιδιωτική φωτογραφία"
    shareLinkPing = "Νέο στίγμα"
    shareLinkPingSent = "Το στίγμα στάλθηκε"
    shareLinkPingFailed = "Δεν στάλθηκε το στίγμα. Ελέγξτε την τοποθεσία και τη σύνδεση."
    shareLinkCreated = "Ο σύνδεσμος δημιουργήθηκε"
    shareLinkCopied = "Ο σύνδεσμος αντιγράφηκε"
    shareLinkStopped = "Η κοινή χρήση διακόπηκε"
    shareLinkCreateFailed = "Δεν ήταν δυνατή η δημιουργία του συνδέσμου — δοκιμάστε ξανά"
    shareLinkStopFailed = "Δεν ήταν δυνατή η διακοπή — δοκιμάστε ξανά"
    achievementChannelName = "Επιτεύγματα"
    achievementNotifTitle = "Ξεκλείδωμα επιτεύγματος 🏅"
    achievementNotifBody = { name -> "Κερδίσατε «$name»!" }
    buddyRequestCooldown = "Ζητήθηκε — περιμένετε"
    buddyEventsLowChannelName = "Δραστηριότητα Συνδέσμου Φίλου"
    cheerChannelName = "Ενθαρρύνσεις"
    buddyNotifLocationSharedTitle = "Κοινοποίηση τοποθεσίας"
    buddyNotifLocationSharedBody = "Ένας φίλος ζήτησε την τοποθεσία σας μόλις τώρα"
    buddyLinkExpired = "Αυτή η πρόσκληση έληξε — ζητήστε μια νέα από τον φίλο σας"
    buddyLinkInvalid = "Αυτός ο σύνδεσμος πρόσκλησης δεν είναι έγκυρος"
    buddyUnavailableBackend = "Ο Σύνδεσμος Φίλου δεν είναι προσωρινά διαθέσιμος"
    buddyChannelName = "Σύνδεσμος Φίλου"
    buddyJustNow = "ενημερώθηκε μόλις τώρα"
    buddyMinutesAgo = { min -> "ενημερώθηκε πριν $min λεπτά" }
    buddyShareModeLabel = "Κοινή χρήση διαδρομής"
    buddyShareModePing = "Μόνο τοποθεσία (ping)"
    buddyShareModeRoute = "Διαδρομή (πορεία)"
    buddyRouteConsentTitle = "Κοινή χρήση διαδρομής;"
    buddyRouteConsentBody = "Κατά τις δραστηριότητές σας, ο φίλος σας βλέπει την πραγματική διαδρομή που ακολουθείτε, σχεδιασμένη ζωντανά στον χάρτη του. Παραμένει ενεργό και για επόμενες δραστηριότητες, μέχρι να απενεργοποιήσετε τον Σύνδεσμο Φίλου ή να επιστρέψετε σε μόνο τοποθεσία."
    buddyRouteConsentAgree = "Κατάλαβα, κοινή χρήση"
    buddyRouteConsentDecline = "Άκυρο"
    buddyRouteActiveTitle = "Η κοινή χρήση διαδρομής είναι ενεργή"
    buddyRouteActiveBody = "Ο Σύνδεσμος Φίλου είναι ενεργός και μοιράζεστε τη διαδρομή σας. Ο φίλος σας βλέπει την πορεία σας μέχρι να επιστρέψετε σε μόνο τοποθεσία ή να τον απενεργοποιήσετε."
    buddyRouteActiveAck = "Το κατάλαβα"
    buddyShareModeDesc = { route -> "Κοινή χρήση διαδρομής, ${if (route) "ενεργή" else "ανενεργή"}. Πατήστε δύο φορές για εναλλαγή." }
    exerciseTargets = "Στόχοι Άσκησης"
    voiceCoachTitle = "Φωνητική καθοδήγηση"
    voiceCoachOn = "Κάθε χλμ"
    voiceCoachOff = "Ανενεργή"
    voiceCoachExplain = "Σε κάθε χιλιόμετρο ακούς την απόσταση, τον συνολικό χρόνο και τον χρόνο του τελευταίου χλμ — ακόμα και με κλειστή οθόνη."
    unitsTitle = "Μονάδες"
    unitsMiles = "Μίλια"
    unitsKilometres = "Χιλιόμετρα"
    unitsKmExplain = "Αποστάσεις σε χλμ και ταχύτητες σε χλμ/ώρα."
    unitMiles = "μίλ."
    statMph = "μίλ./ώρα"
    statDistanceMi = "Απόστ. (μίλ.)"
    voiceCoachExplainMiles = "Σε κάθε μίλι ακούς την απόσταση, τον συνολικό χρόνο και τον χρόνο του τελευταίου μιλίου — ακόμα και με κλειστή οθόνη."
    coachMileCue = { mi, total, split ->
        "${if (mi == 1) "1 μίλι" else "$mi μίλια"}. Χρόνος $total. Τελευταίο μίλι $split."
    }
    exAmountMi = "Στόχος απόστασης (μίλια)"
    exProgressMi = { cur, goal -> "$cur / $goal μίλ." }
    statsBadgeMi = "μίλια συνολικά"
    coachKmCue = { km, total, split ->
        "${if (km == 1) "1 χιλιόμετρο" else "$km χιλιόμετρα"}. Χρόνος $total. Τελευταίο χιλιόμετρο $split."
    }
    coachMinutesSeconds = { m, s ->
        val mins = if (m == 1) "1 λεπτό" else "$m λεπτά"
        val secs = if (s == 1) "1 δευτερόλεπτο" else "$s δευτερόλεπτα"
        if (m == 0) secs else if (s == 0) mins else "$mins $secs"
    }
    coachHoursMinutes = { h, m ->
        val hrs = if (h == 1) "1 ώρα" else "$h ώρες"
        if (m == 0) hrs else "$hrs ${if (m == 1) "1 λεπτό" else "$m λεπτά"}"
    }
    exerciseTargetsSubtitle = "Ορίστε στόχους στο σπίτι και παρακολουθήστε την πρόοδό σας"
    exerciseTargetsEmpty = "Δεν υπάρχουν στόχοι ακόμη. Προσθέστε έναν για να παρακολουθείτε τις ασκήσεις σας και τους στόχους απόστασης."
    exTypeSitups = "Κοιλιακοί"
    exTypePushups = "Κάμψεις"
    exTypeSquats = "Καθίσματα"
    exTypeBicepCurls = "Κάμψεις δικεφάλων"
    exTypeTricepDips = "Βυθίσεις τρικεφάλων"
    exTypeLunges = "Προβολές"
    exTypeCrunches = "Αναδιπλώσεις"
    exTypeBurpees = "Burpees"
    exTypeJumpingJacks = "Αναπηδήσεις"
    exTypePlank = "Σανίδα (δευτερόλεπτα)"
    exTypeWalking = "Περπάτημα"
    exTypeRunning = "Τρέξιμο"
    exPeriodDaily = "Ημερήσιο"
    exPeriodWeekly = "Εβδομαδιαίο"
    exPeriodMonthly = "Μηνιαίο"
    exAddTarget = "Προσθήκη στόχου"
    exNewTarget = "Νέος στόχος"
    exExerciseLabel = "Άσκηση"
    exPeriodLabel = "Περίοδος"
    exAmountReps = "Στόχος επαναλήψεων"
    exAmountKm = "Στόχος απόστασης (χλμ)"
    exLogReps = "Καταγραφή"
    exDeductReps = "Αφαίρεση"
    exLogRepsTitle = { ex -> "Καταγραφή: $ex" }
    exProgressReps = { cur, goal -> "$cur / $goal επαν." }
    exProgressKm = { cur, goal -> "$cur / $goal χλμ" }
    exDone = "Ο στόχος επιτεύχθηκε! 🎉"
    exAutoTracked = "Αυτόματη παρακολούθηση από τις δραστηριότητές σας"
    exLogAmountHint = "Επαναλήψεις (χρήση - για αφαίρεση)"
    exCongratsTitle = "🎉 Ο στόχος κατακτήθηκε!"
    exCongratsBody = { ex -> "Ολοκλήρωσες τον στόχο σου: $ex. Μπράβο!" }
    exPersonalTargets = "Προσωπικοί Στόχοι"
    exPersonalTargetsEmpty = "Δεν υπάρχουν ολοκληρωμένοι στόχοι ακόμη. Πέτυχε έναν στόχο και θα καταγραφεί εδώ με την ημερομηνία."
    exAchievedOn = { date -> "Επιτεύχθηκε $date" }
    exTargetSummary = { amount, type, period -> "$amount $type · $period" }
    exAddAnother = "Προσθήκη άλλου"
    exSaveAll = { n -> if (n == 1) "Αποθήκευση 1 στόχου" else "Αποθήκευση $n στόχων" }
    exStagedCount = { n -> if (n == 1) "1 στόχος προς προσθήκη" else "$n στόχοι προς προσθήκη" }
    exBadgePersonal = "🎯 Προσωπικοί"
    exBadgeAchievements = "🏆 Μετάλλια"
    exGroupBy = "Ομαδοποίηση"
    exGroupDay = "Ημέρα"
    exGroupWeek = "Εβδομάδα"
    exGroupMonth = "Μήνας"
    exWeekOf = { date -> "Εβδομάδα $date" }
    // ── App section / update check (v1.47) ────────────────────────────────────
    appVersionLabel = { v -> "Έκδοση $v" }
    updateIconLabel = "Ενημέρωση"
    checkingIconLabel = "Έλεγχος…"
    upToDate = "Έχετε την πιο πρόσφατη έκδοση"
    updateAvailable = "Διαθέσιμη ενημέρωση"
    updateVersionAvailable = { v -> "Διαθέσιμη έκδοση $v" }
    updateAction = "Ενημέρωση"
    updateLater = "Αργότερα"
    updateCheckFailed = "Δεν ήταν δυνατός ο έλεγχος για ενημερώσεις"
}

// ── Resolver ──────────────────────────────────────────────────────────────────

fun stringsFor(lang: Language): AppStrings = when (lang) {
    Language.ENGLISH -> EnglishStrings
    Language.GREEK   -> GreekStrings
}

// ── Enum → localized label helpers ──────────────────────────────────────────────

fun categoryLabel(s: AppStrings, cat: AchievementCategory): String = when (cat) {
    AchievementCategory.WALKING -> s.catWalking
    AchievementCategory.RUNNING -> s.catRunning
    AchievementCategory.CYCLING -> s.catCycling
    AchievementCategory.CLIMBING -> s.catClimbing
    AchievementCategory.STREAKS -> s.catStreaks
    AchievementCategory.SPECIAL -> s.catSpecial
}

fun tierLabel(s: AppStrings, tier: AchievementTier): String = when (tier) {
    AchievementTier.BRONZE  -> s.tierBronze
    AchievementTier.SILVER  -> s.tierSilver
    AchievementTier.GOLD    -> s.tierGold
    AchievementTier.SPECIAL -> s.tierSpecial
}

fun exerciseTypeLabel(s: AppStrings, type: ExerciseType): String = when (type) {
    ExerciseType.SITUPS        -> s.exTypeSitups
    ExerciseType.PUSHUPS       -> s.exTypePushups
    ExerciseType.SQUATS        -> s.exTypeSquats
    ExerciseType.BICEP_CURLS   -> s.exTypeBicepCurls
    ExerciseType.TRICEP_DIPS   -> s.exTypeTricepDips
    ExerciseType.LUNGES        -> s.exTypeLunges
    ExerciseType.CRUNCHES      -> s.exTypeCrunches
    ExerciseType.BURPEES       -> s.exTypeBurpees
    ExerciseType.JUMPING_JACKS -> s.exTypeJumpingJacks
    ExerciseType.PLANK_SECONDS -> s.exTypePlank
    ExerciseType.WALKING       -> s.exTypeWalking
    ExerciseType.RUNNING       -> s.exTypeRunning
}

fun periodLabel(s: AppStrings, period: TargetPeriod): String = when (period) {
    TargetPeriod.DAILY   -> s.exPeriodDaily
    TargetPeriod.WEEKLY  -> s.exPeriodWeekly
    TargetPeriod.MONTHLY -> s.exPeriodMonthly
}

// CompositionLocal so any composable can read the current language's strings
val LocalStrings = staticCompositionLocalOf { EnglishStrings }

// CompositionLocal for the current Language enum (needed for achievement data lookups)
val LocalLanguage = staticCompositionLocalOf { Language.ENGLISH }

// ── Persistence ───────────────────────────────────────────────────────────────

fun loadLanguage(context: Context): Language {
    val prefs = context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE)
    val code = prefs.getString("app_language", Language.ENGLISH.code) ?: Language.ENGLISH.code
    return Language.values().firstOrNull { it.code == code } ?: Language.ENGLISH
}

fun saveLanguage(context: Context, lang: Language) {
    context.getSharedPreferences("jog_prefs", Context.MODE_PRIVATE)
        .edit().putString("app_language", lang.code).apply()
}

// ── Localized achievement titles + descriptions ─────────────────────────────────
// Keyed by achievement id. English falls back to the values baked into Achievements.kt.

fun localizedAchievementTitle(lang: Language, id: String, fallback: String): String {
    if (lang == Language.ENGLISH) return fallback
    return GreekAchievementTitles[id] ?: fallback
}

fun localizedAchievementDescription(lang: Language, id: String, fallback: String): String {
    if (lang == Language.ENGLISH) return fallback
    return GreekAchievementDescriptions[id] ?: fallback
}

private val GreekAchievementTitles = mapOf(
    "walk_first" to "Πρώτα Βήματα",
    "walk_5total" to "Περιπατητής",
    "walk_5day" to "Καθημερινός Εξερευνητής",
    "walk_5single" to "Σταθερή Βόλτα",
    "walk_10day" to "Δέκα Χιλιόμετρα την Ημέρα",
    "walk_10single" to "Μαραθωνοδρόμος Περπατήματος",
    "walk_50total" to "Πρωτοπόρος Μονοπατιών",
    "walk_early" to "Πρωινό Πουλί",
    "walk_night" to "Νυχτοπούλι",
    "run_first" to "Έξω από τον Καναπέ",
    "run_5total" to "Προθέρμανση",
    "run_5single" to "Τερματισμός 5 χλμ",
    "run_5day" to "Καθημερινός Δρομέας",
    "run_10single" to "Δαμαστής των 10 χλμ",
    "run_10day" to "Διψήφια Νούμερα",
    "run_21single" to "Ήρωας Ημιμαραθωνίου",
    "run_100total" to "Λέσχη των Εκατό",
    "run_speed" to "Δαίμονας Ταχύτητας",
    "run_streak3" to "Σταθερός Δρομέας",
    "cycle_first" to "Πρώτη Βόλτα",
    "cycle_10total" to "Ποδηλάτης",
    "cycle_20single" to "Διαδρομή 20 χλμ",
    "cycle_20day" to "Καθημερινός Ποδηλάτης",
    "cycle_50single" to "Πολεμιστής των 50 χλμ",
    "cycle_50day" to "Σιδερένια Πόδια",
    "cycle_100total" to "Ποδηλάτης των Εκατό",
    "cycle_hill" to "Αναρριχητής Λόφων",
    "cycle_speed" to "Αγωνιστής Ταχύτητας",
    "climb_20" to "Πρώτη Ανάβαση",
    "climb_50" to "Κυνηγός Λόφων",
    "climb_100" to "Προς την Κορυφή",
    "climb_500total" to "Συνήθεια της Ανηφόρας",
    "climb_1000total" to "Ένα Χιλιόμετρο Ψηλά",
    "climb_5000total" to "Καρδιά του Βουνού",
    "streak_2" to "Ξεκίνημα",
    "streak_7" to "Πολεμιστής της Εβδομάδας",
    "streak_14" to "Μαχητής των Δεκαπέντε",
    "streak_30" to "Μηχανή του Μήνα",
    "streak_comeback" to "Παιδί της Επιστροφής",
    "special_social" to "Κοινωνική Πεταλούδα",
    "special_explore" to "Εξερευνητής",
    "special_allround" to "Πλήρης Αθλητής",
    "special_sunrise" to "Από την Ανατολή στη Δύση",
)

private val GreekAchievementDescriptions = mapOf(
    "walk_first" to "Περπατήστε 1 χλμ σε μία δραστηριότητα",
    "walk_5total" to "Περπατήστε 5 χλμ συνολικά (οι ανηφόρες μετράνε επιπλέον)",
    "walk_5day" to "Περπατήστε 5 χλμ σε μία ημέρα",
    "walk_5single" to "Περπατήστε 5 χλμ σε μία δραστηριότητα",
    "walk_10day" to "Περπατήστε 10 χλμ σε μία ημέρα",
    "walk_10single" to "Περπατήστε 10 χλμ σε μία δραστηριότητα",
    "walk_50total" to "Περπατήστε 50 χλμ συνολικά (οι ανηφόρες μετράνε επιπλέον)",
    "walk_early" to "Ολοκληρώστε περπάτημα πριν τις 7:00 π.μ.",
    "walk_night" to "Ολοκληρώστε περπάτημα μετά τις 9:00 μ.μ.",
    "run_first" to "Τρέξτε 1 χλμ σε μία δραστηριότητα",
    "run_5total" to "Τρέξτε 5 χλμ συνολικά (οι ανηφόρες μετράνε επιπλέον)",
    "run_5single" to "Τρέξτε 5 χλμ σε μία δραστηριότητα",
    "run_5day" to "Τρέξτε 5 χλμ σε μία ημέρα",
    "run_10single" to "Τρέξτε 10 χλμ σε μία δραστηριότητα",
    "run_10day" to "Τρέξτε 10 χλμ σε μία ημέρα",
    "run_21single" to "Τρέξτε 21,1 χλμ σε μία δραστηριότητα",
    "run_100total" to "Τρέξτε 100 χλμ συνολικά (οι ανηφόρες μετράνε επιπλέον)",
    "run_speed" to "Τρέξτε 1 χλμ σε λιγότερο από 5 λεπτά",
    "run_streak3" to "Τρέξτε 3 ημέρες στη σειρά",
    "cycle_first" to "Κάντε ποδήλατο 2 χλμ σε μία δραστηριότητα",
    "cycle_10total" to "Κάντε ποδήλατο 10 χλμ συνολικά (οι ανηφόρες μετράνε επιπλέον)",
    "cycle_20single" to "Κάντε ποδήλατο 20 χλμ σε μία δραστηριότητα",
    "cycle_20day" to "Κάντε ποδήλατο 20 χλμ σε μία ημέρα",
    "cycle_50single" to "Κάντε ποδήλατο 50 χλμ σε μία δραστηριότητα",
    "cycle_50day" to "Κάντε ποδήλατο 50 χλμ σε μία ημέρα",
    "cycle_100total" to "Κάντε ποδήλατο 100 χλμ συνολικά (οι ανηφόρες μετράνε επιπλέον)",
    "cycle_hill" to "Ποδηλατήστε με υψομετρική διαφορά 500μ+ σε μία δραστηριότητα",
    "cycle_speed" to "Κάντε ποδήλατο 1 χλμ σε λιγότερο από 2 λεπτά",
    "climb_20" to "Ανεβείτε 20 μ σε μία δραστηριότητα",
    "climb_50" to "Ανεβείτε 50 μ σε μία δραστηριότητα",
    "climb_100" to "Ανεβείτε 100 μ σε μία δραστηριότητα",
    "climb_500total" to "Ανεβείτε 500 μ συνολικά",
    "climb_1000total" to "Ανεβείτε 1.000 μ συνολικά",
    "climb_5000total" to "Ανεβείτε 5.000 μ συνολικά",
    "streak_2" to "Δραστήριοι 2 ημέρες στη σειρά",
    "streak_7" to "Δραστήριοι 7 ημέρες στη σειρά",
    "streak_14" to "Δραστήριοι 14 ημέρες στη σειρά",
    "streak_30" to "Δραστήριοι 30 ημέρες στη σειρά",
    "streak_comeback" to "Επιστροφή μετά από 7+ ημέρες αδράνειας",
    "special_social" to "Μοιραστείτε μια δραστηριότητα στα μέσα κοινωνικής δικτύωσης",
    "special_explore" to "Ολοκληρώστε δραστηριότητες σε 3 διαφορετικές τοποθεσίες",
    "special_allround" to "Περπάτημα, τρέξιμο ΚΑΙ ποδήλατο σε μία εβδομάδα",
    "special_sunrise" to "Δραστηριότητα πριν τις 8 π.μ. και μετά τις 6 μ.μ. την ίδια ημέρα",
)
