import PhotosUI
import SwiftUI

/// Picture, username and username search, as sections of the Buddies form.
struct BuddyProfileSections: View {
    let s: AppStrings
    @EnvironmentObject private var buddy: BuddyService
    @EnvironmentObject private var store: RouteStore
    @AppStorage("buddyName") private var name = ""
    @State private var pickedItem: PhotosPickerItem?
    @State private var username: String?
    @State private var isPublic = false
    @State private var loaded = false
    @State private var typed = ""
    @State private var confirmPublic = false
    @State private var usernameMessage: String?
    @State private var search = ""
    @State private var searching = false
    @State private var found: PublicProfile?
    @State private var searchMessage: String?

    var body: some View {
        Group {
            pictureSection
            usernameSection
            findSection
        }
        .task { await load() }
        .onChange(of: pickedItem) { _, item in
            guard let item else { return }
            Task {
                if let data = try? await item.loadTransferable(type: Data.self), let img = UIImage(data: data),
                   let jpeg = PhotoThumbnail.make(img) {
                    _ = await buddy.setMyPhoto(jpeg)
                }
                pickedItem = nil
            }
        }
        .alert(s.usernameConfirmTitle, isPresented: $confirmPublic) {
            Button(s.usernameConfirm) { Task { await goPublic() } }
            Button(s.cancel, role: .cancel) {}
        } message: {
            let n = username ?? Usernames.clean(typed)
            Text(s.usernameConfirmBody(n) + (username == nil ? "\n\n" + s.usernamePermanent(n) : ""))
        }
    }

    private var stats: BadgeStats { BadgeStats.from(routes: store.routes) }

    // MARK: Picture

    private var pictureSection: some View {
        Section {
            HStack(spacing: 14) {
                avatar(buddy.myPhoto.flatMap(PhotoThumbnail.decode), name: name, size: 56)
                VStack(alignment: .leading, spacing: 6) {
                    PhotosPicker(s.buddyPhotoChoose, selection: $pickedItem, matching: .images)
                    if buddy.myPhoto != nil {
                        Button(s.buddyPhotoRemove, role: .destructive) { Task { _ = await buddy.setMyPhoto(nil) } }
                    }
                }
                .buttonStyle(.borderless)
            }
            Toggle(s.buddyPhotoLabel, isOn: Binding(get: { buddy.photoShared },
                                                     set: { on in Task { _ = await buddy.setPhotoShared(on) } }))
        } footer: { Text(s.buddyPhotoExplain) }
    }

    // MARK: Username

    private var usernameSection: some View {
        Section {
            if let username {
                Text("@\(username)").font(.headline)
                Toggle(s.usernamePublicLabel, isOn: Binding(get: { isPublic }, set: { on in
                    if on { confirmPublic = true } else { Task { if await buddy.goPrivate() { isPublic = false } } }
                }))
                if isPublic {
                    Toggle(isOn: Binding(get: { buddy.statsShown },
                                         set: { on in Task { _ = await buddy.setStatsShown(on, stats: stats) } })) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(s.statsBadgeSwitch)
                            // The badge counts walks and runs only (Android V1.78).
                            Text(s.statsBadgeOnFoot).font(.caption).foregroundStyle(.secondary)
                        }
                    }
                }
            } else if loaded {
                TextField(s.usernameHint, text: $typed)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                Button(s.usernameConfirm) {
                    if let key = Usernames.key(typed), Usernames.allowed(key) { confirmPublic = true }
                    else { usernameMessage = s.usernameTaken }
                }
                .disabled(Usernames.key(typed) == nil)
            }
            if let usernameMessage { Text(usernameMessage).font(.footnote).foregroundStyle(.red) }
        } header: { Text(s.usernameTitle) } footer: {
            Text(username == nil ? s.usernameRules : isPublic ? s.usernamePublic : s.usernamePrivate)
        }
    }

    private func load() async {
        if let me = await buddy.myUsername() { username = me.name; isPublic = me.isPublic }
        loaded = true
    }

    private func goPublic() async {
        let wanted = username ?? typed
        switch await buddy.goPublic(wanted, stats: buddy.statsShown ? stats : nil) {
        case .ok: usernameMessage = nil; await load()
        case .taken: usernameMessage = s.usernameTaken
        case .failed: usernameMessage = s.usernameFailed
        }
    }

    // MARK: Find

    private var findSection: some View {
        Section(s.usernameFindTitle) {
            HStack {
                TextField("@username", text: $search)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .onSubmit { Task { await find() } }
                Button(s.usernameSearch) { Task { await find() } }
                    .buttonStyle(.bordered)
                    .disabled(Usernames.key(search) == nil || searching)
            }
            if searching { Text(s.usernameSearching).foregroundStyle(.secondary) }
            if let found { foundCard(found) }
            if let searchMessage { Text(searchMessage).font(.footnote).foregroundStyle(.secondary) }
        }
    }

    private func find() async {
        searching = true; found = nil; searchMessage = nil
        defer { searching = false }
        switch await buddy.findPublic(search) {
        case .success(let p?): found = p
        case .success(nil): searchMessage = s.usernameNotFound
        case .failure(let f): searchMessage = s.buddyFailure(f)
        }
    }

    private func foundCard(_ p: PublicProfile) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 12) {
                avatar(p.jpeg.flatMap(PhotoThumbnail.decode), name: p.username, size: 48)
                Text("@\(p.username)").font(.headline)
                Spacer()
                if p.appId == buddy.myId {
                    Text(s.usernameIsYou).foregroundStyle(.secondary)
                } else if buddy.buddies.contains(where: { $0.id == p.appId }) {
                    Text(s.usernameAlreadyBuddy).foregroundStyle(.secondary)
                } else {
                    Button(s.usernameAddBuddy) {
                        Task {
                            switch await buddy.requestLink(code: p.appId, name: name) {
                            case .success: searchMessage = s.usernameRequestSent; found = nil
                            case .failure(let f): searchMessage = s.buddyFailure(f)
                            }
                        }
                    }
                    .buttonStyle(.borderedProminent)
                }
            }
            if let st = p.stats {
                Text(s.statsBadgeTitle).font(.caption.bold())
                HStack {
                    badge("\(st.km)", s.statsBadgeKm)
                    badge("\(st.activities)", s.statsBadgeActivities)
                    badge("\(st.achievements)", s.statsBadgeAchievements)
                }
            }
        }
    }

    private func badge(_ value: String, _ label: String) -> some View {
        VStack { Text(value).font(.title3.bold()); Text(label).font(.caption2).foregroundStyle(.secondary) }
            .frame(maxWidth: .infinity)
    }
}

/// A buddy's picture, or their initial in a circle.
func avatar(_ image: UIImage?, name: String, size: CGFloat) -> some View {
    Group {
        if let image {
            Image(uiImage: image).resizable().scaledToFill()
        } else {
            Text(String(name.prefix(1)).uppercased())
                .font(.system(size: size * 0.45, weight: .semibold)).foregroundStyle(.white)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(.blue)
        }
    }
    .frame(width: size, height: size)
    .clipShape(Circle())
    .overlay(Circle().stroke(.white, lineWidth: 2))
}
