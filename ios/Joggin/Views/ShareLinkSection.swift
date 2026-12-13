import SwiftUI

/// "Share my location": a one-way live web link for someone without the app.
struct ShareLinkSection: View {
    let s: AppStrings
    @EnvironmentObject private var buddy: BuddyService
    @State private var label = ""
    @State private var warn = false
    @State private var busy = false
    @State private var message: String?

    var body: some View {
        Section(s.shareLiveTitle) {
            if let share = buddy.activeShare {
                TimelineView(.periodic(from: .now, by: 30)) { ctx in
                    Text(s.shareLiveRemaining(Self.minutes(LiveWebLink.remaining(until: share.expires, now: ctx.date))))
                        .font(.subheadline.bold())
                }
                if let l = share.label { Text(l).foregroundStyle(.secondary) }
                Button(share.url) {
                    UIPasteboard.general.string = share.url
                    message = s.shareLinkCopied
                }
                .font(.footnote.monospaced())
                ShareLink(item: s.shareLiveShareBody(share.url), subject: Text(s.shareLiveShareSubject)) {
                    Label(s.shareLiveSharePill, systemImage: "square.and.arrow.up")
                }
                Button("📍 \(s.shareLinkPing)") {
                    Task { message = await buddy.pingShareLink() ? s.shareLinkPingSent : s.shareLinkPingFailed }
                }
                Button(s.shareLiveStop, role: .destructive) {
                    Task { message = await buddy.stopShareLink() ? s.shareLinkStopped : s.shareLinkStopFailed }
                }
            } else {
                TextField(s.shareLiveLabelHint, text: $label)
                Button("🔗 \(s.shareLiveCreate)") { warn = true }
                    .disabled(busy)
            }
            if let message { Text(message).font(.footnote).foregroundStyle(.secondary) }
        }
        .alert(s.shareWarnTitle, isPresented: $warn) {
            Button(s.shareLiveCreate) {
                busy = true
                Task {
                    let ok = await buddy.createShareLink(label: label)
                    busy = false
                    message = ok ? nil : s.shareLinkCreateFailed
                    if ok { label = "" }
                }
            }
            Button(s.cancel, role: .cancel) {}
        } message: { Text(s.shareWarnBody) }
    }

    /// "47 min" or "1 h 0 min".
    static func minutes(_ sec: TimeInterval) -> String {
        let m = Int(sec / 60)
        return m >= 60 ? "\(m / 60) h \(m % 60) min" : "\(m) min"
    }
}
