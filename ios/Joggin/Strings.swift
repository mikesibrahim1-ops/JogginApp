import Foundation

enum AppLanguage: String, CaseIterable, Identifiable {
    case english = "en", greek = "el"
    var id: String { rawValue }
    var voiceCode: String { self == .greek ? "el-GR" : "en-GB" }
}

/// App text in English and Greek, worded as in the Android app (Strings.kt).
struct AppStrings {
    let lang: AppLanguage

    private func t(_ en: String, _ el: String) -> String { lang == .greek ? el : en }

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
          "Το Joggin δεν πουλάει τα δεδομένα σας. Ούτε σε διαφημιστές, ούτε σε μεσίτες δεδομένων, ούτε σε κανέναν.")
    }
    var privacyIntro: String { t("The app only collects what it needs to work:", "Η εφαρμογή συλλέγει μόνο ό,τι χρειάζεται για να λειτουργεί:") }
    var privacyLocation: String {
        t("Your location and route: to measure distance, pace, height and splits, and to draw your map. Kept on this phone.",
          "Η τοποθεσία και η διαδρομή σας: για τη μέτρηση απόστασης, ρυθμού, υψομέτρου και ενδιάμεσων χρόνων, και για τον χάρτη σας. Μένουν σε αυτό το τηλέφωνο.")
    }
    var privacyNoTracking: String { t("No adverts. No tracking. No analytics. No profiling.", "Χωρίς διαφημίσεις. Χωρίς παρακολούθηση. Χωρίς αναλύσεις. Χωρίς προφίλ.") }
    var privacyWhy: String {
        t("Many free apps are paid for with your personal information. Joggin is made for people who don't want that trade.",
          "Πολλές δωρεάν εφαρμογές πληρώνονται με τα προσωπικά σας στοιχεία. Το Joggin φτιάχτηκε για όσους δεν θέλουν αυτή την ανταλλαγή.")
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
