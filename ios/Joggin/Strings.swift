import Foundation

enum AppLanguage: String, CaseIterable, Identifiable {
    case english = "en", greek = "el"
    var id: String { rawValue }
    var voiceCode: String { self == .greek ? "el-GR" : "en-GB" }
}

/// App text in English and Greek, worded as in the Android app (Strings.kt).
struct AppStrings {
    let lang: AppLanguage

    func t(_ en: String, _ el: String) -> String { lang == .greek ? el : en }

    /// For code outside a view (the Buddy service's messages).
    static var current: AppStrings {
        AppStrings(lang: AppLanguage(rawValue: UserDefaults.standard.string(forKey: "language") ?? "") ?? .english)
    }

    var tabTrack: String { t("Track", "Καταγραφή") }
    var tabHistory: String { t("History", "Ιστορικό") }
    var tabOptions: String { t("Options", "Επιλογές") }

    func modeLabel(_ m: ActivityMode) -> String {
        switch m {
        case .walk: t("Walk", "Περπάτημα")
        case .run: t("Run", "Τρέξιμο")
        case .cycle: t("Cycle", "Ποδήλατο")
        }
    }

    var start: String { t("Start", "Έναρξη") }
    var pause: String { t("Pause", "Παύση") }
    var resume: String { t("Resume", "Συνέχεια") }
    var finish: String { t("Finish", "Τέλος") }
    var distance: String { t("Distance", "Απόσταση") }
    var time: String { t("Time", "Χρόνος") }
    var pace: String { t("Pace /km", "Ρυθμός /χλμ") }
    var climb: String { t("Climb", "Ανάβαση") }
    var calories: String { t("Calories", "Θερμίδες") }
    var splits: String { t("Splits", "Ενδιάμεσοι") }
    var waitingForGps: String { t("Waiting for GPS…", "Αναμονή για GPS…") }
    var noActivities: String { t("No activities yet. Go for a walk!", "Καμία δραστηριότητα ακόμα. Πάμε μια βόλτα!") }
    var delete: String { t("Delete", "Διαγραφή") }
    var locationOff: String {
        t("Location is off for Joggin. Turn it on in Settings to track.",
          "Η τοποθεσία είναι κλειστή για το Joggin. Ενεργοποίησέ την στις Ρυθμίσεις.")
    }
    var openSettings: String { t("Open Settings", "Άνοιγμα Ρυθμίσεων") }

    var voiceCoach: String { t("Voice coaching", "Φωνητική καθοδήγηση") }
    var voiceCoachExplain: String {
        t("Every kilometre, hear your distance, total time and last-km time — even with the screen off.",
          "Σε κάθε χιλιόμετρο ακούς την απόσταση, τον συνολικό χρόνο και τον χρόνο του τελευταίου χλμ — ακόμα και με κλειστή οθόνη.")
    }
    var language: String { t("Language", "Γλώσσα") }
    var appearance: String { t("Appearance", "Εμφάνιση") }
    var system: String { t("System", "Σύστημα") }
    var light: String { t("Light", "Φωτεινό") }
    var dark: String { t("Dark", "Σκοτεινό") }
    var version: String { t("Version", "Έκδοση") }

    // Your data: same wording as the Android Options pane.
    var privacyTitle: String { t("Your data", "Τα δεδομένα σας") }
    var privacyLead: String {
        t("Joggin does not sell your data. Not to advertisers, not to data brokers, not to anyone.",
          "Το Joggin δεν πουλά τα δεδομένα σας. Ούτε σε διαφημιστές, ούτε σε μεσίτες δεδομένων, ούτε σε κανέναν.")
    }
    var privacyIntro: String { t("The app only collects what it needs to work:", "Η εφαρμογή συλλέγει μόνο ό,τι χρειάζεται για να λειτουργήσει:") }
    /// Android privacyPoints (V1.81): bold label, then what it's for.
    var privacyPoints: [(label: String, rest: String)] {
        [(t("Your location and route:", "Την τοποθεσία και τη διαδρομή σας:"),
          t("to measure distance, pace, height and splits, and to draw your map.",
            "για τη μέτρηση απόστασης, ρυθμού, υψομέτρου και χρόνων ανά χιλιόμετρο, και για να σχεδιάσει τον χάρτη σας.")),
         (t("Your username, buddies and shared location:", "Το όνομα χρήστη, τους φίλους σας και την κοινή τοποθεσία:"),
          t("only when you use buddy features. Your location is shared only with buddies you've accepted and anyone who has a share link you created. If you go public, anyone using Joggin can find your profile.",
            "μόνο όταν χρησιμοποιείτε τις λειτουργίες φίλων. Την τοποθεσία σας βλέπουν μόνο φίλοι που έχετε αποδεχτεί και όποιος έχει σύνδεσμο κοινής χρήσης που δημιουργήσατε. Αν γίνετε δημόσιοι, όποιος χρησιμοποιεί το Joggin μπορεί να βρει το προφίλ σας.")),
         (t("Cheers, invites and alerts:", "Ενθαρρύνσεις, προσκλήσεις και ειδοποιήσεις:"),
          t("so they can reach your buddies' phones.", "για να φτάνουν στα τηλέφωνα των φίλων σας."))]
    }
    var privacyDelete: String {
        t("You can remove your account data at any time with \"Delete my Buddy Link data\".",
          "Μπορείτε να διαγράψετε τα δεδομένα του λογαριασμού σας ανά πάσα στιγμή με το «Διαγραφή των δεδομένων μου Buddy Link».")
    }
    var aboutMeTitle: String { t("About me", "Σχετικά με εμένα") }
    var aboutMeBody: String {
        t("Hi! I'm an independent developer, and my focus is simple: to get everyone exercising and feeling healthier.\n\nI also hope Joggin helps you meet new and wonderful people who share a love of exercise, so we can set goals and motivate one another.\n\nWhether you walk, run or ride, every step counts. Thank you for being here, and enjoy the journey!",
          "Γεια σας! Είμαι ανεξάρτητος προγραμματιστής και ο στόχος μου είναι απλός: να ασκούνται όλοι και να νιώθουν πιο υγιείς.\n\nΕλπίζω επίσης το Joggin να σας βοηθήσει να γνωρίσετε νέους και υπέροχους ανθρώπους που αγαπούν την άσκηση, ώστε να βάζουμε στόχους και να παρακινούμε ο ένας τον άλλον.\n\nΕίτε περπατάτε, είτε τρέχετε, είτε κάνετε ποδήλατο, κάθε βήμα μετράει. Σας ευχαριστώ που είστε εδώ και καλή διαδρομή!")
    }
    var privacyNoTracking: String { t("No adverts. No tracking. No analytics. No profiling.", "Χωρίς διαφημίσεις. Χωρίς παρακολούθηση. Χωρίς αναλύσεις. Χωρίς προφίλ.") }
    var privacyWhy: String {
        t("Many free apps are paid for with your personal information. Joggin is made for people who don't want that trade.",
          "Πολλές δωρεάν εφαρμογές πληρώνονται με τα προσωπικά σας στοιχεία. Το Joggin φτιάχτηκε για όσους δεν θέλουν αυτή την ανταλλαγή.")
    }

    // Records and trends
    var statsTitle: String { t("Records & Trends", "Ρεκόρ & Τάσεις") }
    var records: String { t("Records", "Ρεκόρ") }
    var trends: String { t("Trends", "Τάσεις") }
    var fastest1k: String { t("Fastest 1 km", "Ταχύτερο 1 χλμ") }
    var fastest5k: String { t("Fastest 5 km", "Ταχύτερα 5 χλμ") }
    var longestDistance: String { t("Longest distance", "Μεγαλύτερη απόσταση") }
    var longestTime: String { t("Longest time", "Μεγαλύτερη διάρκεια") }
    var biggestClimb: String { t("Biggest climb", "Μεγαλύτερη ανάβαση") }
    var mostSteps: String { t("Most steps", "Περισσότερα βήματα") }
    var steps: String { t("steps", "βήματα") }
    func stepsCount(_ n: Int) -> String { t("👟 \(n) steps", "👟 \(n) βήματα") }
    var noRecordYet: String { t("Not yet", "Όχι ακόμα") }
    var thisWeek: String { t("This week", "Αυτή την εβδομάδα") }
    var thisMonth: String { t("This month", "Αυτόν τον μήνα") }
    var currentStreak: String { t("Current streak", "Τρέχον σερί") }
    var longestStreak: String { t("Longest streak", "Μεγαλύτερο σερί") }
    var last8Weeks: String { t("Last 8 weeks", "Τελευταίες 8 εβδομάδες") }
    func days(_ n: Int) -> String { lang == .greek ? (n == 1 ? "1 μέρα" : "\(n) μέρες") : (n == 1 ? "1 day" : "\(n) days") }
    var height: String { t("Height", "Υψόμετρο") }
    var done: String { t("Done", "Τέλος") }

    var locateMe: String { t("Show my location", "Η τοποθεσία μου") }

    // Same route and height colours (Android SameRouteViews.kt + V1.78 height switch).
    var sameRoute: String { t("Same route", "Ίδια διαδρομή") }
    func routeNewBest(_ d: String) -> String { t("New best, \(d) faster", "Νέο ρεκόρ, \(d) ταχύτερα") }
    func routeSlower(_ d: String) -> String { t("\(d) slower than your best", "\(d) πιο αργά από το καλύτερό σας") }
    var routeTied: String { t("You matched your best time", "Ισοφαρίσατε τον καλύτερο χρόνο σας") }
    var medalGold: String { t("🥇 Gold medal: your fastest time on this route", "🥇 Χρυσό μετάλλιο: ο ταχύτερος χρόνος σας σε αυτή τη διαδρομή") }
    var medalSilver: String { t("🥈 Silver medal: your second fastest time on this route", "🥈 Ασημένιο μετάλλιο: ο δεύτερος ταχύτερος χρόνος σας σε αυτή τη διαδρομή") }
    var oldRouteTitle: String { t("Compared with your best before", "Σύγκριση με την προηγούμενη καλύτερη") }
    var oldRouteShow: String { t("Show route", "Εμφάνιση") }
    var oldRouteHide: String { t("Hide route", "Απόκρυψη") }
    var heightColours: String { t("Height", "Υψόμετρο") }
    var heightFromStart: String { t("0 m = where you started", "0 μ = η αφετηρία σου") }
    var metres: String { t("m", "μ") }
    func routeAhead(_ d: String) -> String { t("\(d) ahead of your best", "\(d) μπροστά από το καλύτερό σας") }
    func routeBehind(_ d: String) -> String { t("\(d) behind your best", "\(d) πίσω από το καλύτερό σας") }
    var routeLevel: String { t("Level with your best", "Ισόπαλα με το καλύτερό σας") }
    /// "25s ahead of your best", for the banner during an activity.
    func liveRouteText(_ deltaSec: Int64) -> String {
        deltaSec < 0 ? routeAhead(SameRoute.delta(deltaSec))
            : deltaSec > 0 ? routeBehind(SameRoute.delta(deltaSec)) : routeLevel
    }
    /// The same, worded for the voice coach: "Same route. 25 seconds ahead of your best."
    func spokenRouteText(_ deltaSec: Int64, finished: Bool) -> String {
        let amount = spokenDuration(abs(deltaSec))
        let body = deltaSec < 0 ? (finished ? routeNewBest(amount) : routeAhead(amount))
            : deltaSec > 0 ? (finished ? routeSlower(amount) : routeBehind(amount))
            : (finished ? routeTied : routeLevel)
        return "\(sameRoute). \(body)."
    }
    func finalRouteText(_ deltaSec: Int64) -> String {
        deltaSec < 0 ? routeNewBest(SameRoute.delta(deltaSec))
            : deltaSec > 0 ? routeSlower(SameRoute.delta(deltaSec)) : routeTied
    }

    // Activity detail
    var rename: String { t("Rename", "Μετονομασία") }
    var cancel: String { t("Cancel", "Άκυρο") }
    var save: String { t("Save", "Αποθήκευση") }
    var share: String { t("Share", "Κοινοποίηση") }
    var with: String { t("With", "Με") }

    // Hand-drawn routes (ManualRoute / RouteEditorScreen on Android)
    var manualButton: String { t("Add a route by hand", "Προσθήκη διαδρομής με το χέρι") }
    var manualAddTitle: String { t("Add a route", "Νέα διαδρομή") }
    var manualEditTitle: String { t("Edit route", "Επεξεργασία διαδρομής") }
    var manualHintStart: String { t("Tap the map to set your start.", "Πατήστε στον χάρτη για την αφετηρία.") }
    var manualHintDraw: String {
        t("Tap to add points. Drag a point to move it.\nTap the green start to close a loop.",
          "Πατήστε για νέα σημεία. Σύρετε ένα σημείο για μετακίνηση.\nΠατήστε την πράσινη αφετηρία για κλειστή διαδρομή.")
    }
    var manualHintFinished: String {
        t("Drag a point to move it. Tap the line to add a point.",
          "Σύρετε ένα σημείο για μετακίνηση. Πατήστε τη γραμμή για νέο σημείο.")
    }
    var manualHintSelected: String { t("Delete this point, or tap the map to deselect.", "Διαγράψτε το σημείο ή πατήστε τον χάρτη για αποεπιλογή.") }
    var manualUndo: String { t("Undo", "Αναίρεση") }
    var manualDeletePoint: String { t("Delete point", "Διαγραφή σημείου") }
    var manualFinish: String { t("Finished", "Τέλος") }
    var manualAddMore: String { t("Add points", "Νέα σημεία") }
    var manualWhen: String { t("When", "Πότε") }
    var manualRoughTime: String { t("Rough time", "Χρόνος περίπου") }
    var manualHours: String { t("Hours", "Ώρες") }
    var manualMinutes: String { t("Mins", "Λεπτά") }
    var manualNotCounted: String {
        t("Saved as added by hand. It does not count towards achievements, targets, records or medals.",
          "Αποθηκεύεται ως χειροκίνητη. Δεν μετράει σε επιτεύγματα, στόχους, ρεκόρ ή μετάλλια.")
    }
    var manualDiscard: String { t("Discard your changes to this route?", "Απόρριψη των αλλαγών στη διαδρομή;") }
    var manualDiscardYes: String { t("Discard", "Απόρριψη") }
    var manualKeepEditing: String { t("Keep editing", "Συνέχεια") }
    var manualBadge: String { t("By hand", "Με το χέρι") }
    var manualBanner: String { t("ADDED BY HAND • not tracked by GPS", "ΠΡΟΣΤΕΘΗΚΕ ΜΕ ΤΟ ΧΕΡΙ • χωρίς καταγραφή GPS") }
    var manualEditRoute: String { t("Edit", "Αλλαγή") }

    // Finish summary (SummaryScreen on Android)
    func complete(_ label: String) -> String { t("\(label) Complete", "\(label) — Ολοκληρώθηκε") }
    var activity: String { t("Activity", "Δραστηριότητα") }
    var avgSpeed: String { t("Avg Speed", "Μέση Ταχύτητα") }
    var maxSpeed: String { t("Max Speed", "Μέγιστη Ταχύτητα") }
    var minSpeed: String { t("Min Speed", "Ελάχιστη Ταχύτητα") }
    var descent: String { t("Descent", "Κατάβαση") }
    var hillBoost: String { t("Hill boost", "Μπόνους ανηφόρας") }
    var kmh: String { t("km/h", "χλμ/ώρα") }
    func buddyRouteLegend(_ name: String) -> String { t("\(name)'s route", "Διαδρομή: \(name)") }
    func shareText(_ r: SavedRoute) -> String {
        let km = String(format: "%.2f", r.distanceKm)
        let pace = RunMath.pace(km: r.distanceKm, sec: r.durationSec)
        if r.manual == true {
            return t("✍️ \(modeLabel(r.mode)) added by hand on Joggin: ≈ \(km) km in ≈ \(RunMath.clock(r.durationSec)). Drawn on the map, not tracked by GPS.",
                     "✍️ \(modeLabel(r.mode)) με το χέρι στο Joggin: ≈ \(km) χλμ σε ≈ \(RunMath.clock(r.durationSec)). Σχεδιασμένη στον χάρτη, χωρίς καταγραφή GPS.")
        }
        let text = t("\(r.mode.emoji) \(km) km in \(RunMath.clock(r.durationSec)) (\(pace) /km) on Joggin",
                     "\(r.mode.emoji) \(km) χλμ σε \(RunMath.clock(r.durationSec)) (\(pace) /χλμ) στο Joggin")
        return r.steps > 0 ? "\(text). \(stepsCount(r.steps))" : text
    }

    // Backup (same file format as Android, so runs can move between phones)
    var backup: String { t("Backup", "Αντίγραφο ασφαλείας") }
    var backupRuns: String { t("Backup Runs", "Αντίγραφο διαδρομών") }
    var restoreRuns: String { t("Restore Runs", "Επαναφορά διαδρομών") }
    var backupExplain: String {
        t("Saves every activity as a JSON file. Backups from the Android Joggin can be restored here too. Keep it private: it can restore your Buddy Link.",
          "Αποθηκεύει κάθε δραστηριότητα σε αρχείο JSON. Μπορείς να επαναφέρεις εδώ και αντίγραφα από το Joggin για Android. Κρατήστε το ιδιωτικό: μπορεί να επαναφέρει τον Σύνδεσμο Φίλου σας.")
    }
    func restored(_ n: Int) -> String { t("Restored \(n) run(s)", "Επαναφέρθηκαν \(n) διαδρομές") }
    var restoreFailed: String { t("Failed to restore — invalid file", "Η επαναφορά απέτυχε — μη έγκυρο αρχείο") }

    // Exercise targets (Android wording)
    var exerciseTargets: String { t("Exercise Targets", "Στόχοι Άσκησης") }
    var exerciseTargetsSubtitle: String { t("Set at-home goals and track your progress", "Ορίστε στόχους στο σπίτι και παρακολουθήστε την πρόοδό σας") }
    var exerciseTargetsEmpty: String {
        t("No targets yet. Add one to start tracking your at-home exercises and distance goals.",
          "Δεν υπάρχουν στόχοι ακόμη. Προσθέστε έναν για να παρακολουθείτε τις ασκήσεις σας και τους στόχους απόστασης.")
    }
    func exType(_ e: ExerciseType) -> String {
        switch e {
        case .SITUPS: t("Sit-ups", "Κοιλιακοί")
        case .PUSHUPS: t("Push-ups", "Κάμψεις")
        case .SQUATS: t("Squats", "Καθίσματα")
        case .BICEP_CURLS: t("Bicep curls", "Κάμψεις δικεφάλων")
        case .TRICEP_DIPS: t("Tricep dips", "Βυθίσεις τρικεφάλων")
        case .LUNGES: t("Lunges", "Προβολές")
        case .CRUNCHES: t("Crunches", "Αναδιπλώσεις")
        case .BURPEES: "Burpees"
        case .JUMPING_JACKS: t("Jumping jacks", "Αναπηδήσεις")
        case .PLANK_SECONDS: t("Plank (seconds)", "Σανίδα (δευτερόλεπτα)")
        case .WALKING: t("Walking", "Περπάτημα")
        case .RUNNING: t("Running", "Τρέξιμο")
        }
    }
    func exPeriod(_ p: TargetPeriod) -> String {
        switch p {
        case .DAILY: t("Daily", "Ημερήσιο")
        case .WEEKLY: t("Weekly", "Εβδομαδιαίο")
        case .MONTHLY: t("Monthly", "Μηνιαίο")
        }
    }
    var exAddTarget: String { t("Add target", "Προσθήκη στόχου") }
    var exNewTarget: String { t("New target", "Νέος στόχος") }
    var exExerciseLabel: String { t("Exercise", "Άσκηση") }
    var exPeriodLabel: String { t("Period", "Περίοδος") }
    var exAmountReps: String { t("Target reps", "Στόχος επαναλήψεων") }
    var exAmountKm: String { t("Target distance (km)", "Στόχος απόστασης (χλμ)") }
    var exLog: String { t("Log", "Καταγραφή") }
    var exDeduct: String { t("Deduct", "Αφαίρεση") }
    func exLogTitle(_ ex: String) -> String { t("Log \(ex)", "Καταγραφή: \(ex)") }
    func exProgressReps(_ cur: Int, _ goal: Int) -> String { t("\(cur) / \(goal) reps", "\(cur) / \(goal) επαν.") }
    func exProgressKm(_ cur: Float, _ goal: Float) -> String {
        t(String(format: "%.2f / %g km", cur, goal), String(format: "%.2f / %g χλμ", cur, goal))
    }
    var exDone: String { t("Goal met! 🎉", "Ο στόχος επιτεύχθηκε! 🎉") }
    var exAutoTracked: String { t("Auto-tracked from your runs", "Αυτόματη παρακολούθηση από τις δραστηριότητές σας") }
    var exCongratsTitle: String { t("🎉 Target smashed!", "🎉 Ο στόχος κατακτήθηκε!") }
    func exCongratsBody(_ ex: String) -> String { t("You completed your \(ex) target. Nice work!", "Ολοκλήρωσες τον στόχο σου: \(ex). Μπράβο!") }
    var exPersonalTargets: String { t("Personal Targets", "Προσωπικοί Στόχοι") }
    var exPersonalTargetsEmpty: String {
        t("No completed targets yet. Hit a target and it'll be recorded here with the date.",
          "Δεν υπάρχουν ολοκληρωμένοι στόχοι ακόμη. Πέτυχε έναν στόχο και θα καταγραφεί εδώ με την ημερομηνία.")
    }
    func exAchievedOn(_ d: Date) -> String {
        t("Achieved \(d.formatted(date: .abbreviated, time: .omitted))", "Επιτεύχθηκε \(d.formatted(date: .abbreviated, time: .omitted))")
    }
    func restoredWithExercise(_ runs: Int, _ ex: Int) -> String {
        t("Restored \(runs) run(s) + \(ex) exercise item(s)", "Επαναφέρθηκαν \(runs) διαδρομές + \(ex) στοιχεία άσκησης")
    }

    // Medals
    var tabMedals: String { t("Medals", "Μετάλλια") }
    var includeMapWhenSharing: String { t("Include map when sharing", "Συμπερίληψη χάρτη στην κοινοποίηση") }
    var mapShareExplain: String { t("Adds a map picture to the activity you share.", "Προσθέτει μια εικόνα χάρτη στη δραστηριότητα που κοινοποιείς.") }
    var targetRingsHomeTitle: String { t("Rings on the home screen", "Δακτύλιοι στην αρχική οθόνη") }
    var targetRingsHomeExplain: String { t("Shows your exercise target progress as rings above the start button.", "Δείχνει την πρόοδο των στόχων άσκησης ως δακτυλίους πάνω από το κουμπί έναρξης.") }
    // Medals screen (AchievementsScreen.kt / AchievementDetail.kt)
    var motivations: [String] {
        lang == .greek
            ? ["Συνεχίστε! Τα πάτε περίφημα! 🔥", "Κάθε βήμα μετράει — τα καταφέρνετε υπέροχα! 💪",
               "Οι θρύλοι δημιουργούνται μία δραστηριότητα τη φορά! ⚡", "Το επόμενο διακριτικό σας είναι πολύ κοντά! 🏅"]
            : ["Keep going! You're crushing it! 🔥", "Every step counts — you're doing great! 💪",
               "Legends are made one activity at a time! ⚡", "Your next badge is just around the corner! 🏅"]
    }
    func percentComplete(_ p: Int) -> String { t("\(p)% complete", "\(p)% ολοκληρώθηκε") }
    func completedMedals(_ n: Int) -> String { t("🏅 Completed Medals (\(n))", "🏅 Ολοκληρωμένα Μετάλλια (\(n))") }
    var catAll: String { t("All", "Όλα") }
    var sortLabel: String { t("Sort:", "Ταξινόμηση:") }
    var sortDefault: String { t("Default", "Προεπιλογή") }
    var sortAlmostDone: String { t("Almost Done", "Σχεδόν Έτοιμα") }
    var sortEarned: String { t("Earned", "Κερδισμένα") }
    var sortOutstanding: String { t("Outstanding", "Εκκρεμή") }
    var achEarnedHeader: String { t("Earned", "Κερδισμένα") }
    var achOutstandingHeader: String { t("Outstanding", "Σε εξέλιξη") }
    var achNoneInCategory: String { t("Nothing here yet", "Τίποτα εδώ ακόμα") }
    func levelsEarned(_ done: Int, _ all: Int) -> String { t("\(done) of \(all) levels earned", "\(done) από \(all) επίπεδα") }
    func levelBestSoFar(_ best: String, _ target: String, _ medal: String) -> String {
        t("Next: \(medal). Your best is \(best) of \(target)", "Επόμενο: \(medal). Το καλύτερό σας είναι \(best) από \(target)")
    }
    func levelToGo(_ left: String, _ medal: String) -> String { t("\(left) to go to reach \(medal)", "Απομένουν \(left) για: \(medal)") }
    var levelNotYet: String { t("Not earned yet", "Δεν έχει κερδηθεί ακόμα") }
    var levelAllEarned: String { t("You have earned every level here. 🎉", "Κερδίσατε όλα τα επίπεδα. 🎉") }
    var levelWhatCounts: String { t("What counts", "Τι μετράει") }
    func levelRule(_ unit: String) -> String {
        switch unit {
        case "km_single": t("The distance of one activity. Hills don't add extra.", "Η απόσταση μίας δραστηριότητας. Οι ανηφόρες δεν μετράνε επιπλέον.")
        case "km_total": t("The distance of every activity added together. Each 10 m you climb adds an extra 0.1 km.", "Η απόσταση όλων των δραστηριοτήτων μαζί. Κάθε 10 μ ανάβασης προσθέτουν 0,1 χλμ.")
        case "km_day": t("All activities of this type on the same day added together. Hills don't add extra.", "Όλες οι δραστηριότητες αυτού του είδους την ίδια ημέρα. Οι ανηφόρες δεν μετράνε επιπλέον.")
        case "days_streak": t("The most days in a row on which you recorded an activity.", "Οι περισσότερες συνεχόμενες ημέρες με δραστηριότητα.")
        case "m_single": t("The metres climbed in one activity: walk, run or ride.", "Τα μέτρα ανάβασης σε μία δραστηριότητα: περπάτημα, τρέξιμο ή ποδήλατο.")
        case "m_total": t("The metres climbed in all your activities added together.", "Τα μέτρα ανάβασης σε όλες τις δραστηριότητες μαζί.")
        default: t("A one-off medal. It has no levels.", "Μοναδικό μετάλλιο, χωρίς επίπεδα.")
        }
    }
    var unitMetres: String { t("m", "μ") }
    var unitKm: String { t("km", "χλμ") }
    var unitDays: String { t("days", "ημέρες") }
    func tierLabel(_ tier: MedalTier) -> String {
        switch tier {
        case .bronze: t("BRONZE", "ΧΑΛΚΙΝΟ")
        case .silver: t("SILVER", "ΑΣΗΜΕΝΙΟ")
        case .gold: t("GOLD", "ΧΡΥΣΟ")
        case .special: t("SPECIAL", "ΕΙΔΙΚΟ")
        }
    }
    var exAddAnother: String { t("Add another", "Προσθήκη άλλου") }
    func exSaveAll(_ n: Int) -> String {
        n == 1 ? t("Save 1 target", "Αποθήκευση 1 στόχου") : t("Save \(n) targets", "Αποθήκευση \(n) στόχων")
    }
    func exStagedCount(_ n: Int) -> String {
        n == 1 ? t("1 target to add", "1 στόχος προς προσθήκη") : t("\(n) targets to add", "\(n) στόχοι προς προσθήκη")
    }
    var exGroupBy: String { t("Group by", "Ομαδοποίηση") }
    func exGroupLabel(_ p: TargetPeriod) -> String {
        switch p {
        case .DAILY: t("Day", "Ημέρα")
        case .WEEKLY: t("Week", "Εβδομάδα")
        case .MONTHLY: t("Month", "Μήνας")
        }
    }
    func exWeekOf(_ date: String) -> String { t("Week of \(date)", "Εβδομάδα \(date)") }
    func elevationRange(_ low: String, _ high: String) -> String {
        t("Lowest \(low), highest \(high) from the start", "Χαμηλότερο \(low), υψηλότερο \(high) από την αρχή")
    }
    var heightStartLine: String { t("Start height", "Ύψος εκκίνησης") }
    var newest: String { t("Newest", "Νεότερες") }
    var oldest: String { t("Oldest", "Παλαιότερες") }
    var clearAllRuns: String { t("Clear all runs", "Διαγραφή όλων") }
    /// iOS asks before clearing (Android clears at once).
    func clearAllConfirm(_ n: Int) -> String {
        t("Delete all \(n) activities? This can't be undone. A backup in Options keeps a copy.",
          "Διαγραφή και των \(n) δραστηριοτήτων; Δεν αναιρείται. Ένα αντίγραφο ασφαλείας στις Επιλογές κρατά αντίγραφο.")
    }
    var saverChip: String { t("Save battery", "Εξοικονόμηση") }
    var saverChipOn: String { t("Saving battery", "Εξοικονόμηση ενεργή") }
    var saverTitle: String { t("Save battery", "Εξοικονόμηση μπαταρίας") }
    /// Android's text without the notification line (iOS has no running notification).
    var saverExplain: String {
        t("When this is on:\n\n• During an activity the screen turns black and dim after 15 seconds, showing time and distance. Tap to see the map.\n• Buddies get your live position every 30 seconds instead of 10.\n\nYour route, distance, climb and voice coaching are recorded as normal.\n\nTip: locking your screen saves the most.",
          "Όταν είναι ενεργή:\n\n• Κατά τη δραστηριότητα η οθόνη γίνεται μαύρη και χαμηλής φωτεινότητας μετά από 15 δευτερόλεπτα, με τον χρόνο και την απόσταση. Πατήστε για τον χάρτη.\n• Οι φίλοι λαμβάνουν τη θέση σας κάθε 30 δευτερόλεπτα αντί για 10.\n\nΗ διαδρομή, η απόσταση, η ανάβαση και η φωνητική καθοδήγηση καταγράφονται κανονικά.\n\nΣυμβουλή: το κλείδωμα της οθόνης εξοικονομεί τα περισσότερα.")
    }
    var saverTurnOn: String { t("Turn on", "Ενεργοποίηση") }
    var saverTurnOff: String { t("Turn off", "Απενεργοποίηση") }
    var saverPhoneSettings: String { t("Phone battery settings", "Ρυθμίσεις μπαταρίας τηλεφώνου") }
    var saverTapForMap: String { t("Saving battery · tap to show the map", "Εξοικονόμηση μπαταρίας · πατήστε για τον χάρτη") }
    var myProfile: String { t("My Profile", "Το Προφίλ μου") }
    var welcomeTitle: String { t("👋 Welcome to Joggin!", "👋 Καλώς ήρθατε στο Joggin!") }
    var whatsYourName: String { t("What's your name?", "Πώς σας λένε;") }
    var enterYourName: String { t("Enter your name", "Εισαγάγετε το όνομά σας") }
    var letsGo: String { t("Let's go!", "Πάμε!") }
    func welcomeUser(_ n: String) -> String { t("Welcome, \(n) 👋", "Καλώς ήρθατε, \(n) 👋") }
    var appTheme: String { t("App Theme", "Θέμα Εφαρμογής") }
    var routeColour: String { t("Route colour", "Χρώμα Διαδρομής") }
    var colorLightGreen: String { t("Light Green", "Ανοιχτό Πράσινο") }
    var colorBlue: String { t("Blue", "Μπλε") }
    var colorOrange: String { t("Orange", "Πορτοκαλί") }
    var colorRed: String { t("Red", "Κόκκινο") }
    var colorPurple: String { t("Purple", "Μοβ") }
    var colorWhite: String { t("White", "Λευκό") }
    var achievementNotifTitle: String { t("Achievement unlocked 🏅", "Ξεκλείδωμα επιτεύγματος 🏅") }
    func achievementNotifBody(_ name: String) -> String { t("You earned \"\(name)\"!", "Κερδίσατε «\(name)»!") }
    func medalsEarned(_ n: Int, of total: Int) -> String { t("\(n) of \(total) earned", "\(n) από \(total) κερδισμένα") }
    var newMedal: String { t("New medal!", "Νέο μετάλλιο!") }
    func earnedOn(_ d: Date) -> String {
        t("Earned \(d.formatted(date: .abbreviated, time: .omitted))", "Κερδήθηκε \(d.formatted(date: .abbreviated, time: .omitted))")
    }
    var hillsNote: String { t("Each 100 m climbed adds 1 km to the total-distance medals.", "Κάθε 100 μ ανάβασης προσθέτει 1 χλμ στα μετάλλια συνολικής απόστασης.") }
    func category(_ c: MedalCategory) -> String {
        switch c {
        case .walking: t("🚶 Walking", "🚶 Περπάτημα")
        case .running: t("🏃 Running", "🏃 Τρέξιμο")
        case .cycling: t("🚴 Cycling", "🚴 Ποδήλατο")
        case .climbing: t("⛰️ Climbing", "⛰️ Ανάβαση")
        case .streaks: t("📅 Streaks", "📅 Σερί")
        case .special: t("✨ Special", "✨ Ειδικά")
        }
    }

    // Voice coach cues (CoachCues in VoiceCoach.kt).
    func coachKmCue(km: Int, total: String, split: String) -> String {
        lang == .greek
            ? "\(km == 1 ? "1 χιλιόμετρο" : "\(km) χιλιόμετρα"). Χρόνος \(total). Τελευταίο χιλιόμετρο \(split)."
            : "\(km == 1 ? "1 kilometre" : "\(km) kilometres"). Time \(total). Last kilometre \(split)."
    }

    func spokenDuration(_ totalSec: Int64) -> String {
        let h = Int(totalSec / 3600), m = Int((totalSec % 3600) / 60), s = Int(totalSec % 60)
        if h > 0 {
            let hrs = lang == .greek ? (h == 1 ? "1 ώρα" : "\(h) ώρες") : (h == 1 ? "1 hour" : "\(h) hours")
            return m == 0 ? hrs : "\(hrs) \(minutes(m))"
        }
        let secs = lang == .greek ? (s == 1 ? "1 δευτερόλεπτο" : "\(s) δευτερόλεπτα") : (s == 1 ? "1 second" : "\(s) seconds")
        return m == 0 ? secs : (s == 0 ? minutes(m) : "\(minutes(m)) \(secs)")
    }

    private func minutes(_ m: Int) -> String {
        lang == .greek ? (m == 1 ? "1 λεπτό" : "\(m) λεπτά") : (m == 1 ? "1 minute" : "\(m) minutes")
    }
}
