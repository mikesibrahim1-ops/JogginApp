import SwiftUI

/// Android's four app themes (ui/theme/Theme.kt). iOS uses the theme's main colour as the
/// app tint and on the Start button; light/dark stays with the Appearance setting.
/// Stored under the same name as Android's prefs ("app_theme", enum name), default Forest.
enum AppTheme: String, CaseIterable, Identifiable {
    case sunrise = "SUNRISE", forest = "FOREST", midnight = "MIDNIGHT", ocean = "OCEAN"

    var id: String { rawValue }
    static let storageKey = "app_theme"

    /// Android shows these names in English in both languages.
    var displayName: String {
        switch self {
        case .sunrise: "Sunrise"
        case .forest: "Forest Trail"
        case .midnight: "Midnight"
        case .ocean: "Ocean Breeze"
        }
    }

    var emoji: String {
        switch self {
        case .sunrise: "🌅"
        case .forest: "🌲"
        case .midnight: "💜"
        case .ocean: "🌊"
        }
    }

    var primary: Color {
        switch self {
        case .sunrise: Color(hex: 0xC24A1E)
        case .forest: Color(hex: 0x2D6A4F)
        case .midnight: Color(hex: 0x6A2FB8)
        case .ocean: Color(hex: 0x0077B6)
        }
    }

    var accent: Color {
        switch self {
        case .sunrise: Color(hex: 0xFFB07A)
        case .forest: Color(hex: 0x95D5B2)
        case .midnight: Color(hex: 0xC9A7F0)
        case .ocean: Color(hex: 0x90E0EF)
        }
    }

    static func load(_ raw: String) -> AppTheme { AppTheme(rawValue: raw) ?? .forest }
}

/// The live route line colours (Android ROUTE_COLORS), index-aligned with their names.
enum RouteColours {
    static let storageKey = "route_colour"
    static let all: [Color] = [Color(hex: 0x66BB6A), Color(hex: 0x2196F3), Color(hex: 0xFF9800),
                               Color(hex: 0xF44336), Color(hex: 0x9C27B0), Color(hex: 0xFFFFFF)]

    static func colour(_ index: Int) -> Color { all.indices.contains(index) ? all[index] : all[0] }

    static func names(_ s: AppStrings) -> [String] {
        [s.colorLightGreen, s.colorBlue, s.colorOrange, s.colorRed, s.colorPurple, s.colorWhite]
    }
}

extension Color {
    init(hex: UInt32) {
        self.init(red: Double((hex >> 16) & 0xFF) / 255, green: Double((hex >> 8) & 0xFF) / 255,
                  blue: Double(hex & 0xFF) / 255)
    }
}
