import Foundation

/// Pure run calculations, ported from the Android app (MainActivity.kt, RunStats.kt,
/// Elevation.kt) so both apps give the same numbers. Tested in RunMathTests.
enum RunMath {
    static let walkRunThresholdKmh: Float = 6.5
    /// Splits faster than this are GPS glitches, not records.
    static let maxPlausibleSplitKmh = 70.0

    static func haversineKm(_ a: Point, _ b: Point) -> Double {
        let r = 6371.0
        let dLat = (b.lat - a.lat) * .pi / 180, dLon = (b.lon - a.lon) * .pi / 180
        let sLat = sin(dLat / 2), sLon = sin(dLon / 2)
        let h = sLat * sLat + cos(a.lat * .pi / 180) * cos(b.lat * .pi / 180) * sLon * sLon
        return r * 2 * atan2(sqrt(h), sqrt(1 - h))
    }

    /// Total distance, adding nothing across a pause.
    static func distanceKm(_ path: [Point]) -> Double {
        guard path.count >= 2 else { return 0 }
        var d = 0.0
        for i in 1..<path.count where path[i].afterPause != true {
            d += haversineKm(path[i - 1], path[i])
        }
        return d
    }

    /// Moving time in seconds: the sum of the stretches between pauses.
    static func movingDurationSec(_ points: [Point]) -> Int64 {
        var total: Int64 = 0
        var segStart: Point?
        var last: Point?
        for p in points {
            if p.afterPause == true, let s = segStart, let l = last { total += l.timeMs - s.timeMs; segStart = nil }
            if segStart == nil { segStart = p }
            last = p
        }
        if let s = segStart, let l = last { total += l.timeMs - s.timeMs }
        return total / 1000
    }

    /// The stretches to draw as separate lines, so no line crosses a pause.
    static func segments(_ points: [Point]) -> [[Point]] {
        var out: [[Point]] = []
        var current: [Point] = []
        for p in points {
            if p.afterPause == true { if current.count >= 2 { out.append(current) }; current = [] }
            current.append(p)
        }
        if current.count >= 2 { out.append(current) }
        return out
    }

    /// Fastest time (ms) to cover `targetKm` anywhere in the route, or nil if it is shorter.
    static func fastestSplitMs(_ points: [Point], targetKm: Double) -> Int64? {
        guard points.count >= 2 else { return nil }
        var cum = [0.0]
        for i in 1..<points.count {
            let add = points[i].afterPause == true ? 0 : haversineKm(points[i - 1], points[i])
            cum.append(cum[i - 1] + add)
        }
        guard cum.last! >= targetKm else { return nil }
        var best: Int64?
        var i = 0
        for j in 1..<points.count {
            while i + 1 < j && cum[j] - cum[i + 1] >= targetKm { i += 1 }
            if cum[j] - cum[i] < targetKm { continue }
            let ms = points[j].timeMs - points[i].timeMs
            if ms <= 0 { continue }
            if targetKm / (Double(ms) / 3_600_000) > maxPlausibleSplitKmh { continue }
            if best == nil || ms < best! { best = ms }
        }
        return best
    }

    /// Seconds for each whole kilometre, in order.
    static func kmSplitsSec(_ points: [Point]) -> [Int64] {
        guard points.count >= 2 else { return [] }
        var out: [Int64] = []
        var dist = 0.0, moving: Int64 = 0, lastSplitMs: Int64 = 0
        for i in 1..<points.count {
            guard points[i].afterPause != true else { continue }
            dist += haversineKm(points[i - 1], points[i])
            moving += points[i].timeMs - points[i - 1].timeMs
            while dist >= Double(out.count + 1) {
                out.append((moving - lastSplitMs) / 1000)
                lastSplitMs = moving
            }
        }
        return out
    }

    /// Same estimate as Android: MET x 70 kg x hours.
    static func calories(mode: ActivityMode, avgSpeedMs: Float, durationSec: Int64) -> Float {
        let met: Float
        switch mode {
        case .run: met = avgSpeedMs * 3.6 < 9 ? 8 : 10
        case .cycle: met = 6
        case .walk: met = 3.5
        }
        return met * 70 * Float(durationSec) / 3600
    }

    /// Climb and descent, ignoring changes smaller than the sensor's noise. Nothing counts across a pause.
    static func elevation(_ points: [Point]) -> (gain: Float, loss: Float)? {
        var gain = 0.0, loss = 0.0, measured = false
        for seg in segments(points) {
            let heights = seg.compactMap { p in p.alt.map { (p.baro == true, $0) } }
            guard heights.count >= 2 else { continue }
            measured = true
            let step = heights[0].0 ? 2.0 : 10.0
            var ref = heights[0].1
            for (_, alt) in heights {
                let d = alt - ref
                if d >= step { gain += d; ref = alt } else if d <= -step { loss -= d; ref = alt }
            }
        }
        return measured ? (Float(gain), Float(loss)) : nil
    }

    // MARK: formatting

    static func clock(_ sec: Int64) -> String {
        let h = sec / 3600, m = (sec % 3600) / 60, s = sec % 60
        return h > 0 ? String(format: "%d:%02d:%02d", h, m, s) : String(format: "%02d:%02d", m, s)
    }

    /// Minutes per km as "5:32", or "--" when not moving.
    static func pace(km: Double, sec: Int64) -> String {
        guard km > 0.01, sec > 0 else { return "--" }
        let perKm = Int64((Double(sec) / km).rounded())
        guard perKm < 3600 else { return "--" }
        return String(format: "%d:%02d", perKm / 60, perKm % 60)
    }
}
