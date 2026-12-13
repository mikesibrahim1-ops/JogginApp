import SwiftUI

/// Pick an activity and one buddy (walk together) or up to 4 (multiwalk), then send.
struct WalkInviteSheet: View {
    let s: AppStrings
    @EnvironmentObject private var buddy: BuddyService
    @EnvironmentObject private var walk: WalkTogether
    @Environment(\.dismiss) private var dismiss
    @State var picked: Set<String>
    @State var type: Int

    var body: some View {
        NavigationStack {
            Form {
                Picker("", selection: $type) {
                    ForEach(ActivityMode.allCases) { Text("\($0.emoji) \(s.modeLabel($0))").tag($0.rawValue) }
                }
                .pickerStyle(.segmented)

                Section {
                    if buddy.activeBuddies.isEmpty { Text(s.runNobody).foregroundStyle(.secondary) }
                    ForEach(buddy.activeBuddies) { v in
                        Button {
                            if picked.contains(v.id) { picked.remove(v.id) }
                            else if picked.count < RunTogether.maxInvitees { picked.insert(v.id) }
                        } label: {
                            HStack {
                                Image(systemName: picked.contains(v.id) ? "checkmark.circle.fill" : "circle")
                                    .foregroundStyle(picked.contains(v.id) ? .green : .secondary)
                                Text(v.name).foregroundStyle(.primary)
                            }
                        }
                    }
                } header: {
                    Text(s.runPickTitle(type))
                } footer: {
                    if picked.count >= RunTogether.maxInvitees { Text(s.runMaxPicked(RunTogether.maxInvitees)) }
                }

                if !picked.isEmpty {
                    Section {
                        Text(s.runSendBody(names)).font(.footnote).foregroundStyle(.secondary)
                        Button(picked.count > 1 ? s.runSendTo(picked.count) : s.runSend) {
                            walk.invite(buddy.activeBuddies.filter { picked.contains($0.id) }, type: type)
                            dismiss()
                        }
                        .bold()
                    }
                }
            }
            .navigationTitle(s.runInvite(type))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(s.cancel) { dismiss() } } }
        }
    }

    private var names: String {
        buddy.activeBuddies.filter { picked.contains($0.id) }.map(\.name).joined(separator: ", ")
    }
}
