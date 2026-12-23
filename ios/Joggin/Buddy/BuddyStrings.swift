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
    var buddyInviteDialogTitle: String { t("Buddy invite", "Πρόσκληση φίλου") }
    func buddyInviteDialogBody(_ who: String) -> String {
        t("\(who) invited you to be safety buddies on Joggin. Accept to share location while you're both out.",
          "Ο/Η \(who) σας προσκάλεσε να γίνετε φίλοι ασφαλείας στο Joggin. Αποδεχτείτε για να μοιράζεστε την τοποθεσία σας όσο είστε έξω.")
    }
    var buddyInviteAccept: String { t("Accept", "Αποδοχή") }
    var buddyInviteIgnore: String { t("Ignore", "Αγνόηση") }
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
    var statsBadgeOnFoot: String { t("Walking and running", "Περπάτημα και τρέξιμο") }
    var buddyStatusOnline: String { t("Online · sharing", "Συνδεδεμένος · κοινή χρήση") }
    var buddyStatusOffline: String { t("Offline", "Εκτός σύνδεσης") }
    var buddyStatusIDontShare: String { t("You're not sharing with them", "Δεν μοιράζεστε τοποθεσία μαζί του/της") }
    var buddyStatusTheyDontShare: String { t("Not sharing with you yet", "Δεν μοιράζεται ακόμη μαζί σας") }
    /// Where a buddy stands, as one short line (Android buddyStatus).
    func buddyStatus(_ v: BuddyView) -> String {
        if v.isLive() { return buddyStatusOnline }
        if !v.iShare { return buddyStatusIDontShare }
        if !v.theyShare { return buddyStatusTheyDontShare }
        return buddyStatusOffline
    }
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
    // Alerts while the app is in the background (BuddyNotifier on Android).
    var buddyNotifLockScreen: String { t("New Buddy Link update. Unlock to see it.", "Νέα ενημέρωση Buddy Link. Ξεκλειδώστε για να τη δείτε.") }
    var buddyNotifRequestTitle: String { t("New buddy request", "Νέο αίτημα φίλου") }
    var buddyNotifRequestBody: String { t("Someone wants to link with you on Buddy Link", "Κάποιος θέλει να συνδεθεί μαζί σας στον Σύνδεσμο Φίλου") }
    func buddyNotifRequestFrom(_ n: String) -> String { t("\(n) wants to buddy up", "Ο/Η \(n) θέλει να γίνετε φίλοι") }
    var buddyNotifAcceptedTitle: String { t("Buddy request accepted", "Το αίτημα φίλου έγινε αποδεκτό") }
    func buddyNotifAcceptedBody(_ n: String) -> String { t("\(n) is now your buddy", "Ο/Η \(n) είναι πλέον φίλος σας") }
    func buddyNotifCheerTitle(_ n: String) -> String { t("💪 \(n) is cheering you on!", "💪 Ο/Η \(n) σε ενθαρρύνει!") }
    var buddyNotifCheerBody: String { t("Tap to open Joggin.", "Πάτησε για άνοιγμα του Joggin.") }
    func runNotifAccepted(_ n: String) -> String { t("\(n) accepted. Open Joggin to start.", "Ο/Η \(n) αποδέχτηκε. Ανοίξτε το Joggin για έναρξη.") }
    var buddyNotifUnlinkedTitle: String { t("Buddy unlinked", "Αποσύνδεση φίλου") }
    func buddyUnlinkedWarning(_ n: String) -> String { t("\(n) stopped sharing their location", "Ο/Η \(n) σταμάτησε την κοινή χρήση τοποθεσίας") }
    var buddyNotifOnlineTitle: String { t("Buddy online", "Ο φίλος είναι συνδεδεμένος") }
    func buddyNotifOnlineBody(_ n: String) -> String { t("Your buddy, \(n), is online", "Ο/Η \(n), ο φίλος σου, είναι συνδεδεμένος") }
    var buddyNotifLocationSharedTitle: String { t("Location shared", "Κοινοποίηση τοποθεσίας") }
    var buddyNotifLocationSharedBody: String { t("A buddy requested your location just now", "Ένας φίλος ζήτησε την τοποθεσία σας μόλις τώρα") }

    // A buddy's pin on the Track map (JogMap on Android).
    var buddyJustNow: String { t("updated just now", "ενημερώθηκε μόλις τώρα") }
    func buddyMinutesAgo(_ m: Int) -> String { t("updated \(m) min ago", "ενημερώθηκε πριν \(m) λεπτά") }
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

    // Stage 3: walk together / multiwalk.
    func runInvite(_ type: Int) -> String {
        switch type {
        case 1: t("Invite to a run", "Πρόσκληση για τρέξιμο")
        case 2: t("Invite to a ride", "Πρόσκληση για ποδήλατο")
        default: t("Invite to a walk", "Πρόσκληση για περπάτημα")
        }
    }
    func runPickTitle(_ type: Int) -> String {
        switch type {
        case 1: t("Who do you want to run with?", "Με ποιον θέλετε να τρέξετε;")
        case 2: t("Who do you want to ride with?", "Με ποιον θέλετε να κάνετε ποδήλατο;")
        default: t("Who do you want to walk with?", "Με ποιον θέλετε να περπατήσετε;")
        }
    }
    func runInviteTitle(_ type: Int, _ n: String) -> String {
        switch type {
        case 1: t("\(n) wants to run together", "Ο/Η \(n) θέλει να τρέξετε μαζί")
        case 2: t("\(n) wants to ride together", "Ο/Η \(n) θέλει να κάνετε ποδήλατο μαζί")
        default: t("\(n) wants to walk together", "Ο/Η \(n) θέλει να περπατήσετε μαζί")
        }
    }
    func runSendBody(_ n: String) -> String {
        t("\(n) gets an invite. If they accept, the activity starts on both phones. \(n) sees your route live on their map until your activity ends, and their phone keeps a copy of it with that activity in their history. Buddies who already see your location can also see this route while the activity lasts.",
          "Ο/Η \(n) θα λάβει πρόσκληση. Αν την αποδεχτεί, η δραστηριότητα ξεκινά και στα δύο τηλέφωνα. Ο/Η \(n) βλέπει τη διαδρομή σας ζωντανά στον χάρτη μέχρι να τελειώσει η δραστηριότητά σας, και το τηλέφωνό του/της κρατά ένα αντίγραφό της με εκείνη τη δραστηριότητα στο ιστορικό. Όσοι φίλοι βλέπουν ήδη την τοποθεσία σας μπορούν επίσης να δουν αυτή τη διαδρομή όσο διαρκεί η δραστηριότητα.")
    }
    func runInviteBody(_ n: String) -> String {
        t("If you accept, your activity starts now. \(n) sees your route live on their map until your activity ends, and their phone keeps a copy of it with that activity in their history. Buddies who already see your location can also see this route while the activity lasts.",
          "Αν αποδεχτείτε, η δραστηριότητά σας ξεκινά τώρα. Ο/Η \(n) βλέπει τη διαδρομή σας ζωντανά στον χάρτη μέχρι να τελειώσει η δραστηριότητά σας, και το τηλέφωνό του/της κρατά ένα αντίγραφό της με εκείνη τη δραστηριότητα στο ιστορικό. Όσοι φίλοι βλέπουν ήδη την τοποθεσία σας μπορούν επίσης να δουν αυτή τη διαδρομή όσο διαρκεί η δραστηριότητα.")
    }
    func runAlsoInvited(_ names: [String], _ others: Int) -> String {
        let more = others == 1 ? [t("1 other", "1 ακόμη")] : others > 1 ? [t("\(others) others", "\(others) ακόμη")] : []
        var text = t("Also invited: ", "Προσκλήθηκαν επίσης: ") + (names + more).joined(separator: ", ") + "."
        if !names.isEmpty {
            text += t(" Your buddies among them who accept also see your route live and keep a copy in their history.",
                      " Όσοι φίλοι σας από αυτούς αποδεχτούν βλέπουν επίσης τη διαδρομή σας ζωντανά και κρατούν αντίγραφο στο ιστορικό τους.")
        }
        if others > 0 { text += t(" You only see people on the map who are your buddies.", " Στον χάρτη βλέπετε μόνο όσους είναι φίλοι σας.") }
        return text
    }
    var runNobody: String {
        t("You have no buddies to invite yet. Add one with their Buddy code.",
          "Δεν έχετε ακόμη φίλους για πρόσκληση. Προσθέστε έναν με τον κωδικό Buddy του.")
    }
    var runBlockOther: String {
        t("You already have an invite out. Wait for the answer, or cancel it first.",
          "Έχετε ήδη στείλει πρόσκληση. Περιμένετε την απάντηση ή ακυρώστε την πρώτα.")
    }
    var runBlockBusy: String { t("Finish your current activity first.", "Ολοκληρώστε πρώτα την τρέχουσα δραστηριότητα.") }
    var runSend: String { t("Send invite", "Αποστολή πρόσκλησης") }
    func runSendTo(_ n: Int) -> String { t("Send to \(n)", "Αποστολή σε \(n)") }
    func runMaxPicked(_ n: Int) -> String { t("Up to \(n) buddies in one multiwalk.", "Έως \(n) φίλοι σε μία πολλαπλή βόλτα.") }
    var runAccept: String { t("Accept and start", "Αποδοχή και έναρξη") }
    var runNotNow: String { t("Not now", "Όχι τώρα") }
    func runWaiting(_ n: String) -> String { t("Waiting for \(n)…", "Αναμονή για τον/την \(n)…") }
    func runWaitingGroup(_ joined: Int, _ waiting: Int) -> String {
        joined == 0 ? t("Waiting for \(waiting) buddies…", "Αναμονή για \(waiting) φίλους…")
            : t("\(joined) joined · waiting for \(waiting)", "\(joined) μπήκαν · αναμονή για \(waiting)")
    }
    var multiwalkStart: String { t("Start a multiwalk", "Έναρξη πολλαπλής βόλτας") }
    func runDeclined(_ n: String) -> String { t("\(n) can't join right now.", "Ο/Η \(n) δεν μπορεί να συμμετάσχει τώρα.") }
    func runNoAnswer(_ n: String) -> String { t("\(n) didn't answer.", "Ο/Η \(n) δεν απάντησε.") }
    var runSendFailed: String {
        t("The invite couldn't be sent. Check your connection and try again.",
          "Η πρόσκληση δεν στάλθηκε. Ελέγξτε τη σύνδεσή σας και δοκιμάστε ξανά.")
    }
    func runWalkingWith(_ names: String) -> String { t("Together with \(names)", "Μαζί με \(names)") }

    // Stage 4: usernames, pictures, location requests.
    var usernameTitle: String { t("Username", "Όνομα χρήστη") }
    var usernameHint: String { t("Choose a username", "Επιλέξτε όνομα χρήστη") }
    var usernameRules: String {
        t("3 to 20 letters, numbers or _. You can't change it later.", "3 έως 20 λατινικοί χαρακτήρες, αριθμοί ή _. Δεν αλλάζει αργότερα.")
    }
    var usernamePrivate: String { t("Private: nobody can find you by searching", "Ιδιωτικό: κανείς δεν μπορεί να σας βρει με αναζήτηση") }
    var usernamePublic: String {
        t("Public: anyone who types your username can find you", "Δημόσιο: όποιος πληκτρολογήσει το όνομά σας μπορεί να σας βρει")
    }
    var usernamePublicLabel: String { t("Public", "Δημόσιο") }
    var usernameConfirmTitle: String { t("Go public?", "Να γίνει δημόσιο;") }
    func usernameConfirmBody(_ n: String) -> String {
        t("Anyone who types @\(n) will see that name and your initial, or your profile picture if Show my picture to others is on. They can send you a buddy request. Your location and activities are not shown. You can go private again at any time.",
          "Όποιος πληκτρολογήσει @\(n) θα βλέπει αυτό το όνομα και το αρχικό σας, ή τη φωτογραφία προφίλ σας αν είναι ενεργή η επιλογή «Η φωτογραφία μου σε άλλους». Μπορεί να σας στείλει αίτημα φιλίας. Η τοποθεσία και οι δραστηριότητές σας δεν εμφανίζονται. Μπορείτε να το κάνετε ξανά ιδιωτικό όποτε θέλετε.")
    }
    var usernameConfirm: String { t("Go public", "Δημόσιο") }
    func usernamePermanent(_ n: String) -> String {
        t("@\(n) will be your username for good: you can't change it later.", "Το @\(n) θα είναι το μόνιμο όνομα χρήστη σας: δεν αλλάζει αργότερα.")
    }
    var usernameTaken: String { t("That username isn't available", "Αυτό το όνομα χρήστη δεν είναι διαθέσιμο") }
    var usernameFailed: String {
        t("Couldn't save. Check your connection and try again", "Η αποθήκευση απέτυχε. Ελέγξτε τη σύνδεση και δοκιμάστε ξανά")
    }
    var usernameFindTitle: String { t("Find someone by username", "Εύρεση με όνομα χρήστη") }
    var usernameSearch: String { t("Search", "Αναζήτηση") }
    var usernameSearching: String { t("Searching…", "Αναζήτηση…") }
    var usernameNotFound: String { t("No public user with that username", "Δεν υπάρχει δημόσιος χρήστης με αυτό το όνομα") }
    var usernameIsYou: String { t("That's you", "Αυτός είστε εσείς") }
    var usernameAddBuddy: String { t("Add buddy", "Προσθήκη φίλου") }
    var usernameAlreadyBuddy: String { t("Already your buddy", "Είναι ήδη φίλος σας") }
    var usernameRequestSent: String { t("Request sent", "Το αίτημα στάλθηκε") }
    var statsBadgeSwitch: String { t("Show my stats badge", "Εμφάνιση του σήματος στατιστικών") }
    var statsBadgeExplain: String {
        t("Anyone who finds your username sees your total km, activities and achievements (walking and running only)",
          "Όποιος βρει το όνομα χρήστη σας βλέπει τα συνολικά σας χλμ, δραστηριότητες και επιτεύγματα (μόνο περπάτημα και τρέξιμο)")
    }
    var statsBadgeTitle: String { t("Badge of honour", "Τιμητικό σήμα") }
    var statsBadgeKm: String { t("km in total", "χλμ συνολικά") }
    var statsBadgeActivities: String { t("activities", "δραστηριότητες") }
    var statsBadgeAchievements: String { t("achievements", "επιτεύγματα") }
    var buddyPhotoLabel: String { t("Show my picture to others", "Η φωτογραφία μου σε άλλους") }
    var buddyPhotoExplain: String {
        t("Buddies see your profile picture on their map, and so does anyone who finds your username while you are public. Off: they see your initial, and the picture is removed from the server.",
          "Οι φίλοι βλέπουν τη φωτογραφία προφίλ σας στον χάρτη τους, όπως και όποιος βρει το όνομα χρήστη σας όσο είστε δημόσιοι. Απενεργοποιημένο: βλέπουν το αρχικό σας και η φωτογραφία αφαιρείται από τον διακομιστή.")
    }
    var buddyPhotoChoose: String { t("Choose picture", "Επιλογή φωτογραφίας") }
    var buddyPhotoRemove: String { t("Remove picture", "Αφαίρεση φωτογραφίας") }
    var buddyShareModeLabel: String { t("Share my route", "Κοινή χρήση διαδρομής") }
    var buddyShareModePing: String { t("Location only (ping)", "Μόνο τοποθεσία (ping)") }
    var buddyShareModeRoute: String { t("Route (path)", "Διαδρομή (πορεία)") }
    var shareRouteExplain: String { t("Your buddy sees the path you take, not just a dot.", "Ο φίλος σου βλέπει τη διαδρομή σου, όχι μόνο ένα σημείο.") }
    var buddyRouteConsentTitle: String { t("Share your route?", "Κοινή χρήση διαδρομής;") }
    var buddyRouteConsentBody: String {
        t("During your activities, your buddy sees the actual path you take, drawn live on their map. This stays on for future activities until you turn Buddy Link off or switch back to location-only.",
          "Κατά τις δραστηριότητές σας, ο φίλος σας βλέπει την πραγματική διαδρομή που ακολουθείτε, σχεδιασμένη ζωντανά στον χάρτη του. Παραμένει ενεργό και για επόμενες δραστηριότητες, μέχρι να απενεργοποιήσετε τον Σύνδεσμο Φίλου ή να επιστρέψετε σε μόνο τοποθεσία.")
    }
    var buddyRouteConsentAgree: String { t("I understand, share route", "Κατάλαβα, κοινή χρήση") }
    var buddyRouteActiveTitle: String { t("Route sharing is on", "Η κοινή χρήση διαδρομής είναι ενεργή") }
    var buddyRouteActiveBody: String {
        t("Buddy Link is on and you're sharing your route. Your buddy can see the path you take until you switch back to location-only or turn Buddy Link off.",
          "Ο Σύνδεσμος Φίλου είναι ενεργός και μοιράζεστε τη διαδρομή σας. Ο φίλος σας βλέπει την πορεία σας μέχρι να επιστρέψετε σε μόνο τοποθεσία ή να τον απενεργοποιήσετε.")
    }
    var buddyRouteActiveAck: String { t("Got it", "Το κατάλαβα") }
    var buddyHistoryShow: String { t("Show history", "Εμφάνιση ιστορικού") }
    var buddyHistoryHide: String { t("Hide history", "Απόκρυψη ιστορικού") }
    var buddyEyesOnYou: String { t("A buddy can see your location", "Ένας φίλος βλέπει την τοποθεσία σας") }
    var buddyPageStats: String { t("Stats", "Στατιστικά") }
    var buddyStatMemberSince: String { t("Member since", "Μέλος από") }
    var buddyStatBuddiesSince: String { t("Buddies since", "Φίλοι από") }
    var buddyStatRunsTogether: String { t("Done together", "Κάναμε μαζί") }
    func buddyTogetherCount(_ n: Int) -> String {
        n == 1 ? t("1 activity", "1 δραστηριότητα") : t("\(n) activities", "\(n) δραστηριότητες")
    }
    var buddyPageRecentRuns: String { t("Recent activities together", "Πρόσφατες κοινές δραστηριότητες") }
    var buddyPageNoRuns: String { t("No activities together yet. Send an invite!", "Καμία κοινή δραστηριότητα ακόμη. Στείλτε πρόσκληση!") }
    func buddyOpenPageDesc(_ n: String) -> String { t("Open \(n)'s page", "Άνοιγμα σελίδας: \(n)") }
    var buddyShowOnMap: String { t("Show on map", "Εμφάνιση στον χάρτη") }
    var buddyRequestLocation: String { t("Request location now", "Αίτηση τοποθεσίας τώρα") }
    var buddyLocationAsked: String {
        t("Asked. Their position updates if their app is open or recording.",
          "Στάλθηκε. Η θέση ενημερώνεται αν η εφαρμογή τους είναι ανοιχτή ή καταγράφει.")
    }
    var buddyLocationAskWait: String { t("Asked recently. Try again in a couple of minutes.", "Ζητήθηκε πρόσφατα. Δοκιμάστε ξανά σε λίγα λεπτά.") }

    // Live web link (people without the app).
    var shareLiveTitle: String { t("Share my location", "Κοινή χρήση τοποθεσίας") }
    var shareLiveCreate: String { t("Create share link", "Δημιουργία συνδέσμου") }
    var shareLiveLabelHint: String { t("Optional label (e.g. Evening run)", "Προαιρετική ετικέτα (π.χ. Βραδινό τρέξιμο)") }
    func shareLiveRemaining(_ r: String) -> String { t("Link active for \(r)", "Σύνδεσμος ενεργός για \(r)") }
    var shareLiveStop: String { t("Stop sharing", "Διακοπή κοινής χρήσης") }
    var shareLiveCopy: String { t("Copy link", "Αντιγραφή συνδέσμου") }
    var shareLiveShareSubject: String { t("My location on Joggin", "Η τοποθεσία μου στο Joggin") }
    func shareLiveShareBody(_ url: String) -> String { t("See where I am: \(url)", "Δες πού βρίσκομαι: \(url)") }
    var shareLiveSharePill: String { t("Share", "Κοινοποίηση") }
    var shareWarnTitle: String { t("This link is one-way", "Αυτός ο σύνδεσμος είναι μονόδρομος") }
    var shareWarnBody: String {
        t("Anyone who gets this link can see your location for up to 1 hour, and you will not see theirs. It shows where you are now, follows you only while an activity is running, and otherwise changes when you send a new ping. Send it only to someone you know and trust. You can stop it at any time.",
          "Όποιος λάβει τον σύνδεσμο μπορεί να βλέπει την τοποθεσία σας για έως 1 ώρα, χωρίς εσείς να βλέπετε τη δική του. Δείχνει πού βρίσκεστε τώρα, σας ακολουθεί μόνο όσο τρέχει μια δραστηριότητα και αλλιώς αλλάζει όταν στέλνετε νέο στίγμα. Στείλτε τον μόνο σε άτομο που γνωρίζετε και εμπιστεύεστε. Μπορείτε να τον διακόψετε όποτε θέλετε.")
    }
    var shareLinkPing: String { t("Send new ping", "Νέο στίγμα") }
    var shareLinkPingSent: String { t("Ping sent", "Το στίγμα στάλθηκε") }
    var shareLinkPingFailed: String {
        t("Couldn't send the ping. Check location and connection.", "Δεν στάλθηκε το στίγμα. Ελέγξτε την τοποθεσία και τη σύνδεση.")
    }
    var shareLinkCopied: String { t("Link copied", "Ο σύνδεσμος αντιγράφηκε") }
    var shareLinkStopped: String { t("Sharing stopped", "Η κοινή χρήση διακόπηκε") }
    var shareLinkCreateFailed: String {
        t("Couldn't create the link, try again", "Δεν ήταν δυνατή η δημιουργία του συνδέσμου, δοκιμάστε ξανά")
    }
    var shareLinkStopFailed: String { t("Couldn't stop sharing, try again", "Δεν ήταν δυνατή η διακοπή, δοκιμάστε ξανά") }

    var buddyPermissionNeeded: String {
        t("Buddy Link needs location permission. Allow it in Settings, then turn Buddy Link on again.",
          "Ο Σύνδεσμος Φίλου χρειάζεται άδεια τοποθεσίας. Επιτρέψτε την στις Ρυθμίσεις και ενεργοποιήστε ξανά τον Σύνδεσμο Φίλου.")
    }
}
