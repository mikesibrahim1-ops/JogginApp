import SwiftUI

/// The Buddy Link tab: switch on, your code + invite, add by code, invites, buddies.
struct BuddiesView: View {
    let s: AppStrings
    @EnvironmentObject private var buddy: BuddyService
    @EnvironmentObject private var tracker: RunTracker
    @EnvironmentObject private var walk: WalkTogether
    @EnvironmentObject private var medalWatch: MedalWatch
    @State private var invitePick: Set<String>?
    @AppStorage("buddyName") private var name = ""
    @State private var showConsent = false
    @State private var showRouteConsent = false
    @State private var codeShown = false
    @State private var codeInput = ""
    @State private var codeMessage: String?
    @State private var removing: BuddyView?
    @State private var blocking: BuddyView?
    @State private var reporting: BuddyView?
    @State private var confirmDelete = false
    @State private var message: String?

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
                    // Android: on needs the consent prompt first; off is immediate.
                    if buddy.status == .on {
                        Toggle(isOn: Binding(
                            get: { buddy.shareRoute },
                            set: { on in
                                if on { showRouteConsent = true }
                                else { Task { if !(await buddy.setShareRoute(false)) { message = s.buddyUnavailable } } }
                            })) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("🧭 \(s.buddyShareModeLabel)")
                                Text(buddy.shareRoute ? s.buddyShareModeRoute : s.buddyShareModePing)
                                    .font(.caption).foregroundStyle(.secondary)
                            }
                        }
                    }
                } footer: { Text(s.consentBody) }

                if buddy.status == .on, let id = buddy.myId {
                    Section(s.yourName) {
                        TextField(s.yourName, text: $name)
                            .onSubmit { buddy.updateName(name) }
                    }
                    BuddyProfileSections(s: s)
                    codeSection(id)
                    addSection
                    if !buddy.invites.isEmpty { invitesSection }
                    buddiesSection
                    ShareLinkSection(s: s)
                    if !buddy.blocked.isEmpty { blockedSection }
                    Section {
                        Button(s.buddyDeleteData, role: .destructive) { confirmDelete = true }
                    }
                }
            }
            .navigationTitle(s.tabBuddies)
            .alert(s.consentTitle, isPresented: $showConsent) {
                Button(s.consentAgree) { buddy.enable(name: name) }
                Button(s.consentDecline, role: .cancel) {}
            } message: { Text(s.consentBody) }
            .alert(s.buddyRouteConsentTitle, isPresented: $showRouteConsent) {
                Button(s.buddyRouteConsentAgree) {
                    Task { if !(await buddy.setShareRoute(true)) { message = s.buddyUnavailable } }
                }
                Button(s.cancel, role: .cancel) {}
            } message: { Text(s.buddyRouteConsentBody) }
            .alert(s.buddyRouteActiveTitle, isPresented: $buddy.routeActiveAlert) {
                Button(s.buddyRouteActiveAck, role: .cancel) {}
            } message: { Text(s.buddyRouteActiveBody) }
            .confirmationDialog(s.buddyRemoveConfirm, isPresented: Binding(
                get: { removing != nil }, set: { if !$0 { removing = nil } }), titleVisibility: .visible) {
                Button(s.buddyRemove, role: .destructive) { if let v = removing { buddy.remove(v.link) } }
                Button(s.cancel, role: .cancel) {}
            }
            .confirmationDialog(s.buddyBlockConfirm, isPresented: Binding(
                get: { blocking != nil }, set: { if !$0 { blocking = nil } }), titleVisibility: .visible) {
                Button(s.buddyBlock, role: .destructive) {
                    if let v = blocking { Task { do { try await buddy.block(v.id, name: v.name) } catch { message = s.buddyUnavailable } } }
                }
                Button(s.cancel, role: .cancel) {}
            }
            .confirmationDialog(reporting.map { s.reportTitle($0.name) } ?? "", isPresented: Binding(
                get: { reporting != nil }, set: { if !$0 { reporting = nil } }), titleVisibility: .visible) {
                ForEach(ReportReason.allCases) { r in
                    Button(s.reportReason(r), role: .destructive) {
                        if let v = reporting { Task { message = await buddy.report(v.id, name: v.name, reason: r) } }
                    }
                }
                Button(s.cancel, role: .cancel) {}
            } message: { Text(s.reportExplain) }
            .confirmationDialog(s.buddyDeleteConfirm, isPresented: $confirmDelete, titleVisibility: .visible) {
                Button(s.buddyDeleteData, role: .destructive) {
                    Task { let ok = await buddy.deleteMyData(); if !ok { message = s.buddyDeleteFailed } }
                }
                Button(s.cancel, role: .cancel) {}
            }
            .sheet(isPresented: Binding(get: { invitePick != nil }, set: { if !$0 { invitePick = nil } })) {
                WalkInviteSheet(s: s, picked: invitePick ?? [], type: tracker.mode.rawValue)
            }
            .alert(message ?? "", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) {
                Button("OK", role: .cancel) {}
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
            ForEach(buddy.invites, id: \.linkId) { link in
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
            if buddy.activeBuddies.isEmpty && buddy.outgoing.isEmpty {
                Text(s.buddyNone).foregroundStyle(.secondary)
            }
            ForEach(buddy.activeBuddies) { v in
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        avatar(buddy.photos[v.id], name: v.name, size: 34)
                            .overlay(alignment: .bottomTrailing) {
                                Circle().fill(v.isLive() ? .green : .gray).frame(width: 10, height: 10)
                            }
                        Text(v.name).bold()
                        Spacer()
                        Text(v.isLive() ? s.buddyStatusSharing : s.buddyStatusUnavailable)
                            .font(.caption).foregroundStyle(.secondary)
                        Menu {
                            if v.isLive() {
                                Button(s.buddyShowOnMap, systemImage: "map") { medalWatch.focusBuddy(v.id) }
                            }
                            if v.bothShare {
                                Button(s.buddyRequestLocation, systemImage: "location") {
                                    message = buddy.requestLocation(v) ? s.buddyLocationAsked : s.buddyLocationAskWait
                                }
                            }
                            Button(s.buddyBlock, systemImage: "hand.raised") { blocking = v }
                            Button(s.reportAction, systemImage: "flag") { reporting = v }
                            Button(s.buddyRemove, systemImage: "person.badge.minus", role: .destructive) { removing = v }
                        } label: { Image(systemName: "ellipsis.circle") }
                    }
                    HStack {
                        Button(s.buddyCheerButton) { message = buddy.sendCheer(to: v, name: name) }
                            .buttonStyle(.bordered)
                        Button("👥 \(s.runInvite(tracker.mode.rawValue))") { openInvite([v.id]) }
                            .buttonStyle(.bordered)
                    }
                    NavigationLink {
                        BuddyPageView(s: s, buddyId: v.id)
                    } label: {
                        Text("📊 \(s.buddyPageStats) · \(s.buddyPageRecentRuns)").font(.subheadline)
                    }
                    .accessibilityLabel(s.buddyOpenPageDesc(v.name))
                    Toggle(s.shareSwitchLabel, isOn: Binding(get: { v.iShare }, set: { buddy.setShare(v, on: $0) }))
                    Text(v.bothShare ? s.shareBothOn : v.iShare ? s.shareWaiting(v.name)
                         : v.theyShare ? s.shareTheyAsk(v.name) : s.shareOff)
                        .font(.caption).foregroundStyle(.secondary)
                }
                .swipeActions { Button(s.buddyRemove, role: .destructive) { removing = v } }
            }
            if buddy.activeBuddies.count > 1 {
                Button("👥 \(s.multiwalkStart)") { openInvite([]) }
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

    /// Opens the invite sheet, or says why an invite can't go now.
    private func openInvite(_ ids: Set<String>) {
        switch ids.first.flatMap({ walk.blockReason($0) }) ?? walk.blockReason("") {
        case .waitingOnThis?, .otherInviteOut?: message = s.runBlockOther
        case .busy?: message = s.runBlockBusy
        case nil: invitePick = ids
        }
    }

    private var blockedSection: some View {
        Section(s.buddyBlocked) {
            ForEach(buddy.blocked.sorted { $0.value < $1.value }, id: \.key) { entry in
                HStack {
                    Text(entry.value.isEmpty ? BuddyCode.format(String(entry.key.prefix(8))) : entry.value)
                    Spacer()
                    Button(s.buddyUnblock) { buddy.unblock(entry.key) }.buttonStyle(.bordered)
                }
            }
        }
    }
}