import SwiftUI

/// The Medals tab, as Android's AchievementsScreen: a motivation line and overall progress,
/// the earned medals in a strip, category filter, sort (Default / Almost Done / Earned /
/// Outstanding, tap again to reverse), level dots on each tile, and a levels sheet.
struct MedalsView: View {
    let s: AppStrings
    @EnvironmentObject private var store: RouteStore
    @State private var picked: MedalProgress?
    @EnvironmentObject private var medalWatch: MedalWatch
    @State private var category: MedalCategory?
    @State private var sort = 0              // 0 default, 1 almost done, 2 earned, 3 outstanding
    @State private var ascending = false
    @State private var motivation = Int.random(in: 0..<4)

    var body: some View {
        let all = Medals.evaluate(store.routes)
        let earned = all.filter { $0.earned != nil }
        let pct = all.isEmpty ? 0 : Double(earned.count) / Double(all.count)
        let shown = category.map { c in all.filter { $0.medal.category == c } } ?? all
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 6) {
                    Text(s.motivations[motivation % s.motivations.count]).font(.subheadline)
                    HStack {
                        ProgressView(value: pct)
                        Text("\(earned.count) / \(all.count)").font(.subheadline.weight(.semibold))
                    }
                    Text(s.percentComplete(Int(pct * 100))).font(.caption).foregroundStyle(.secondary)
                }
                .padding(.horizontal).padding(.top, 4)

                if !earned.isEmpty {
                    VStack(alignment: .leading, spacing: 8) {
                        Text(s.completedMedals(earned.count)).font(.footnote.weight(.semibold))
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 12) {
                                ForEach(earned) { p in
                                    Button { picked = p } label: {
                                        VStack(spacing: 4) {
                                            Text(p.medal.icon).font(.title3)
                                                .frame(width: 44, height: 44)
                                                .background(tierColor(p.medal.tier).gradient, in: Circle())
                                            Text(p.medal.title(s.lang)).font(.system(size: 9)).lineLimit(2)
                                                .multilineTextAlignment(.center).foregroundStyle(.secondary)
                                        }
                                        .frame(width: 60)
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                    }
                    .padding(.horizontal).padding(.top, 12)
                }

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        chip(s.catAll, selected: category == nil) { category = nil }
                        ForEach(MedalCategory.allCases, id: \.self) { c in
                            chip(s.category(c), selected: category == c) { category = c }
                        }
                    }
                    .padding(.horizontal)
                }
                .padding(.top, 12)

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        Text(s.sortLabel).font(.caption).foregroundStyle(.secondary)
                        ForEach(Array([s.sortDefault, s.sortAlmostDone, s.sortEarned, s.sortOutstanding].enumerated()), id: \.offset) { i, label in
                            let arrow = sort == i && i != 0 ? (ascending ? " ↑" : " ↓") : ""
                            chip(label + arrow, selected: sort == i, small: true) {
                                if sort == i && i != 0 { ascending.toggle() } else { sort = i; ascending = false }
                            }
                        }
                    }
                    .padding(.horizontal)
                }
                .padding(.top, 6)

                ForEach(Array(groups(shown).enumerated()), id: \.offset) { _, g in
                    VStack(alignment: .leading, spacing: 8) {
                        Text(g.header).font(.headline).padding(.horizontal)
                        if g.items.isEmpty {
                            Text(s.achNoneInCategory).font(.subheadline).foregroundStyle(.secondary)
                                .frame(maxWidth: .infinity).padding(.vertical, 24)
                        }
                        LazyVGrid(columns: [GridItem(.adaptive(minimum: 100), spacing: 12)], spacing: 12) {
                            ForEach(g.items) { p in
                                Button { picked = p } label: { MedalTile(s: s, p: p, all: all) }.buttonStyle(.plain)
                            }
                        }
                        .padding(.horizontal)
                    }
                    .padding(.top, 12)
                }
                Text(s.hillsNote).font(.footnote).foregroundStyle(.secondary).padding()
            }
            .navigationTitle(s.tabMedals)
            .sheet(item: $picked) { p in
                MedalDetail(s: s, p: p, all: all).presentationDetents([.medium, .large])
            }
            // A tapped "Achievement unlocked" alert opens that medal.
            .onChange(of: medalWatch.openMedalId, initial: true) { _, id in
                guard let id, let p = all.first(where: { $0.id == id }) else { return }
                medalWatch.openMedalId = nil
                picked = p
            }
        }
    }

    /// Default shows Earned then Outstanding; the other sorts show one group only
    /// (Android: the slicers filter as well as order).
    private func groups(_ list: [MedalProgress]) -> [(header: String, items: [MedalProgress])] {
        let done = list.filter { $0.earned != nil }
        let open = list.filter { $0.earned == nil }
        var items: [MedalProgress]
        switch sort {
        case 0:
            return [(s.achEarnedHeader, done), (s.achOutstandingHeader, open)].filter { !$0.1.isEmpty }
                .map { (header: $0.0, items: $0.1) }
        case 1: items = open.filter { $0.progress > 0 }.sorted { $0.progress > $1.progress }
        case 2: items = done.sorted { ($0.earned!, $0.progress) > ($1.earned!, $1.progress) }
        default: items = open.sorted { $0.progress < $1.progress }
        }
        if ascending { items.reverse() }
        return [(header: sort == 2 ? s.achEarnedHeader : s.achOutstandingHeader, items: items)]
    }

    private func chip(_ text: String, selected: Bool, small: Bool = false, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(text).font(small ? .caption : .subheadline)
                .fontWeight(selected ? .bold : .regular)
                .padding(.horizontal, small ? 10 : 12).padding(.vertical, small ? 4 : 6)
                .background(selected ? Color.accentColor.opacity(0.18) : Color.secondary.opacity(0.08), in: Capsule())
        }
        .buttonStyle(.plain)
    }
}
func tierColor(_ t: MedalTier) -> Color {
    switch t {
    case .bronze: Color(red: 0.80, green: 0.50, blue: 0.20)
    case .silver: Color(white: 0.65)
    case .gold: Color(red: 0.95, green: 0.75, blue: 0.10)
    case .special: .purple
    }
}

struct MedalTile: View {
    let s: AppStrings
    let p: MedalProgress
    /// Everything evaluated, for the level dots; nil = no dots.
    var all: [MedalProgress]? = nil

    var body: some View {
        let done = p.earned != nil
        VStack(spacing: 6) {
            ZStack {
                Circle().stroke(Color.secondary.opacity(0.2), lineWidth: 5)
                Circle().trim(from: 0, to: p.progress)
                    .stroke(tierColor(p.medal.tier), style: StrokeStyle(lineWidth: 5, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                Text(p.medal.icon).font(.system(size: 30))
                    .grayscale(done ? 0 : 1).opacity(done ? 1 : 0.45)
            }
            .frame(width: 64, height: 64)
            Text(p.medal.title(s.lang)).font(.caption).multilineTextAlignment(.center).lineLimit(2)
                .foregroundStyle(done ? .primary : .secondary)
            if let all { LevelDots(s: s, medal: p.medal, all: all) }
        }
        .frame(maxWidth: .infinity, minHeight: 110)
    }
}

/// One dot per level: filled when earned, larger with a dark ring for this medal
/// (Android LevelDots). Nothing for one-offs.
struct LevelDots: View {
    let s: AppStrings
    let medal: Medal
    let all: [MedalProgress]

    var body: some View {
        let ladder = Medals.ladder(medal)
        if !ladder.isEmpty {
            let earned = Set(all.filter { $0.earned != nil }.map(\.id))
            HStack(spacing: 5) {
                ForEach(ladder) { level in
                    let own = level.id == medal.id
                    Circle().fill(earned.contains(level.id) ? tierColor(level.tier) : .white)
                        .overlay(Circle().stroke(own ? Color(white: 0.16) : tierColor(level.tier), lineWidth: own ? 2 : 1.5))
                        .frame(width: own ? 11 : 8, height: own ? 11 : 8)
                }
            }
            .padding(.horizontal, 6).padding(.vertical, 2)
            .background(.white, in: Capsule())
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(s.levelsEarned(ladder.filter { earned.contains($0.id) }.count, ladder.count))
        }
    }
}

/// A medal's levels, how far along the next one is, and what counts (Android
/// AchievementDetailDialog).
struct MedalDetail: View {
    let s: AppStrings
    let p: MedalProgress
    let all: [MedalProgress]

    var body: some View {
        let ladder = Medals.ladder(p.medal)
        let byId = Dictionary(all.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })
        let levels = ladder.isEmpty ? [p] : ladder.compactMap { byId[$0.id] }
        let next = ladder.isEmpty ? nil : levels.first { $0.earned == nil }
        ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                Text("\(p.medal.icon)  \(p.medal.title(s.lang))").font(.title3.bold()).padding(.top, 20)
                ForEach(levels) { level in
                    let m = level.medal
                    let done = level.earned != nil
                    HStack(spacing: 10) {
                        Text(done ? "✓" : "🔒").font(.headline).foregroundStyle(.white)
                            .frame(width: 38, height: 38)
                            .background(done ? tierColor(m.tier) : .clear, in: Circle())
                            .overlay(Circle().stroke(tierColor(m.tier), lineWidth: 2))
                        VStack(alignment: .leading, spacing: 2) {
                            Text("\(s.tierLabel(m.tier)) · \(m.title(s.lang))").font(.subheadline.bold())
                            Text(m.desc(s.lang)).font(.caption).foregroundStyle(.secondary)
                            Text(level.earned.map { s.earnedOn($0) } ?? s.levelNotYet).font(.caption2)
                                .foregroundStyle(done ? .green : .secondary)
                        }
                        Spacer(minLength: 0)
                    }
                    .padding(8)
                    .background(m.id == p.medal.id ? Color.accentColor.opacity(0.12) : .clear, in: RoundedRectangle(cornerRadius: 12))
                }
                if let next {
                    let m = next.medal
                    let soFar = m.requirement * min(max(next.progress, 0), 1)
                    // Totals build up, so say what is left; the others are a best to beat.
                    Text(m.unit.hasSuffix("total")
                         ? s.levelToGo(amount(m, m.requirement - soFar), m.title(s.lang))
                         : s.levelBestSoFar(amount(m, soFar), amount(m, m.requirement), m.title(s.lang)))
                        .font(.subheadline.weight(.semibold))
                    ProgressView(value: min(max(next.progress, 0), 1)).tint(tierColor(m.tier))
                } else if !ladder.isEmpty {
                    Text(s.levelAllEarned).font(.subheadline.weight(.semibold)).foregroundStyle(.green)
                }
                Text(s.levelWhatCounts).font(.footnote.bold()).padding(.top, 6)
                Text(s.levelRule(ladder.isEmpty ? "special" : p.medal.unit)).font(.footnote).foregroundStyle(.secondary)
            }
            .padding(.horizontal, 20).padding(.bottom, 20)
        }
    }

    private func amount(_ m: Medal, _ v: Double) -> String {
        if m.unit.hasPrefix("m_") { return String(format: "%.0f %@", v, s.unitMetres) }
        if m.unit.hasPrefix("km") { return String(format: "%.1f %@", v, s.unitKm) }
        return String(format: "%.0f %@", v, s.unitDays)
    }
}
/// Shown after finishing an activity that earned medals.
struct NewMedalsSheet: View {
    let s: AppStrings
    let medals: [MedalProgress]
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(spacing: 16) {
            Text("🎉 \(s.newMedal)").font(.title2.bold()).padding(.top, 24)
            ScrollView {
                ForEach(medals) { p in
                    HStack(spacing: 14) {
                        Text(p.medal.icon).font(.system(size: 40))
                        VStack(alignment: .leading) {
                            Text(p.medal.title(s.lang)).font(.headline)
                            Text(p.medal.desc(s.lang)).font(.subheadline).foregroundStyle(.secondary)
                        }
                        Spacer()
                    }
                    .padding(.horizontal, 24).padding(.vertical, 6)
                }
            }
            Button(s.done) { dismiss() }.buttonStyle(.borderedProminent).padding(.bottom)
        }
    }
}
