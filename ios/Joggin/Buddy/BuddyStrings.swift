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
    var cancel: String { t("Cancel", "Άκυρο") }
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
    var buddyPermissionNeeded: String {
        t("Buddy Link needs location permission. Allow it in Settings, then turn Buddy Link on again.",
          "Ο Σύνδεσμος Φίλου χρειάζεται άδεια τοποθεσίας. Επιτρέψτε την στις Ρυθμίσεις και ενεργοποιήστε ξανά τον Σύνδεσμο Φίλου.")
    }
}
