import Foundation

/// One accepted GPS fix. Field names match the Android app's JSON (Models.kt) so routes
/// can later move between the two apps.
struct Point: Codable, Equatable {
    var lat: Double
    var lon: Double
    var timeMs: Int64
    var speed: Float
    /// Height in metres; nil when the fix had none.
    var alt: Double? = nil
    /// True when the height came from the barometer.
    var baro: Bool? = nil
    /// True on the first point after a pause: no distance, time or climb joins it to the one before.
    var afterPause: Bool? = nil
}

enum ActivityMode: Int, Codable, CaseIterable, Identifiable {
    case walk = 0, run = 1, cycle = 2
    var id: Int { rawValue }
    var emoji: String {
        switch self { case .walk: "🚶"; case .run: "🏃"; case .cycle: "🚴" }
    }
}

/// A finished activity. Same field names as Android's SavedRoute (RouteStorage.kt).
struct SavedRoute: Codable, Identifiable, Equatable {
    var id: String
    var points: [Point]
    var avgSpeed: Float
    var minSpeed: Float
    var maxSpeed: Float
    var calories: Float
    var timestamp: Int64
    var activityType: Int = 0
    var steps: Int = 0
    var title: String? = nil
    var elevGain: Float? = nil
    var elevLoss: Float? = nil
    /// Set by Android on hand-drawn routes; they don't count for records.
    var manual: Bool? = nil
    /// The partner's name on an activity done together (Android).
    var buddyName: String? = nil
    /// Every type a blended Android activity counts as; nil = just activityType.
    var activityTypes: [Int]? = nil
    /// When the activity was first shared (ms); earns Social Butterfly.
    var sharedAt: Int64? = nil
    /// Walk together (Android field names): one partner's route, or a multiwalk's routes.
    var buddyPoints: [Point]? = nil
    var partnerAppId: String? = nil
    var groupRoutes: [PartnerRoute]? = nil

    /// Everyone walked with, from either form (partnerRoutes() on Android).
    var partnerRoutes: [PartnerRoute] {
        if let g = groupRoutes?.filter({ $0.points.count >= 2 }), !g.isEmpty { return g }
        if let b = buddyPoints, b.count >= 2 { return [PartnerRoute(appId: partnerAppId, name: buddyName ?? "", points: b)] }
        return []
    }

    var mode: ActivityMode { ActivityMode(rawValue: activityType) ?? .walk }
    var date: Date { Date(timeIntervalSince1970: Double(timestamp) / 1000) }
    var distanceKm: Double { RunMath.distanceKm(points) }
    var durationSec: Int64 { RunMath.movingDurationSec(points) }
}

/// A partner's route saved with an activity done together.
struct PartnerRoute: Codable, Equatable {
    var appId: String?
    var name: String
    var points: [Point]
}
