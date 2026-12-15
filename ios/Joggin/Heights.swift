import Foundation

/// The route cut into pieces coloured by height, ported from Android Elevation.kt
/// (heightColouring, V1.78). Pure; tested in HeightsTests.
struct HeightColouring {
    struct Piece { let coords: [(lat: Double, lon: Double)]; let level: Int }
    let pieces: [Piece]
    let lowM: Double
    let highM: Double
    let startM: Double
}

enum Heights {
    /// How many colour steps a height-coloured route uses, low (0) to high (levels - 1).
    static let levels = 10
    private static let gpsSmoothPoints = 5

    /// Heights split at pause breaks and changes of source, with GPS heights smoothed.
    private static func segments(_ points: [Point]) -> [[(p: Point, alt: Double)]] {
        var out: [[(p: Point, alt: Double)]] = []
        var seg: [(p: Point, alt: Double)] = []
        func close() {
            if seg.isEmpty { return }
            out.append(seg[0].p.baro == true ? seg : smooth(seg))
            seg = []
        }
        for p in points {
            if p.lat.isNaN || p.afterPause == true { close() }
            if p.lat.isNaN { continue }
            guard let alt = p.alt else { continue }
            if !seg.isEmpty && (p.baro == true) != (seg[0].p.baro == true) { close() }
            seg.append((p, alt))
        }
        close()
        return out
    }

    /// The window shrinks evenly at the ends so a steady slope isn't flattened there.
    private static func smooth(_ seg: [(p: Point, alt: Double)]) -> [(p: Point, alt: Double)] {
        seg.indices.map { i in
            let r = min(gpsSmoothPoints / 2, i, seg.count - 1 - i)
            var sum = 0.0
            for j in (i - r)...(i + r) { sum += seg[j].alt }
            return (seg[i].p, sum / Double(2 * r + 1))
        }
    }

    /// Nil when there are too few heights. Heights are lined up across a change of source;
    /// nothing joins across a pause. Neighbouring pieces share their end point so the line has no gaps.
    static func colouring(_ points: [Point]) -> HeightColouring? {
        var lines: [[(lat: Double, lon: Double, alt: Double)]] = []
        var offset = 0.0
        var wasBaro: Bool?
        var lastAlt: Double?
        let parts = segments(points)
        for seg in parts {
            let baro = seg[0].p.baro == true
            if let w = wasBaro, baro != w, let l = lastAlt { offset = l - seg[0].alt }
            wasBaro = baro
            let line = seg.map { (lat: $0.p.lat, lon: $0.p.lon, alt: $0.alt + offset) }
            lastAlt = line.last!.alt
            if line.count >= 2 { lines.append(line) }
        }
        guard !lines.isEmpty else { return nil }
        var low = Double.infinity, high = -Double.infinity
        for line in lines { for q in line { low = min(low, q.alt); high = max(high, q.alt) } }
        let span = high - low
        func level(_ alt: Double) -> Int {
            if span < 1 { return levels / 2 }
            return min(max(Int(((alt - low) / span * Double(levels - 1)).rounded()), 0), levels - 1)
        }
        var pieces: [HeightColouring.Piece] = []
        for line in lines {
            var cur = [(lat: line[0].lat, lon: line[0].lon)]
            var curLevel = level((line[0].alt + line[1].alt) / 2)
            for i in 1..<line.count {
                let lv = level((line[i - 1].alt + line[i].alt) / 2)
                if lv != curLevel {
                    if cur.count >= 2 { pieces.append(.init(coords: cur, level: curLevel)) }
                    cur = [(lat: line[i - 1].lat, lon: line[i - 1].lon)]
                    curLevel = lv
                }
                cur.append((lat: line[i].lat, lon: line[i].lon))
            }
            if cur.count >= 2 { pieces.append(.init(coords: cur, level: curLevel)) }
        }
        // The same starting point as the graph: the very first height.
        return HeightColouring(pieces: pieces, lowM: low, highM: high, startM: parts[0][0].alt)
    }

    /// A height as metres above (+) or below (-) the start.
    static func relativeToStart(_ alt: Double, _ start: Double) -> String {
        let v = Int((alt - start).rounded())
        return v > 0 ? "+\(v)" : "\(v)"
    }

    /// Green (lowest) through yellow to red (highest), as RGB 0...1 (heightArgb on Android).
    static func rgb(_ level: Int) -> (r: Double, g: Double, b: Double) {
        let t = Double(level) / Double(max(levels - 1, 1))
        let low = (0x2E, 0x7D, 0x32), mid = (0xFB, 0xC0, 0x2D), high = (0xC6, 0x28, 0x28)
        func mix(_ a: (Int, Int, Int), _ b: (Int, Int, Int), _ f: Double) -> (r: Double, g: Double, b: Double) {
            ((Double(a.0) + (Double(b.0) - Double(a.0)) * f) / 255,
             (Double(a.1) + (Double(b.1) - Double(a.1)) * f) / 255,
             (Double(a.2) + (Double(b.2) - Double(a.2)) * f) / 255)
        }
        return t < 0.5 ? mix(low, mid, t * 2) : mix(mid, high, (t - 0.5) * 2)
    }
}
