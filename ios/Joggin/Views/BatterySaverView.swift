import SwiftUI
import UIKit

/// The app's own "Save battery" switch (Android BatterySaver.kt). Recording is never changed:
/// only the screen during an activity and how often buddies get my live position.
enum BatterySaver {
    static let storageKey = "battery_saver"
    /// Seconds without a touch before an activity's screen dims.
    static let dimAfterSec: TimeInterval = 15
    /// Live position to buddies when on (otherwise BuddyConstants.liveIntervalSec).
    static let buddyIntervalSec: TimeInterval = 30

    static var isOn: Bool { UserDefaults.standard.bool(forKey: storageKey) }
}

/// The chip on the Track map that shows whether saving is on and opens the explanation.
struct BatterySaverChip: View {
    let s: AppStrings
    @AppStorage(BatterySaver.storageKey) private var on = false
    @State private var explaining = false

    var body: some View {
        Button { explaining = true } label: {
            Text("🔋 \(on ? s.saverChipOn : s.saverChip)").font(.caption.weight(.semibold))
                .foregroundStyle(on ? .white : .primary)
                .padding(.horizontal, 12).padding(.vertical, 8)
                .background(on ? Color(hex: 0x3F8B55) : Color(.systemBackground), in: Capsule())
                .overlay(Capsule().stroke(Color(hex: 0x3F8B55), lineWidth: 1))
        }
        .buttonStyle(.plain)
        .alert("🔋 \(s.saverTitle)", isPresented: $explaining) {
            Button(on ? s.saverTurnOff : s.saverTurnOn) { on.toggle() }
            Button(s.saverPhoneSettings) {
                if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
            }
            Button(s.cancel, role: .cancel) {}
        } message: { Text(s.saverExplain) }
    }
}

/// While recording with saving on: after 15 s without a touch, a black screen with only time
/// and distance at low brightness. Any touch brings the map back (Android DimScreen).
struct DimScreen: View {
    let s: AppStrings
    let active: Bool
    let lastTouch: Date
    let time: String
    let distance: String
    @State private var dim = false
    @State private var savedBrightness: CGFloat?

    var body: some View {
        ZStack {
            if active && dim {
                Color.black.ignoresSafeArea()
                VStack(spacing: 12) {
                    Text(time).font(.system(size: 56, weight: .bold)).monospacedDigit()
                    Text(distance).font(.system(size: 32)).monospacedDigit()
                    Text(s.saverTapForMap).font(.footnote).foregroundStyle(Color(white: 0.44)).padding(.top, 28)
                        .multilineTextAlignment(.center)
                }
                .foregroundStyle(Color(white: 0.69))
                .onAppear {
                    savedBrightness = UIScreen.main.brightness
                    UIScreen.main.brightness = 0.05
                }
                .onDisappear(perform: restore)
            }
        }
        .allowsHitTesting(active && dim)
        .onTapGesture { dim = false }
        .task(id: TaskKey(active: active, touch: lastTouch)) {
            dim = false
            guard active else { return }
            try? await Task.sleep(for: .seconds(BatterySaver.dimAfterSec))
            if !Task.isCancelled { withAnimation { dim = true } }
        }
    }

    private func restore() {
        if let b = savedBrightness { UIScreen.main.brightness = b }
        savedBrightness = nil
    }

    private struct TaskKey: Equatable { let active: Bool; let touch: Date }
}
