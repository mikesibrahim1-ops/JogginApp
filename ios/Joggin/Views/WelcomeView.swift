import SwiftUI

/// First launch: asks for the user's name (Android name-entry card). It is the same name
/// Buddy Link sends, so it is kept in "buddyName". Can't be skipped, as on Android.
struct WelcomeNameCard: View {
    let s: AppStrings
    let onDone: (String) -> Void
    @State private var input = ""
    @FocusState private var focused: Bool

    var body: some View {
        ZStack {
            Color.black.opacity(0.8).ignoresSafeArea()
            VStack(spacing: 14) {
                Text(s.welcomeTitle).font(.title2.bold()).multilineTextAlignment(.center)
                Text(s.whatsYourName).font(.subheadline).foregroundStyle(.secondary)
                TextField(s.enterYourName, text: $input)
                    .textFieldStyle(.roundedBorder)
                    .textContentType(.givenName)
                    .submitLabel(.go)
                    .focused($focused)
                    .onSubmit(done)
                Button(action: done) {
                    Text(s.letsGo).font(.headline).frame(maxWidth: .infinity).padding(.vertical, 12)
                }
                .buttonStyle(.borderedProminent)
                .disabled(input.trimmingCharacters(in: .whitespaces).isEmpty)
            }
            .padding(24)
            .background(.background, in: RoundedRectangle(cornerRadius: 20))
            .padding(32)
        }
        .onAppear { focused = true }
    }

    private func done() {
        let name = input.trimmingCharacters(in: .whitespacesAndNewlines)
        if !name.isEmpty { onDone(name) }
    }
}

/// "Welcome, Sam 👋" for three seconds after opening the app (Android showWelcome).
struct WelcomePill: View {
    let text: String
    @State private var shown = true

    var body: some View {
        if shown {
            Text(text).font(.subheadline.weight(.semibold)).foregroundStyle(.white)
                .padding(.horizontal, 20).padding(.vertical, 10)
                .background(Color.accentColor, in: Capsule())
                .shadow(radius: 8)
                .padding(.top, 8)
                .transition(.move(edge: .top).combined(with: .opacity))
                .task {
                    try? await Task.sleep(for: .seconds(3))
                    withAnimation { shown = false }
                }
        }
    }
}
