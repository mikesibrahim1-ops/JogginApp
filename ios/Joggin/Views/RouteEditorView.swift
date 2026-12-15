import MapKit
import SwiftUI

/// Draw a route by hand (RouteEditorScreen on Android). Tap the map to start and to add
/// points, drag a point to move it, tap the green start to close a loop. Once finished,
/// tapping the line puts a new point in it. Saved as manual, with a rough time.
struct RouteEditorView: View {
    static let ink = Color(red: 0x6A / 255, green: 0x1B / 255, blue: 0x9A / 255)
    private static let touch: CGFloat = 24
    private static let space = "routeEditorMap"

    let s: AppStrings
    let existing: SavedRoute?
    let onSave: (SavedRoute) -> Void

    @EnvironmentObject private var tracker: RunTracker
    @EnvironmentObject private var store: RouteStore
    @Environment(\.dismiss) private var dismiss

    @State private var draft: RouteDraft
    @State private var undo: [RouteDraft] = []
    @State private var selected: Int?
    @State private var dragging = false
    @State private var activity: Int
    @State private var start: Date
    @State private var hours: String
    @State private var minutes: String
    @State private var changed = false
    @State private var askDiscard = false
    @State private var camera: MapCameraPosition = .automatic

    init(s: AppStrings, existing: SavedRoute?, onSave: @escaping (SavedRoute) -> Void) {
        self.s = s
        self.existing = existing
        self.onSave = onSave
        _draft = State(initialValue: existing.map(RouteDraft.init(of:)) ?? RouteDraft())
        _activity = State(initialValue: existing?.activityType ?? 0)
        _start = State(initialValue: existing?.date ?? Date())
        let mins = existing.map { Int($0.durationSec / 60) }
        _hours = State(initialValue: mins.map { String($0 / 60) } ?? "")
        _minutes = State(initialValue: mins.map { String($0 % 60) } ?? "")
    }

    private var totalMin: Int { (Int(hours) ?? 0) * 60 + (Int(minutes) ?? 0) }
    private var canSave: Bool { draft.finished && draft.points.count >= 2 && (1...ManualRoute.maxMinutes).contains(totalMin) }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                map
                panel
            }
            .navigationTitle(existing == nil ? s.manualAddTitle : s.manualEditTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(s.cancel) { if changed { askDiscard = true } else { dismiss() } }
                }
            }
            .interactiveDismissDisabled(changed)
            .confirmationDialog(s.manualDiscard, isPresented: $askDiscard, titleVisibility: .visible) {
                Button(s.manualDiscardYes, role: .destructive) { dismiss() }
                Button(s.manualKeepEditing, role: .cancel) {}
            }
            .onAppear(perform: placeCamera)
        }
    }

    // MARK: map

    private var map: some View {
        MapReader { proxy in
            Map(position: $camera, interactionModes: dragging ? [] : [.pan, .zoom]) {
                if draft.line.count >= 2 {
                    MapPolyline(coordinates: draft.line.map(RouteMapView.coord))
                        .stroke(Self.ink, style: StrokeStyle(lineWidth: 4, lineCap: .round, lineJoin: .round, dash: [10, 7]))
                }
                ForEach(Array(draft.points.enumerated()), id: \.offset) { i, p in
                    Annotation("", coordinate: RouteMapView.coord(p), anchor: .center) {
                        dot(i)
                            .onTapGesture { tapPoint(i) }
                            .gesture(DragGesture(minimumDistance: 3, coordinateSpace: .named(Self.space))
                                .onChanged { v in
                                    if !dragging { undo.append(draft); dragging = true; selected = nil }
                                    if let c = proxy.convert(v.location, from: .named(Self.space)) {
                                        draft = draft.move(i, c.latitude, c.longitude)
                                        changed = true
                                    }
                                }
                                .onEnded { _ in
                                    dragging = false
                                    // A drag that never moved the point leaves nothing to undo.
                                    if undo.last == draft { undo.removeLast() }
                                })
                    }
                }
            }
            .coordinateSpace(.named(Self.space))
            .onTapGesture(coordinateSpace: .named(Self.space)) { at in tapMap(at, proxy) }
            .overlay(alignment: .top) {
                Text(hint)
                    .font(.footnote).foregroundStyle(.white).multilineTextAlignment(.center)
                    .padding(.horizontal, 12).padding(.vertical, 8)
                    .background(.black.opacity(0.85), in: RoundedRectangle(cornerRadius: 10))
                    .padding(8)
            }
            .overlay(alignment: .bottomTrailing) {
                Text(String(format: "≈ %.2f km", RunMath.distanceKm(draft.line)))
                    .font(.subheadline.bold()).foregroundStyle(.white)
                    .padding(.horizontal, 12).padding(.vertical, 6)
                    .background(Self.ink.opacity(0.85), in: RoundedRectangle(cornerRadius: 10))
                    .padding(8)
            }
        }
    }

    private var hint: String {
        if draft.points.isEmpty { return s.manualHintStart }
        if selected != nil { return s.manualHintSelected }
        return draft.finished ? s.manualHintFinished : s.manualHintDraw
    }

    private func dot(_ i: Int) -> some View {
        let last = draft.points.count - 1
        let big = i == 0 || i == last
        let fill: Color = i == selected ? .orange
            : i == 0 ? Color(red: 0x2E / 255, green: 0x7D / 255, blue: 0x32 / 255)
            : i == last ? Color(red: 0xC6 / 255, green: 0x28 / 255, blue: 0x28 / 255)
            : Self.ink
        return Circle().fill(fill)
            .overlay(Circle().stroke(.white, lineWidth: 3))
            .frame(width: big ? 18 : 12, height: big ? 18 : 12)
            .frame(width: 44, height: 44)          // a finger-sized target
            .contentShape(Circle())
            .accessibilityLabel(i == 0 ? "Start" : i == last ? "Finish" : "\(i + 1)")
    }

    private func change(_ next: RouteDraft) {
        guard next != draft else { return }
        undo.append(draft)
        draft = next
        changed = true
    }

    private func tapPoint(_ i: Int) {
        if i == 0 && !draft.finished && draft.points.count >= 3 {
            change(draft.close()); selected = nil
        } else {
            selected = selected == i ? nil : i
        }
    }

    private func tapMap(_ at: CGPoint, _ proxy: MapProxy) {
        guard let c = proxy.convert(at, from: .named(Self.space)) else { return }
        let screen = draft.points.map { proxy.convert(RouteMapView.coord($0), to: .named(Self.space)) ?? CGPoint(x: -1e6, y: -1e6) }
        switch ManualRoute.hitTest(screen, closed: draft.closed, at: at, radius: Self.touch) {
        case .point(let i):
            tapPoint(i)
        case .line(let insertAt) where draft.finished && selected == nil:
            change(draft.insert(insertAt, c.latitude, c.longitude))
        default:
            if selected != nil { selected = nil }
            else if !draft.finished { change(draft.add(c.latitude, c.longitude)) }
        }
    }

    /// Frames an existing route, or opens on the phone's last position (GPS is not switched
    /// on for this), else the first saved point, else London.
    private func placeCamera() {
        if draft.points.count >= 2 { camera = .automatic; return }
        let centre = draft.points.first.map(RouteMapView.coord)
            ?? tracker.lastLocation?.coordinate
            ?? store.routes.lazy.flatMap(\.points).first { !$0.lat.isNaN && ($0.lat != 0 || $0.lon != 0) }.map(RouteMapView.coord)
            ?? CLLocationCoordinate2D(latitude: 51.5074, longitude: -0.1278)
        camera = .region(MKCoordinateRegion(center: centre, latitudinalMeters: 600, longitudinalMeters: 600))
    }

    // MARK: panel

    private var panel: some View {
        VStack(spacing: 10) {
            ScrollView {
                VStack(spacing: 10) {
                    HStack(spacing: 8) {
                        Button("↶ \(s.manualUndo)") {
                            draft = undo.removeLast(); selected = nil; changed = true
                        }
                        .disabled(undo.isEmpty)
                        .buttonStyle(.bordered).frame(maxWidth: .infinity)
                        if let picked = selected {
                            Button("🗑 \(s.manualDeletePoint)") { change(draft.delete(picked)); selected = nil }
                                .buttonStyle(.bordered).frame(maxWidth: .infinity)
                        } else if draft.finished {
                            Button("＋ \(s.manualAddMore)") { change(draft.resume()) }
                                .buttonStyle(.bordered).frame(maxWidth: .infinity)
                        } else {
                            Button("✓ \(s.manualFinish)") { change(draft.finish()) }
                                .disabled(draft.points.count < 2)
                                .buttonStyle(.borderedProminent).tint(.green).frame(maxWidth: .infinity)
                        }
                    }
                    if draft.finished { details }
                }
            }
            .frame(maxHeight: draft.finished ? 300 : 60)
            if draft.finished {
                Button {
                    // An edit keeps its id, so the open activity page updates in place (Android
                    // gives a new id to refresh cached map pictures; the iPhone app has none).
                    let id = existing?.id ?? String(Int64(Date().timeIntervalSince1970 * 1000))
                    if let r = ManualRoute.build(id: id, draft: draft, activityType: activity,
                                                 startMs: Int64(start.timeIntervalSince1970 * 1000),
                                                 durationMin: totalMin, title: existing?.title) {
                        onSave(r)
                        dismiss()
                    }
                } label: {
                    Text(s.save).font(.headline).frame(maxWidth: .infinity).padding(.vertical, 8)
                }
                .buttonStyle(.borderedProminent).tint(.green)
                .disabled(!canSave)
            }
        }
        .padding(12)
    }

    private var details: some View {
        VStack(alignment: .leading, spacing: 10) {
            Picker(s.activity, selection: $activity) {
                ForEach(ActivityMode.allCases) { Text("\($0.emoji) \(s.modeLabel($0))").tag($0.rawValue) }
            }
            .pickerStyle(.segmented)
            .onChange(of: activity) { changed = true }
            // Times in the future are not allowed.
            DatePicker("📅 \(s.manualWhen)", selection: $start, in: ...Date())
                .onChange(of: start) { changed = true }
            HStack(spacing: 8) {
                Text("⏱ \(s.manualRoughTime)")
                Spacer()
                numberField($hours, s.manualHours)
                numberField($minutes, s.manualMinutes)
            }
            Text("✍️ \(s.manualNotCounted)").font(.caption).foregroundStyle(.secondary)
        }
    }

    private func numberField(_ value: Binding<String>, _ label: String) -> some View {
        TextField(label, text: Binding(get: { value.wrappedValue }, set: { text in
            if text.count <= 2 && text.allSatisfy { $0.isASCII && $0.isNumber } { value.wrappedValue = text; changed = true }
        }))
        .keyboardType(.numberPad)
        .textFieldStyle(.roundedBorder)
        .frame(width: 72)
    }
}
