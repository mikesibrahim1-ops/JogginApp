import SwiftUI

/// The Buddy Link tab: switch on, your code + invite, add by code, invites, buddies.
struct BuddiesView: View {
    let s: AppStrings
    @EnvironmentObject private var buddy: BuddyService
    @EnvironmentObject private var tracker: RunTracker
    @AppStorage("buddyName") private var name = ""
    @State private var showConsent = false
    @State private var codeShown = false
    @State private var codeInput = ""
    @State private var codeMessage: String?
    @State private var removing: BuddyView?

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Toggle("🤝 \(s.buddyLink)", isOn: Binding(
                        get: { buddy.isEnabled && buddy.status != .off },
                        set: { on in
                            if on { showConsent = true } else { buddy.disable() }
                        }))
                    if buddy.status == .connecting { Text(s.buddyConnecting).foregroundStyle(.secondary) }
                    if case .failed(let f) = buddy.status { Text(s.buddyFailure(f)).foregroundStyle(.red) }
                    if buddy.isEnabled && !tracker.canTrack { Text(s.buddyPermissionNeeded).foregroundStyle(.orange) }
                } footer: { Text(s.consentBody) }

                if buddy.status == .on, let id = buddy.myId {
                    Section(s.yourName) {
                        TextField(s.yourName, text: $name)
                            .onSubmit { buddy.updateName(name) }
                    }
                    codeSection(id)
                    addSection
                    if !buddy.incoming.isEmpty { invitesSection }
                    buddiesSection
                }
            }
            .navigationTitle(s.tabBuddies)
            .alert(s.consentTitle, isPresented: $showConsent) {
                Button(s.consentAgree) { buddy.enable(name: name) }
                Button(s.consentDecline, role: .cancel) {}
            } message: { Text(s.consentBody) }
            .confirmationDialog(s.buddyRemoveConfirm, isPresented: Binding(
                get: { removing != nil }, set: { if !$0 { removing = nil } }), titleVisibility: .visible) {
                Button(s.buddyRemove, role: .destructive) { if let v = removing { buddy.remove(v.link) } }
                Button(s.cancel, role: .cancel) {}
            }
        }
    }

    private func codeSection(_ id: String) -> some View {
        Section(s.buddyYourCode) {
            if codeShown {
                Button(BuddyCode.format(id)) {
                    UIPasteboard.general.string = id
                    codeMessage = s.buddyCodeCopied
                }
                .font(.body.monospaced())
                ShareLink(item: s.buddyInviteShareBody(name.isEmpty ? "A friend" : name,
                                                        BuddyInvite.appLink(id), BuddyInvite.httpsLink(id)),
                          subject: Text(s.buddyShareSubject)) {
                    Label(s.buddyCodeShare, systemImage: "square.and.arrow.up")
                }
            } else {
                Button("👁 \(s.buddyShowCode)") { codeShown = true }
            }
        }
    }

    private var addSection: some View {
        Section(s.buddyAddByCode) {
            TextField(s.buddyEnterCodeHint, text: $codeInput)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
            Button("🔗 \(s.buddyConnect)") { addByCode() }
                .disabled(codeInput.isEmpty)
            if let codeMessage { Text(codeMessage).font(.footnote).foregroundStyle(.secondary) }
        }
    }

    private func addByCode() {
        let code = BuddyCode.normalize(codeInput)
        if code == buddy.myId { codeMessage = s.buddySelfInvite; return }
        guard BuddyCode.isValid(code) else { codeMessage = s.buddyCodeInvalid; return }
        codeMessage = s.buddyInviteSent
        Task {
            switch await buddy.requestLink(code: code, name: name) {
            case .success: codeInput = ""; codeMessage = s.buddyInviteSent
            case .failure(let f): codeMessage = s.buddyFailure(f)
            }
        }
    }

    private var invitesSection: some View {
        Section(s.buddyInvites) {
            ForEach(buddy.incoming, id: \.linkId) { link in
                VStack(alignment: .leading, spacing: 8) {
                    Text(s.buddyInviteFrom(link.fromName.isEmpty ? "?" : link.fromName)).bold()
                    HStack {
                        Button(s.buddyAccept) { buddy.accept(link) }.buttonStyle(.borderedProminent)
                        Button(s.buddyDecline, role: .destructive) { buddy.decline(link) }.buttonStyle(.bordered)
                    }
                }
            }
        }
    }

    private var buddiesSection: some View {
        Section(s.buddyBuddies) {
            if buddy.buddies.isEmpty && buddy.outgoing.isEmpty {
                Text(s.buddyNone).foregroundStyle(.secondary)
            }
            ForEach(buddy.buddies) { v in
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Circle().fill(v.isLive() ? .green : .gray).frame(width: 10, height: 10)
                        Text(v.name).bold()
                        Spacer()
                        Text(v.isLive() ? s.buddyStatusSharing : s.buddyStatusUnavailable)
                            .font(.caption).foregroundStyle(.secondary)
                    }
                    Toggle(s.shareSwitchLabel, isOn: Binding(get: { v.iShare }, set: { buddy.setShare(v, on: $0) }))
                    Text(v.bothShare ? s.shareBothOn : v.iShare ? s.shareWaiting(v.name)
                         : v.theyShare ? s.shareTheyAsk(v.name) : s.shareOff)
                        .font(.caption).foregroundStyle(.secondary)
                }
                .swipeActions { Button(s.buddyRemove, role: .destructive) { removing = v } }
            }
            ForEach(buddy.outgoing, id: \.linkId) { link in
                HStack {
                    Text(BuddyCode.format(String(link.b.prefix(8)))).font(.body.monospaced())
                    Spacer()
                    Text(s.buddyStatusPending).font(.caption).foregroundStyle(.secondary)
                }
            }
        }
    }
}
