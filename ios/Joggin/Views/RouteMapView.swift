import MapKit
import SwiftUI

/// A saved route on a map, as RouteMap on Android: my line (plain, or coloured by height with
/// the ⛰ switch), partners' routes dotted, and the earlier best on the same route dotted purple.
struct RouteMapView: View {
    static let oldRouteColour = Color(red: 0x8E / 255, green: 0x24 / 255, blue: 0xAA / 255)

    let s: AppStrings
    let route: SavedRoute
    var oldPoints: [Point]? = nil
    @State private var byHeight = false

    var body: some View {
        let heights = Heights.colouring(route.points)
        let shown = byHeight && heights != nil
        ZStack(alignment: .bottomLeading) {
            Map(initialPosition: .automatic, interactionModes: [.pan, .zoom]) {
                if let old = oldPoints?.filter({ !$0.lat.isNaN }), old.count >= 2 {
                    MapPolyline(coordinates: old.map(Self.coord))
                        .stroke(Self.oldRouteColour, style: StrokeStyle(lineWidth: 4, lineCap: .round, dash: [2, 8]))
                }
                ForEach(Array(route.partnerRoutes.enumerated()), id: \.offset) { i, p in
                    MapPolyline(coordinates: p.points.map(Self.coord))
                        .stroke(RouteDetailView.partnerColours[i % RouteDetailView.partnerColours.count],
                                style: StrokeStyle(lineWidth: 4, lineCap: .round, dash: [2, 8]))
                }
                if shown, let heights {
                    ForEach(Array(heights.pieces.enumerated()), id: \.offset) { _, piece in
                        MapPolyline(coordinates: piece.coords.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) })
                            .stroke(Self.heightColour(piece.level), style: StrokeStyle(lineWidth: 5, lineCap: .round, lineJoin: .round))
                    }
                } else {
                    ForEach(Array(RunMath.segments(route.points).enumerated()), id: \.offset) { _, seg in
                        // A hand-drawn route is dashed purple, so it never passes for a GPS track.
                        MapPolyline(coordinates: seg.map(Self.coord))
                            .stroke(route.manual == true ? RouteEditorView.ink : .green,
                                    style: StrokeStyle(lineWidth: 5, lineCap: .round, lineJoin: .round,
                                                       dash: route.manual == true ? [10, 7] : []))
                    }
                }
                if let first = route.points.first, let last = route.points.last, route.points.count >= 2 {
                    Annotation("", coordinate: Self.coord(first)) {
                        Circle().fill(.green).frame(width: 14, height: 14).overlay(Circle().stroke(.white, lineWidth: 2))
                    }
                    Annotation("", coordinate: Self.coord(last)) { Text("🏁").font(.title3) }
                }
            }
            if let heights { heightChip(heights).padding(8) }
        }
    }

    private func heightChip(_ h: HeightColouring) -> some View {
        Button { byHeight.toggle() } label: {
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Text("⛰").font(.caption)
                    Text(s.heightColours).font(.caption.weight(.semibold))
                    Capsule().fill(byHeight ? Color(red: 0.4, green: 0.73, blue: 0.42) : .white.opacity(0.35))
                        .frame(width: 26, height: 14)
                        .overlay(alignment: byHeight ? .trailing : .leading) {
                            Circle().fill(.white).frame(width: 10, height: 10).padding(2)
                        }
                }
                if byHeight {
                    HStack(spacing: 6) {
                        Text("\(Heights.relativeToStart(h.lowM, h.startM)) \(s.metres)")
                        Capsule()
                            .fill(LinearGradient(colors: (0..<Heights.levels).map(Self.heightColour), startPoint: .leading, endPoint: .trailing))
                            .frame(width: 60, height: 6)
                        Text("\(Heights.relativeToStart(h.highM, h.startM)) \(s.metres)")
                    }
                    .font(.caption2)
                    Text(s.heightFromStart).font(.caption2)
                }
            }
            .foregroundStyle(.white)
            .padding(.horizontal, 10).padding(.vertical, 6)
            .background(.black.opacity(0.6), in: RoundedRectangle(cornerRadius: 12))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(s.heightColours)
        .accessibilityValue(byHeight ? "on" : "off")
    }

    static func coord(_ p: Point) -> CLLocationCoordinate2D { CLLocationCoordinate2D(latitude: p.lat, longitude: p.lon) }

    static func heightColour(_ level: Int) -> Color {
        let c = Heights.rgb(level)
        return Color(red: c.r, green: c.g, blue: c.b)
    }
}

/// "Same route" banner: green when as fast or faster than the earlier best, orange when slower.
struct RouteBanner: View {
    let s: AppStrings
    let deltaSec: Int64
    /// True during an activity ("ahead of your best"); false afterwards ("New best").
    var live = false

    var body: some View {
        let ahead = deltaSec <= 0
        VStack(spacing: 2) {
            Text("🔁 \(s.sameRoute)").font(.caption2)
            Text("\(ahead ? "▲" : "▼") \(live ? s.liveRouteText(deltaSec) : s.finalRouteText(deltaSec))")
                .font(.subheadline.bold())
        }
        .padding(.horizontal, live ? 16 : 0)
        .foregroundStyle(.white)
        .frame(maxWidth: .infinity)
        .padding(.vertical, 8)
        .background(ahead ? Color(red: 0x2E / 255, green: 0x7D / 255, blue: 0x32 / 255)
                          : Color(red: 0xD8 / 255, green: 0x43 / 255, blue: 0x15 / 255),
                    in: RoundedRectangle(cornerRadius: 14))
    }
}

/// Gold or silver triangle across a map's top-right corner; tap passes on its meaning.
/// Draws nothing for other ranks.
struct CornerMedal: View {
    let s: AppStrings
    let rank: Int?
    let onTap: (String) -> Void

    var body: some View {
        if let rank, rank == 1 || rank == 2 {
            let meaning = rank == 1 ? s.medalGold : s.medalSilver
            Button { onTap(meaning) } label: {
                ZStack(alignment: .topTrailing) {
                    Path { p in
                        p.move(to: .zero); p.addLine(to: CGPoint(x: 64, y: 0))
                        p.addLine(to: CGPoint(x: 64, y: 64)); p.closeSubpath()
                    }
                    .fill(rank == 1 ? Color(red: 1, green: 0.76, blue: 0.03) : Color(red: 0.69, green: 0.75, blue: 0.77))
                    Text(rank == 1 ? "🥇" : "🥈").font(.title2).padding(.top, 3).padding(.trailing, 4)
                }
                .frame(width: 64, height: 64)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(meaning)
        }
    }
}

/// "••• Ana's route" under a map with walk-together dotted lines, one per partner in their colour.
struct BuddyRouteLegend: View {
    let s: AppStrings
    let route: SavedRoute

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            ForEach(Array(route.partnerRoutes.enumerated()), id: \.offset) { i, p in
                HStack(spacing: 6) {
                    Text("•••").font(.footnote.bold())
                        .foregroundStyle(RouteDetailView.partnerColours[i % RouteDetailView.partnerColours.count])
                    Text(s.buddyRouteLegend(p.name.isEmpty ? s.buddyBuddies : p.name))
                        .font(.caption).foregroundStyle(.secondary)
                }
            }
        }
    }
}

/// Which earlier activity was compared with, and Show / Hide for its dotted line.
struct OldRouteLegend: View {
    let s: AppStrings
    let best: SavedRoute
    @Binding var shown: Bool

    var body: some View {
        HStack(spacing: 8) {
            HStack(spacing: 4) {
                ForEach(0..<3, id: \.self) { _ in Circle().fill(RouteMapView.oldRouteColour).frame(width: 6, height: 6) }
            }
            VStack(alignment: .leading, spacing: 1) {
                Text(s.oldRouteTitle).font(.caption).foregroundStyle(.secondary)
                Text("\(best.date.formatted(date: .abbreviated, time: .shortened)) · \(RunMath.clock(best.durationSec))")
                    .font(.footnote.weight(.semibold))
            }
            Spacer()
            Button(shown ? s.oldRouteHide : s.oldRouteShow) { shown.toggle() }
                .buttonStyle(.bordered)
                .font(.caption)
        }
    }
}

/// The route filling the screen; ✕ closes it.
struct FullScreenRouteMap: View {
    let s: AppStrings
    let route: SavedRoute
    let result: RouteResult?
    @AppStorage("show_old_route") private var showOld = true
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        RouteMapView(s: s, route: route, oldPoints: showOld ? result?.best.points : nil)
            .ignoresSafeArea(edges: .bottom)
            .overlay(alignment: .top) {
                HStack(alignment: .top) {
                    if let result {
                        OldRouteLegend(s: s, best: result.best, shown: $showOld)
                            .padding(.horizontal, 12).padding(.vertical, 6)
                            .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 12))
                    }
                    Spacer(minLength: 8)
                    Button { dismiss() } label: {
                        Text("✕").font(.title3).foregroundStyle(.white)
                            .padding(.horizontal, 16).padding(.vertical, 8)
                            .background(.black.opacity(0.6), in: Capsule())
                    }
                    .accessibilityLabel(s.done)
                }
                .padding(12)
            }
    }
}
