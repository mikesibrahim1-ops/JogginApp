import Foundation
import ImageIO
import UIKit

/// Username rules, the same as Usernames.kt and firestore.rules (the server has the last word).
enum Usernames {
    static let maxLength = 20
    // These lists are repeated in Usernames.kt and firestore.rules; keep all three the same.
    static let system = "admin|administrator|joggin|support|moderator|official|help|system"
    static let anywhere =
        "f+u+c+k+|phuck|f+u+k+(er|ing|off|you)|s+h+i+t+|c+u+n+t+|bitch|biatch|wank|bollock|bastard|asshole|arsehole|" +
        "dickhead|cocksuck|motherf|whore|slut|pussy|penis|vagina|porn|nigg|n1gg|faggot|retard|pedophil|paedo|" +
        "rapist|nazi|hitler|kkk|blowjob|handjob|jizz|dildo|orgasm|masturbat|bukkake|creampie|deepthroat|" +
        "hentai|milf|xxx|incest|bestiality|boob|piss|wetback|jackoff|jerkoff|buttplug|" +
        "malaka|gamoto|gamies|gamimen|poutan|putan|pousti|arxidi|archidi|kariol|" +
        "israel|jew"
    static let whole =
        "ass|arse|anal|anus|cock|dick|prick|knob|fag|rape|sex|sexy|cum|tit|titty|titties|nude|homo|dyke|" +
        "twat|shag|boner|pedo|spic|chink|kike|coon|gook|paki|tranny|beaner|spastic|spaz|crap|damn|" +
        "piss|tosser|slag|hoe|skank|mouni|skata|kavla|gamw"

    /// What was typed, without spaces around it or a leading @; capitals kept.
    static func clean(_ input: String) -> String {
        let t = input.trimmingCharacters(in: .whitespacesAndNewlines)
        return t.hasPrefix("@") ? String(t.dropFirst()) : t
    }

    /// The lookup key ("@Mike_1 " -> "mike_1"), or nil if it isn't that shape.
    static func key(_ input: String) -> String? {
        let k = clean(input).lowercased()
        return matches(k, "^[a-z0-9_]{3,\(maxLength)}$") ? k : nil
    }

    /// May the key be claimed? Sees through digits used as letters and underscores between letters.
    static func allowed(_ key: String) -> Bool {
        var leet = key
        for (d, l) in [("0", "o"), ("1", "i"), ("3", "e"), ("4", "a"), ("5", "s"), ("7", "t"), ("8", "b")] {
            leet = leet.replacingOccurrences(of: d, with: l)
        }
        let flat = strip(key), leetFlat = strip(leet)
        let words = "_\(digitsToUnderscore(key))_\(digitsToUnderscore(leet))_\(flat)_\(leetFlat)_"
            .replacingOccurrences(of: "jewel", with: "")
        return !matches(flat, "^(\(system))$") && !matches(leetFlat, "^(\(system))$")
            && !matches(words, "(\(anywhere))") && !matches(words, "_(\(whole))s?_")
    }

    private static func strip(_ s: String) -> String {
        s.replacingOccurrences(of: "[_0-9]", with: "", options: .regularExpression)
    }
    private static func digitsToUnderscore(_ s: String) -> String {
        s.replacingOccurrences(of: "[0-9]+", with: "_", options: .regularExpression)
    }
    private static func matches(_ s: String, _ pattern: String) -> Bool {
        s.range(of: pattern, options: .regularExpression) != nil
    }
}

/// The badge of honour: walking and running totals only, no routes, places or dates.
struct BadgeStats: Equatable {
    var km: Int
    var activities: Int
    var achievements: Int

    var map: [String: Int] { ["km": km, "activities": activities, "achievements": achievements] }

    /// Reads what the server holds; anything missing or of the wrong type is no badge.
    static func from(_ value: Any?) -> BadgeStats? {
        guard let m = value as? [String: Any] else { return nil }
        func n(_ k: String) -> Int? {
            guard let v = (m[k] as? NSNumber)?.intValue, (0...1_000_000).contains(v) else { return nil }
            return v
        }
        guard let km = n("km"), let a = n("activities"), let ach = n("achievements") else { return nil }
        return BadgeStats(km: km, activities: a, achievements: ach)
    }

    /// From my saved activities. Hand-drawn routes and anything with cycling are left out.
    static func from(routes: [SavedRoute]) -> BadgeStats {
        let onFoot = routes.filter { r in
            let types = (r.activityTypes?.isEmpty == false ? r.activityTypes! : [r.activityType])
            return r.manual != true && types.allSatisfy { $0 == 0 || $0 == 1 }
        }
        var km = 0.0
        for r in onFoot { km += r.distanceKm }
        return BadgeStats(km: Int(km), activities: onFoot.count,
                          achievements: Medals.evaluate(onFoot).filter { $0.earned != nil }.count)
    }
}

/// What a username search shows about a public user.
struct PublicProfile: Equatable {
    var appId: String
    var username: String
    var jpeg: String?
    var stats: BadgeStats?
}

/// The small picture buddies see (ProfilePhoto.kt): a 128 px centred square, JPEG 75 %,
/// base64. Re-encoding drops all photo metadata (location, camera) before it leaves the phone.
enum PhotoThumbnail {
    static let sidePx: CGFloat = 128

    static func make(_ image: UIImage) -> String? {
        let side = min(image.size.width, image.size.height)
        guard side > 0 else { return nil }
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        let out = UIGraphicsImageRenderer(size: CGSize(width: sidePx, height: sidePx), format: format).image { _ in
            let scale = sidePx / side
            let w = image.size.width * scale, h = image.size.height * scale
            image.draw(in: CGRect(x: (sidePx - w) / 2, y: (sidePx - h) / 2, width: w, height: h))
        }
        guard let data = out.jpegData(compressionQuality: 0.75) else { return nil }
        let b64 = data.base64EncodedString()
        return b64.count <= 40_000 ? b64 : nil   // the rules' limit
    }

    /// A buddy's thumbnail, or nil if it isn't a usable small image.
    static func decode(_ base64: String) -> UIImage? {
        // A small file can still declare a huge image, so check its size before decoding it.
        guard let data = Data(base64Encoded: base64),
              let src = CGImageSourceCreateWithData(data as CFData, nil),
              let props = CGImageSourceCopyPropertiesAtIndex(src, 0, nil) as? [CFString: Any],
              let w = props[kCGImagePropertyPixelWidth] as? Int, let h = props[kCGImagePropertyPixelHeight] as? Int,
              (1...512).contains(w), (1...512).contains(h),
              let cg = CGImageSourceCreateImageAtIndex(src, 0, nil) else { return nil }
        return UIImage(cgImage: cg)
    }
}
