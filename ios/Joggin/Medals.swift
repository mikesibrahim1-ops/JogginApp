import Foundation

/// The medal list and rules, ported from Android Achievements.kt (same ids, names, thresholds).
/// Pure: evaluated from the saved routes with an injected calendar (MedalsTests).
enum MedalTier { case bronze, silver, gold, special }
enum MedalCategory: CaseIterable { case walking, running, cycling, climbing, streaks, special }

struct Medal: Identifiable {
    let id: String
    let tier: MedalTier
    let category: MedalCategory
    let icon: String
    let requirement: Double
    let unit: String          // km_single, km_total, km_day, m_single, m_total, days_streak, special
    let titleEn: String, descEn: String
    let titleEl: String, descEl: String

    func title(_ lang: AppLanguage) -> String { lang == .greek ? titleEl : titleEn }
    func desc(_ lang: AppLanguage) -> String { lang == .greek ? descEl : descEn }
}

struct MedalProgress: Identifiable {
    let medal: Medal
    let progress: Double      // 0...1
    let earned: Date?
    var id: String { medal.id }
}

enum Medals {
    private static func m(_ id: String, _ tier: MedalTier, _ cat: MedalCategory, _ icon: String, _ req: Double, _ unit: String,
                          _ tEn: String, _ dEn: String, _ tEl: String, _ dEl: String) -> Medal {
        Medal(id: id, tier: tier, category: cat, icon: icon, requirement: req, unit: unit,
              titleEn: tEn, descEn: dEn, titleEl: tEl, descEl: dEl)
    }

    /// The levels of a medal's family, easiest first: same category and unit, specials
    /// excluded (Android achievementLadder). Empty for a one-off.
    static func ladder(_ m: Medal) -> [Medal] {
        guard m.tier != .special else { return [] }
        return all.filter { $0.tier != .special && $0.category == m.category && $0.unit == m.unit }
            .sorted { $0.requirement < $1.requirement }
    }

    static let all: [Medal] = [
        m("walk_first", .bronze, .walking, "👟", 1, "km_single", "First Steps", "Walk 1 km in a single event", "Πρώτα Βήματα", "Περπατήστε 1 χλμ σε μία δραστηριότητα"),
        m("walk_5total", .bronze, .walking, "🚶", 5, "km_total", "Stroller", "Walk 5 km total (hills count extra)", "Περιπατητής", "Περπατήστε 5 χλμ συνολικά (οι ανηφόρες μετράνε επιπλέον)"),
        m("walk_5day", .silver, .walking, "🌤️", 5, "km_day", "Daily Wanderer", "Walk 5 km in one day", "Καθημερινός Εξερευνητής", "Περπατήστε 5 χλμ σε μία ημέρα"),
        m("walk_5single", .silver, .walking, "🎯", 5, "km_single", "Solid Stroll", "Walk 5 km in one event", "Σταθερή Βόλτα", "Περπατήστε 5 χλμ σε μία δραστηριότητα"),
        m("walk_10day", .gold, .walking, "🏅", 10, "km_day", "Ten K Day", "Walk 10 km in one day", "Δέκα Χιλιόμετρα την Ημέρα", "Περπατήστε 10 χλμ σε μία ημέρα"),
        m("walk_10single", .gold, .walking, "🏆", 10, "km_single", "Marathon Walker", "Walk 10 km in one event", "Μαραθωνοδρόμος Περπατήματος", "Περπατήστε 10 χλμ σε μία δραστηριότητα"),
        m("walk_50total", .gold, .walking, "🥾", 50, "km_total", "Trail Blazer", "Walk 50 km total (hills count extra)", "Πρωτοπόρος Μονοπατιών", "Περπατήστε 50 χλμ συνολικά (οι ανηφόρες μετράνε επιπλέον)"),
        m("walk_early", .special, .walking, "🌅", 1, "special", "Early Bird", "Complete a walk before 7:00 AM", "Πρωινό Πουλί", "Ολοκληρώστε περπάτημα πριν τις 7:00 π.μ."),
        m("walk_night", .special, .walking, "🌙", 1, "special", "Night Owl", "Complete a walk after 9:00 PM", "Νυχτοπούλι", "Ολοκληρώστε περπάτημα μετά τις 9:00 μ.μ."),
        m("run_first", .bronze, .running, "🏃", 1, "km_single", "Off the Couch", "Run 1 km in a single event", "Έξω από τον Καναπέ", "Τρέξτε 1 χλμ σε μία δραστηριότητα"),
        m("run_5total", .bronze, .running, "🔥", 5, "km_total", "Warming Up", "Run 5 km total (hills count extra)", "Προθέρμανση", "Τρέξτε 5 χλμ συνολικά (οι ανηφόρες μετράνε επιπλέον)"),
        m("run_5single", .silver, .running, "🎽", 5, "km_single", "5K Finisher", "Run 5 km in one event", "Τερματισμός 5 χλμ", "Τρέξτε 5 χλμ σε μία δραστηριότητα"),
        m("run_5day", .silver, .running, "📏", 5, "km_day", "Daily Miler", "Run 5 km in one day", "Καθημερινός Δρομέας", "Τρέξτε 5 χλμ σε μία ημέρα"),
        m("run_10single", .gold, .running, "💪", 10, "km_single", "10K Crusher", "Run 10 km in one event", "Δαμαστής των 10 χλμ", "Τρέξτε 10 χλμ σε μία δραστηριότητα"),
        m("run_10day", .gold, .running, "🏅", 10, "km_day", "Double Digits", "Run 10 km in one day", "Διψήφια Νούμερα", "Τρέξτε 10 χλμ σε μία ημέρα"),
        m("run_21single", .gold, .running, "🏆", 21.1, "km_single", "Half Marathon Hero", "Run 21.1 km in one event", "Ήρωας Ημιμαραθωνίου", "Τρέξτε 21,1 χλμ σε μία δραστηριότητα"),
        m("run_100total", .gold, .running, "💯", 100, "km_total", "Century Club", "Run 100 km total (hills count extra)", "Λέσχη των Εκατό", "Τρέξτε 100 χλμ συνολικά (οι ανηφόρες μετράνε επιπλέον)"),
        m("run_speed", .special, .running, "⚡", 1, "special", "Speed Demon", "Run 1 km in under 5 minutes", "Δαίμονας Ταχύτητας", "Τρέξτε 1 χλμ σε λιγότερο από 5 λεπτά"),
        m("run_streak3", .special, .running, "📅", 3, "days_streak", "Consistent Runner", "Run 3 days in a row", "Σταθερός Δρομέας", "Τρέξτε 3 ημέρες στη σειρά"),
        m("cycle_first", .bronze, .cycling, "🚲", 2, "km_single", "First Ride", "Cycle 2 km in a single event", "Πρώτη Βόλτα", "Κάντε ποδήλατο 2 χλμ σε μία δραστηριότητα"),
        m("cycle_10total", .bronze, .cycling, "⚙️", 10, "km_total", "Pedal Pusher", "Cycle 10 km total (hills count extra)", "Ποδηλάτης", "Κάντε ποδήλατο 10 χλμ συνολικά (οι ανηφόρες μετράνε επιπλέον)"),
        m("cycle_20single", .silver, .cycling, "🛣️", 20, "km_single", "Twenty K Ride", "Cycle 20 km in one event", "Διαδρομή 20 χλμ", "Κάντε ποδήλατο 20 χλμ σε μία δραστηριότητα"),
        m("cycle_20day", .silver, .cycling, "📊", 20, "km_day", "Daily Rider", "Cycle 20 km in one day", "Καθημερινός Ποδηλάτης", "Κάντε ποδήλατο 20 χλμ σε μία ημέρα"),
        m("cycle_50single", .gold, .cycling, "🏔️", 50, "km_single", "Fifty K Warrior", "Cycle 50 km in one event", "Πολεμιστής των 50 χλμ", "Κάντε ποδήλατο 50 χλμ σε μία δραστηριότητα"),
        m("cycle_50day", .gold, .cycling, "🦵", 50, "km_day", "Iron Legs", "Cycle 50 km in one day", "Σιδερένια Πόδια", "Κάντε ποδήλατο 50 χλμ σε μία ημέρα"),
        m("cycle_100total", .gold, .cycling, "💯", 100, "km_total", "Century Cyclist", "Cycle 100 km total (hills count extra)", "Ποδηλάτης των Εκατό", "Κάντε ποδήλατο 100 χλμ συνολικά (οι ανηφόρες μετράνε επιπλέον)"),
        m("cycle_hill", .special, .cycling, "⛰️", 500, "special", "Hill Climber", "Cycle with 500m+ elevation in one event", "Αναρριχητής Λόφων", "Ποδηλατήστε με υψομετρική διαφορά 500μ+ σε μία δραστηριότητα"),
        m("cycle_speed", .special, .cycling, "🏎️", 1, "special", "Speed Racer", "Cycle 1 km in under 2 minutes", "Αγωνιστής Ταχύτητας", "Κάντε ποδήλατο 1 χλμ σε λιγότερο από 2 λεπτά"),
        m("climb_20", .bronze, .climbing, "🌱", 20, "m_single", "First Climb", "Climb 20 m in one activity", "Πρώτη Ανάβαση", "Ανεβείτε 20 μ σε μία δραστηριότητα"),
        m("climb_50", .silver, .climbing, "⛰️", 50, "m_single", "Hill Seeker", "Climb 50 m in one activity", "Κυνηγός Λόφων", "Ανεβείτε 50 μ σε μία δραστηριότητα"),
        m("climb_100", .gold, .climbing, "🏔️", 100, "m_single", "Summit Pusher", "Climb 100 m in one activity", "Προς την Κορυφή", "Ανεβείτε 100 μ σε μία δραστηριότητα"),
        m("climb_500total", .bronze, .climbing, "🧗", 500, "m_total", "Uphill Habit", "Climb 500 m in total", "Συνήθεια της Ανηφόρας", "Ανεβείτε 500 μ συνολικά"),
        m("climb_1000total", .silver, .climbing, "🚀", 1000, "m_total", "Kilometre High", "Climb 1,000 m in total", "Ένα Χιλιόμετρο Ψηλά", "Ανεβείτε 1.000 μ συνολικά"),
        m("climb_5000total", .gold, .climbing, "🗻", 5000, "m_total", "Mountain Heart", "Climb 5,000 m in total", "Καρδιά του Βουνού", "Ανεβείτε 5.000 μ συνολικά"),
        m("streak_2", .bronze, .streaks, "📆", 2, "days_streak", "Getting Started", "Be active 2 days in a row", "Ξεκίνημα", "Δραστήριοι 2 ημέρες στη σειρά"),
        m("streak_7", .silver, .streaks, "🗓️", 7, "days_streak", "Week Warrior", "Be active 7 days in a row", "Πολεμιστής της Εβδομάδας", "Δραστήριοι 7 ημέρες στη σειρά"),
        m("streak_14", .gold, .streaks, "📋", 14, "days_streak", "Fortnight Fighter", "Be active 14 days in a row", "Μαχητής των Δεκαπέντε", "Δραστήριοι 14 ημέρες στη σειρά"),
        m("streak_30", .gold, .streaks, "🏆", 30, "days_streak", "Monthly Machine", "Be active 30 days in a row", "Μηχανή του Μήνα", "Δραστήριοι 30 ημέρες στη σειρά"),
        m("streak_comeback", .special, .streaks, "🔄", 1, "special", "Comeback Kid", "Return after 7+ days of inactivity", "Παιδί της Επιστροφής", "Επιστροφή μετά από 7+ ημέρες αδράνειας"),
        m("special_social", .special, .special, "🦋", 1, "special", "Social Butterfly", "Share an activity to social media", "Κοινωνική Πεταλούδα", "Μοιραστείτε μια δραστηριότητα στα μέσα κοινωνικής δικτύωσης"),
        m("special_explore", .special, .special, "🗺️", 3, "special", "Explorer", "Complete activities in 3 different locations", "Εξερευνητής", "Ολοκληρώστε δραστηριότητες σε 3 διαφορετικές τοποθεσίες"),
        m("special_allround", .special, .special, "🎯", 3, "special", "All-Rounder", "Walk, run, AND cycle in one week", "Πλήρης Αθλητής", "Περπάτημα, τρέξιμο ΚΑΙ ποδήλατο σε μία εβδομάδα"),
        m("special_sunrise", .special, .special, "🌅", 2, "special", "Sunrise to Sunset", "Activity before 8 AM and after 6 PM same day", "Από την Ανατολή στη Δύση", "Δραστηριότητα πριν τις 8 π.μ. και μετά τις 6 μ.μ. την ίδια ημέρα"),
    ]

    /// Each 100 m climbed adds 1 km to the total-distance medals.
    static func hillBoostKm(_ climbM: Float?) -> Double { Double(climbM ?? 0) / 100 }

    static func evaluate(_ allRoutes: [SavedRoute], calendar cal: Calendar = .current) -> [MedalProgress] {
        let routes = allRoutes.filter { $0.manual != true }.sorted { $0.timestamp < $1.timestamp }
        func has(_ r: SavedRoute, _ type: Int) -> Bool { (r.activityTypes ?? [r.activityType]).contains(type) }
        let byType: [MedalCategory: [SavedRoute]] = [
            .walking: routes.filter { has($0, 0) }, .running: routes.filter { has($0, 1) }, .cycling: routes.filter { has($0, 2) },
        ]
        var dist: [String: Double] = [:]
        for r in routes { dist[r.id] = r.distanceKm }
        func km(_ r: SavedRoute) -> Double { dist[r.id] ?? 0 }
        func day(_ r: SavedRoute) -> Date { cal.startOfDay(for: r.date) }
        func hour(_ r: SavedRoute) -> Int { cal.component(.hour, from: r.date) }
        func avgMovingSpeed(_ r: SavedRoute) -> Double {
            let mv = r.points.filter { $0.speed > 0 }
            return mv.isEmpty ? 0 : mv.reduce(0) { $0 + Double($1.speed) } / Double(mv.count)
        }
        /// The day a run of consecutive active days first reaches `n`, or nil; plus the longest run.
        func streak(_ rs: [SavedRoute], reaching n: Int) -> (longest: Int, reachedOn: Date?) {
            let days = Set(rs.map(day)).sorted()
            var longest = 0, run = 0, reached: Date?
            var prev: Date?
            for d in days {
                run = prev.flatMap { cal.date(byAdding: .day, value: 1, to: $0) } == d ? run + 1 : 1
                longest = max(longest, run)
                if run >= n && reached == nil { reached = d }
                prev = d
            }
            return (longest, reached)
        }
        func firstWhere(_ rs: [SavedRoute], _ test: (SavedRoute) -> Bool) -> Date? { rs.first(where: test)?.date }

        return all.map { medal in
            let req = medal.requirement
            let rs = byType[medal.category] ?? routes
            func ratio(_ v: Double) -> Double { min(v / req, 1) }
            func flag(_ d: Date?) -> (Double, Date?) { (d == nil ? 0 : 1, d) }

            let result: (Double, Date?)
            switch (medal.unit, medal.id) {
            case ("km_single", _):
                result = (ratio(rs.map(km).max() ?? 0), firstWhere(rs) { km($0) >= req })
            case ("km_total", _):
                var cum = 0.0
                var crossed: Date?
                for r in rs {
                    cum += km(r) + hillBoostKm(r.elevGain)
                    if crossed == nil && cum >= req { crossed = r.date }
                }
                result = (ratio(cum), crossed)
            case ("km_day", _):
                let days = Dictionary(grouping: rs, by: day).mapValues { $0.reduce(0) { $0 + km($1) } }
                result = (ratio(days.values.max() ?? 0), days.filter { $0.value >= req }.keys.min())
            case ("m_single", _), (_, "cycle_hill"):
                result = (ratio(Double(rs.map { $0.elevGain ?? 0 }.max() ?? 0)), firstWhere(rs) { Double($0.elevGain ?? 0) >= req })
            case ("m_total", _):
                var cum = 0.0
                var crossed: Date?
                for r in routes {
                    cum += Double(r.elevGain ?? 0)
                    if crossed == nil && cum >= req { crossed = r.date }
                }
                result = (ratio(cum), crossed)
            case ("days_streak", _):
                let s = streak(rs, reaching: Int(req))
                result = (ratio(Double(s.longest)), s.reachedOn)
            case (_, "walk_early"): result = flag(firstWhere(rs) { hour($0) < 7 })
            case (_, "walk_night"): result = flag(firstWhere(rs) { hour($0) >= 21 })
            case (_, "run_speed"): result = flag(firstWhere(rs) { avgMovingSpeed($0) >= 1000.0 / 300 })
            case (_, "cycle_speed"): result = flag(firstWhere(rs) { avgMovingSpeed($0) >= 1000.0 / 120 })
            case (_, "streak_comeback"):
                let days = Set(routes.map(day)).sorted()
                let back = zip(days, days.dropFirst()).first { cal.dateComponents([.day], from: $0, to: $1).day! >= 7 }?.1
                result = flag(back)
            case (_, "special_social"):
                result = flag(routes.compactMap(\.sharedAt).min().map { Date(timeIntervalSince1970: Double($0) / 1000) })
            case (_, "special_explore"):
                var cells = Set<String>()
                var reached: Date?
                for r in routes {
                    guard let p = r.points.first else { continue }
                    cells.insert("\(Int64(p.lat * 10))_\(Int64(p.lon * 10))")
                    if reached == nil && Double(cells.count) >= req { reached = r.date }
                }
                result = (ratio(Double(cells.count)), reached)
            case (_, "special_allround"):
                let week: Int64 = 7 * 86_400_000
                let hit = routes.first { end in
                    let types = Set(routes.filter { $0.timestamp <= end.timestamp && $0.timestamp >= end.timestamp - week }
                        .flatMap { $0.activityTypes ?? [$0.activityType] })
                    return types.isSuperset(of: [0, 1, 2])
                }
                result = flag(hit?.date)
            case (_, "special_sunrise"):
                let early = Set(routes.filter { hour($0) < 8 }.map(day))
                result = flag(routes.first { hour($0) >= 18 && early.contains(day($0)) }.map(day))
            default:
                result = (0, nil)
            }
            return MedalProgress(medal: medal, progress: result.1 != nil ? 1 : result.0, earned: result.1)
        }
    }
}
