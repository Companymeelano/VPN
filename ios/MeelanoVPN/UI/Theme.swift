import SwiftUI

/// The M•A palette, mirrored one more time for iOS. **Fourth mirror of the same tokens** -
/// `tools/check-theme.py` parses this file next to `ui/theme/Color.kt`, the XML colours and the
/// design prototype, and fails the build on drift. A token that exists in one mirror and not another
/// is exactly the bug class that check guards (dark worked, light was invisible).
struct Palette {
    let bg: UInt32
    let surface: UInt32
    let surfaceHigh: UInt32
    let well: UInt32
    let line: UInt32
    let hairline: UInt32
    let bezelTop: UInt32
    let bezelBottom: UInt32
    let text: UInt32
    let muted: UInt32
    let faint: UInt32
    let accent: UInt32
    let accentDeep: UInt32
    let accentInk: UInt32
    let info: UInt32
    let warn: UInt32
    let danger: UInt32

    var bgC: Color { Color(hex: bg) }
    var surfaceC: Color { Color(hex: surface) }
    var surfaceHighC: Color { Color(hex: surfaceHigh) }
    var wellC: Color { Color(hex: well) }
    var lineC: Color { Color(hex: line) }
    var hairlineC: Color { Color(hex: hairline) }
    var textC: Color { Color(hex: text) }
    var mutedC: Color { Color(hex: muted) }
    var faintC: Color { Color(hex: faint) }
    var accentC: Color { Color(hex: accent) }
    var accentDeepC: Color { Color(hex: accentDeep) }
    var accentInkC: Color { Color(hex: accentInk) }
    var infoC: Color { Color(hex: info) }
    var warnC: Color { Color(hex: warn) }
    var dangerC: Color { Color(hex: danger) }
}

enum Theme {
    // Values below are the literal mirror of res/values/colors.xml (light) and res/values-night (dark).
    static let light = Palette(
        bg: 0xFFF1F6FC,
        surface: 0xFFFCFEFF,
        surfaceHigh: 0xFFE5EFF8,
        well: 0xFFDCE8F3,
        line: 0xFFCBD9E7,
        hairline: 0x0E182A3B,
        bezelTop: 0xFFFFFFFF,
        bezelBottom: 0xFFC5D5E5,
        text: 0xFF101D2D,
        muted: 0xFF41546A,
        faint: 0xFF667C96,
        accent: 0xFF006B8F,
        accentDeep: 0xFF004E6B,
        accentInk: 0xFFFFFFFF,
        info: 0xFF075B83,
        warn: 0xFF8A5A00,
        danger: 0xFFB3382E
    )

    static let dark = Palette(
        bg: 0xFF070C1A,
        surface: 0xFF0D1729,
        surfaceHigh: 0xFF14243B,
        well: 0xFF050810,
        line: 0xFF223959,
        hairline: 0x0EFFFFFF,
        bezelTop: 0xFF2C4D73,
        bezelBottom: 0xFF0A1526,
        text: 0xFFF1F7FF,
        muted: 0xFFA9C1DC,
        faint: 0xFF718CA9,
        accent: 0xFF27D7FF,
        accentDeep: 0xFF0095BE,
        accentInk: 0xFF001D2A,
        info: 0xFF8BD9F5,
        warn: 0xFFF6B14A,
        danger: 0xFFFF6B7A
    )

    static func palette(dark: Bool) -> Palette { dark ? self.dark : light }
}

extension Color {
    /// AARRGGBB (the Android spelling) -> SwiftUI color.
    init(hex: UInt32) {
        let a = Double((hex >> 24) & 0xFF) / 255
        let r = Double((hex >> 16) & 0xFF) / 255
        let g = Double((hex >> 8) & 0xFF) / 255
        let b = Double(hex & 0xFF) / 255
        self.init(.sRGB, red: r, green: g, blue: b, opacity: a)
    }
}

/// Reads the live palette for the current scheme, exactly like `LocalPalette` on Android.
struct PaletteKey: EnvironmentKey {
    static let defaultValue = Theme.dark
}

extension EnvironmentValues {
    var palette: Palette {
        get { self[PaletteKey.self] }
        set { self[PaletteKey.self] = newValue }
    }
}
