import SwiftUI

/// A buddy's page (Android BuddyPage.kt, V1.76): picture, name and status, then Stats
/// (member since, buddies since, done together) and the last five activities done together,
/// each opening its History page. Show/Hide history when they share their route. Sharing, invite, cheer, block, report and remove stay on
/// the buddy card, where iOS already had them.
struct BuddyPageView: View {
    let s: AppStrings
    let buddyId: String
    @EnvironmentObject private var buddy: BuddyService
    @EnvironmentObject private var store: RouteStore

    var body: some View {
        if let v = buddy.activeBuddies.first(where: { $0.id == buddyId }) {
            let runs = RunTogether.runsWith(store.routes, buddyAppId: v.id, buddyName: v.name)
            List {
                Section {
                    VStack(spacing: 8) {
                        avatar(v)
                        Text(v.name).font(.title2.bold())
                        Text(v.isLive() ? s.buddyStatusSharing : s.buddyStatusUnavailable)
                            .font(.caption).foregroundStyle(.secondary)
                    }
                    .frame(maxWidth: .infinity)
                    .listRowBackground(Color.clear)
                }
                // Android: their whole loaded trail on the map, not only today's activity.
                if v.isLive() && v.user.sharesRoute {
                    Section {
                        Button("🧭  \(buddy.showHistory ? s.buddyHistoryHide : s.buddyHistoryShow)") {
                            buddy.showHistory.toggle()
                        }
                    }
                }
                Section(s.buddyPageStats) {
                    LabeledContent(s.buddyStatMemberSince, value: date(v.user.createdAt))
                    LabeledContent(s.buddyStatBuddiesSince, value: date(v.link.createdAt))
                    LabeledContent(s.buddyStatRunsTogether, value: runs.isEmpty ? "—"
                        : "\(s.buddyTogetherCount(runs.count)) · \(String(format: "%.1f", runs.reduce(0) { $0 + RunMath.distanceKm($1.points) })) km")
                }
                Section(s.buddyPageRecentRuns) {
                    if runs.isEmpty { Text(s.buddyPageNoRuns).foregroundStyle(.secondary) }
                    ForEach(runs.prefix(5)) { r in
                        NavigationLink {
                            RouteDetailView(s: s, route: r)
                        } label: {
                            HStack(spacing: 10) {
                                Text(r.mode.emoji).font(.title3)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(r.title ?? r.date.formatted(date: .abbreviated, time: .shortened)).lineLimit(1)
                                    Text("\(String(format: "%.2f", RunMath.distanceKm(r.points))) km · \(RunMath.clock(r.durationSec))")
                                        .font(.caption).foregroundStyle(.secondary)
                                }
                            }
                        }
                    }
                }
            }
            .navigationTitle(v.name)
            .navigationBarTitleDisplayMode(.inline)
        } else {
            Text(s.buddyStatusUnavailable).foregroundStyle(.secondary)
        }
    }

    @ViewBuilder private func avatar(_ v: BuddyView) -> some View {
        if let photo = buddy.photos[v.id] {
            Image(uiImage: photo).resizable().scaledToFill().frame(width: 88, height: 88).clipShape(Circle())
        } else {
            Text(String(v.name.prefix(1)).uppercased()).font(.largeTitle.bold()).foregroundStyle(.white)
                .frame(width: 88, height: 88).background(Color.accentColor, in: Circle())
        }
    }

    private func date(_ d: Date?) -> String {
        d.map { $0.formatted(.dateTime.day().month(.abbreviated).year()) } ?? "—"
    }
}
