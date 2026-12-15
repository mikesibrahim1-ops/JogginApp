import SwiftUI

struct MedalsView: View {
    let s: AppStrings
    @EnvironmentObject private var store: RouteStore
    @State private var picked: MedalProgress?
    @EnvironmentObject private var medalWatch: MedalWatch

    var body: some View {
        let all = Medals.evaluate(store.routes)
        let earned = all.filter { $0.earned != nil }.count
        NavigationStack {
            ScrollView {
                Text(s.medalsEarned(earned, of: all.count))
                    .font(.subheadline).foregroundStyle(.secondary)
                    .padding(.top, 4)
                ForEach(MedalCategory.allCases, id: \.self) { cat in
                    VStack(alignment: .leading, spacing: 8) {
                        Text(s.category(cat)).font(.headline).padding(.horizontal)
                        LazyVGrid(columns: [GridItem(.adaptive(minimum: 100), spacing: 12)], spacing: 12) {
                            ForEach(all.filter { $0.medal.category == cat }) { p in
                                Button { picked = p } label: { MedalTile(s: s, p: p) }.buttonStyle(.plain)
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
                MedalDetail(s: s, p: p).presentationDetents([.fraction(0.4)])
            }
            // A tapped "Achievement unlocked" alert opens that medal.
            .onChange(of: medalWatch.openMedalId, initial: true) { _, id in
                guard let id, let p = all.first(where: { $0.id == id }) else { return }
                medalWatch.openMedalId = nil
                picked = p
            }
        }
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
        }
        .frame(maxWidth: .infinity, minHeight: 110)
    }
}

struct MedalDetail: View {
    let s: AppStrings
    let p: MedalProgress

    var body: some View {
        VStack(spacing: 12) {
            MedalTile(s: s, p: p).scaleEffect(1.3).padding(.top, 24)
            Text(p.medal.desc(s.lang)).multilineTextAlignment(.center)
            if let d = p.earned {
                Text(s.earnedOn(d)).font(.subheadline).foregroundStyle(tierColor(p.medal.tier))
            } else {
                ProgressView(value: p.progress).tint(tierColor(p.medal.tier)).padding(.horizontal, 40)
                Text("\(Int(p.progress * 100))%").font(.caption).foregroundStyle(.secondary)
            }
            Spacer()
        }
        .padding()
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
