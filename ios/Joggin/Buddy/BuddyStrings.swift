import Foundation

/// Buddy Link text, worded as in the Android app (Strings.kt) where it exists there.
extension AppStrings {
    var tabBuddies: String { t("Buddies", "Φίλοι") }
    var buddyLink: String { t("Buddy Link", "Σύνδεσμος Φίλου") }
    var buddyLinkEnable: String { t("Enable Buddy Link", "Ενεργοποίηση Συνδέσμου Φίλου") }
    var consentTitle: String { t("Share your location with a buddy", "Μοιραστείτε την τοποθεσία σας με έναν φίλο") }
    var consentBody: String {
        t("When on, your linked buddy can see where you are so they can keep you safe, only while you both have Buddy Link on and location enabled. Either of you can stop or unlink at any time.",
          "Όταν είναι ενεργό, ο συνδεδεμένος φίλος σας βλέπει πού βρίσκεστε για την ασφάλειά σας, μόνο όσο και οι δύο έχετε τον Σύνδεσμο Φίλου ενεργό και την τοποθεσία ανοιχτή. Ο καθένας μπορεί να το σταματήσει ή να αποσυνδεθεί ανά πάσα στιγμή.")
    }
    var consentAgree: String { t("I understand, enable", "Κατάλαβα, ενεργοποίηση") }
    var consentDecline: String { t("Not now", "Όχι τώρα") }
    var yourName: String { t("Your name", "Το όνομά σας") }
    var buddyConnecting: String { t("Connecting…", "Σύνδεση…") }

    var buddyYourCode: String { t("Your Buddy code", "Ο κωδικός σας Buddy") }
    var buddyShowCode: String { t("Show Buddy Code", "Εμφάνιση κωδικού Buddy") }
    var buddyCodeCopied: String { t("Code copied", "Ο κωδικός αντιγράφηκε") }
    var buddyCodeShare: String { t("Send Buddy Invite", "Αποστολή πρόσκλησης φίλου") }
    var buddyShareSubject: String { t("Add me on Joggin as a safety buddy", "Πρόσθεσέ με στο Joggin ως φίλο ασφαλείας") }
    func buddyInviteShareBody(_ name: String, _ appLink: String, _ httpsLink: String) -> String {
        t("\(name) wants to link with you on Joggin as a safety buddy.\n\nAlready have Joggin installed? Tap to open the app and connect:\n\(appLink)\n\nOtherwise tap this link (install Joggin first, then tap again):\n\(httpsLink)",
          "Ο/Η \(name) θέλει να συνδεθεί μαζί σας στο Joggin ως φίλος ασφαλείας.\n\nΈχετε ήδη το Joggin; Πατήστε για να ανοίξει η εφαρμογή και να συνδεθείτε:\n\(appLink)\n\nΔιαφορετικά πατήστε αυτόν τον σύνδεσμο (εγκαταστήστε πρώτα το Joggin και ξαναπατήστε):\n\(httpsLink)")
    }
    var buddyAddByCode: String { t("Add a buddy by code", "Προσθήκη φίλου με κωδικό") }
    var buddyEnterCodeHint: String { t("Enter a friend's code", "Εισαγάγετε τον κωδικό ενός φίλου") }
    var buddyConnect: String { t("Add Buddy", "Προσθήκη φίλου") }
    var buddyInviteSent: String { t("Invite sent", "Η πρόσκληση στάλθηκε") }
    var buddyCodeInvalid: String { t("That code isn't valid", "Μη έγκυρος κωδικός") }
    var buddyCodeUnknown: String { t("No one found with that code", "Δεν βρέθηκε κανείς με αυτόν τον κωδικό") }
    var buddyAlreadyConnected: String {
        t("You're already connected or a request is pending", "Είστε ήδη συνδεδεμένοι ή εκκρεμεί αίτημα")
    }
    var buddySelfInvite: String { t("That's your own code", "Αυτός είναι ο δικός σας κωδικός") }
    var buddyUnavailable: String { t("Buddy Link is temporarily unavailable", "Ο Σύνδεσμος Φίλου δεν είναι προσωρινά διαθέσιμος") }
    var buddyInviteNeedsEnable: String {
        t("Turn on Buddy Link to accept this invite.", "Ενεργοποιήστε τον Σύνδεσμο Φίλου για να αποδεχτείτε αυτή την πρόσκληση.")
    }
    var buddyInviteInvalid: String { t("That invite link isn't valid", "Ο σύνδεσμος πρόσκλησης δεν είναι έγκυρος") }
    var buddyInviteExpired: String {
        t("That invite link has expired. Ask for a new one.", "Ο σύνδεσμος πρόσκλησης έληξε. Ζητήστε νέο.")
    }
    var buddyAdded: String { t("Buddy added", "Ο φίλος προστέθηκε") }
    var buddyRequestSentToInviter: String {
        t("Request sent. They need to accept.", "Το αίτημα στάλθηκε. Πρέπει να το αποδεχτεί.")
    }
    func buddyFailure(_ f: BuddyFailure) -> String {
        switch f {
        case .notFound: buddyCodeUnknown
        case .alreadyConnected: buddyAlreadyConnected
        default: buddyUnavailable
        }
    }

    var buddyInvites: String { t("Invites", "Προσκλήσεις") }
    func buddyInviteFrom(_ who: String) -> String { t("From \(who)", "Από \(who)") }
    var buddyAccept: String { t("Accept", "Αποδοχή") }
    var buddyDecline: String { t("Decline", "Απόρριψη") }
    var buddyRemove: String { t("Remove", "Αφαίρεση") }
    var buddyRemoveConfirm: String {
        t("Unlink this buddy? Location sharing stops for both of you.",
          "Αποσύνδεση αυτού του φίλου; Η κοινή χρήση τοποθεσίας σταματά και για τους δύο.")
    }
    var buddyBuddies: String { t("Buddies", "Φίλοι") }
    var buddyNone: String { t("No buddies yet. Send your invite to a friend.", "Δεν έχετε φίλους ακόμα. Στείλτε την πρόσκλησή σας σε έναν φίλο.") }
    var buddyStatusPending: String { t("Waiting to accept", "Αναμονή αποδοχής") }
    var buddyStatusSharing: String { t("Sharing", "Κοινή χρήση") }
    var buddyStatusUnavailable: String { t("Unavailable", "Μη διαθέσιμος") }
    var shareSwitchLabel: String { t("Share location", "Κοινή χρήση τοποθεσίας") }
    var shareBothOn: String { t("On both ways: you can see each other", "Ενεργή και από τις δύο πλευρές: βλέπετε ο ένας τον άλλο") }
    func shareWaiting(_ n: String) -> String {
        t("Waiting for \(n) to switch you on. Neither of you can see the other yet.",
          "Αναμονή να σας ενεργοποιήσει ο/η \(n). Κανείς δεν βλέπει τον άλλο ακόμα.")
    }
    func shareTheyAsk(_ n: String) -> String {
        t("\(n) has switched you on. Switch on to see each other.",
          "Ο/Η \(n) σας ενεργοποίησε. Ενεργοποιήστε για να βλέπετε ο ένας τον άλλο.")
    }
    var shareOff: String { t("Off: neither of you can see the other", "Ανενεργή: κανείς δεν βλέπει τον άλλο") }
    // Stage 2: cheers, blocking, reports, delete, restore.
    var buddyCheerButton: String { t("💪 Send a cheer", "💪 Στείλε ενθάρρυνση") }
    func buddyCheerSent(_ n: String) -> String { t("💪 Cheer sent to \(n)!", "💪 Η ενθάρρυνση στάλθηκε στον/στην \(n)!") }
    var buddyCheerCooldown: String { t("Hold on a moment before cheering again.", "Περίμενε λίγο πριν ενθαρρύνεις ξανά.") }
    var buddyCheerDailyCap: String { t("You've sent plenty of cheers today.", "Έχεις στείλει αρκετές ενθαρρύνσεις σήμερα.") }
    func buddyCheerReceived(_ n: String) -> String { t("💪 \(n) is cheering you on!", "💪 Ο/Η \(n) σε ενθαρρύνει!") }

    var buddyBlocked: String { t("Blocked", "Αποκλεισμένοι") }
    var buddyBlock: String { t("Block", "Αποκλεισμός") }
    var buddyUnblock: String { t("Unblock", "Άρση αποκλεισμού") }
    var buddyBlockConfirm: String {
        t("Block them? They can't find you by username or send you requests, and a buddy won't see your location or cheers. You can unblock them at any time.",
          "Να γίνει αποκλεισμός; Δεν θα μπορεί να σας βρει με το όνομα χρήστη ούτε να σας στείλει αίτημα, και ένας φίλος δεν θα βλέπει την τοποθεσία ή τα cheers σας. Μπορείτε να άρετε τον αποκλεισμό οποτεδήποτε.")
    }
    var reportAction: String { t("Report", "Αναφορά") }
    func reportTitle(_ n: String) -> String { t("Report \(n)", "Αναφορά: \(n)") }
    var reportExplain: String {
        t("Choose a reason. The report goes to the developer and they are blocked straight away. They aren't told who reported them.",
          "Επιλέξτε λόγο. Η αναφορά στέλνεται στον προγραμματιστή και γίνεται αμέσως αποκλεισμός. Δεν ενημερώνεται ποιος έκανε την αναφορά.")
    }
    func reportReason(_ r: ReportReason) -> String {
        switch r {
        case .name: t("Offensive name", "Προσβλητικό όνομα")
        case .picture: t("Offensive picture", "Προσβλητική φωτογραφία")
        case .harassment: t("Harassment or unwanted requests", "Παρενόχληση ή ανεπιθύμητα αιτήματα")
        case .other: t("Something else", "Κάτι άλλο")
        }
    }
    var reportSent: String { t("Report sent. They are now blocked.", "Η αναφορά στάλθηκε. Έγινε αποκλεισμός.") }
    var reportFailed: String {
        t("They are blocked, but the report wasn't sent. Check your connection and try again.",
          "Έγινε αποκλεισμός, αλλά η αναφορά δεν στάλθηκε. Ελέγξτε τη σύνδεση και δοκιμάστε ξανά.")
    }

    var buddyDeleteData: String { t("Delete my Buddy Link data", "Διαγραφή των δεδομένων μου Buddy Link") }
    var buddyDeleteConfirm: String {
        t("Delete all your Buddy Link data (identity, links, shared location) and turn Buddy Link off? This can't be undone.",
          "Διαγραφή όλων των δεδομένων Buddy Link (ταυτότητα, συνδέσεις, κοινόχρηστη τοποθεσία) και απενεργοποίηση του Buddy Link; Δεν αναιρείται.")
    }
    var buddyDeleteFailed: String {
        t("Your Buddy Link data wasn't fully deleted. Check your connection, turn Buddy Link on and try again.",
          "Τα δεδομένα σας Buddy Link δεν διαγράφηκαν πλήρως. Ελέγξτε τη σύνδεσή σας, ενεργοποιήστε το Buddy Link και δοκιμάστε ξανά.")
    }

    var restoreBuddyTitle: String { t("Restore Buddy Link too?", "Επαναφορά και του Buddy Link;") }
    func restoreBuddyBody(_ id: String) -> String {
        t("This backup also holds a Buddy Link account (\(id)). Restoring it brings back that account's buddies, and they will see your location whenever you share. Only do this if the backup is your own.",
          "Αυτό το αντίγραφο περιέχει και λογαριασμό Buddy Link (\(id)). Με την επαναφορά επιστρέφουν οι φίλοι αυτού του λογαριασμού και θα βλέπουν την τοποθεσία σας όποτε τη μοιράζεστε. Κάντε το μόνο αν το αντίγραφο είναι δικό σας.")
    }
    var restoreBuddyAdopt: String { t("Restore buddies", "Επαναφορά φίλων") }
    var restoreBuddySkip: String { t("Runs only", "Μόνο δραστηριότητες") }

    var buddyPermissionNeeded: String {
        t("Buddy Link needs location permission. Allow it in Settings, then turn Buddy Link on again.",
          "Ο Σύνδεσμος Φίλου χρειάζεται άδεια τοποθεσίας. Επιτρέψτε την στις Ρυθμίσεις και ενεργοποιήστε ξανά τον Σύνδεσμο Φίλου.")
    }
}
