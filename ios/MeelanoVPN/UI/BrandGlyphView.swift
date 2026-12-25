import SwiftUI

/// Shared visual language for iOS section/action glyphs: machined silver edges, cyan light, and a
/// restrained navy cast shadow. Kept vector-based so it remains sharp in toolbars and large cards.
enum BrandGlyphKind {
    case shield, servers, radar, speed, settings, location, refresh, download, upload, bolt, support
}

struct BrandGlyphView: View {
    let kind: BrandGlyphKind
    var color: Color
    var size: CGFloat = 24
    var label: String? = nil

    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let silver = scheme == .dark ? Color(red: 0.91, green: 0.96, blue: 1) : Color(red: 0.20, green: 0.34, blue: 0.44)
        let shadow = scheme == .dark ? Color(red: 0, green: 0.05, blue: 0.10) : Color(red: 0.31, green: 0.43, blue: 0.51)
        BrandGlyphShape(kind: kind)
            .stroke(shadow.opacity(scheme == .dark ? 0.72 : 0.38), style: StrokeStyle(lineWidth: 7, lineCap: .round, lineJoin: .round))
            .overlay {
                BrandGlyphShape(kind: kind)
                    .stroke(
                        LinearGradient(colors: [silver, color, silver.opacity(0.8)], startPoint: .topLeading, endPoint: .bottomTrailing),
                        style: StrokeStyle(lineWidth: 4, lineCap: .round, lineJoin: .round)
                    )
            }
            .shadow(color: color.opacity(scheme == .dark ? 0.34 : 0.12), radius: size > 30 ? 5 : 2, x: 0, y: 2)
            .frame(width: size, height: size)
            .accessibilityHidden(label == nil)
            .accessibilityLabel(label ?? "")
    }
}

private struct BrandGlyphShape: Shape {
    let kind: BrandGlyphKind

    func path(in rect: CGRect) -> Path {
        var p = Path()
        switch kind {
        case .shield:
            p.move(to: CGPoint(x: 50, y: 8)); p.addLine(to: CGPoint(x: 82, y: 20)); p.addLine(to: CGPoint(x: 79, y: 53))
            p.addCurve(to: CGPoint(x: 50, y: 92), control1: CGPoint(x: 77, y: 72), control2: CGPoint(x: 63, y: 86))
            p.addCurve(to: CGPoint(x: 21, y: 53), control1: CGPoint(x: 37, y: 86), control2: CGPoint(x: 23, y: 72))
            p.addLine(to: CGPoint(x: 18, y: 20)); p.closeSubpath()
            p.move(to: CGPoint(x: 39, y: 48)); p.addLine(to: CGPoint(x: 39, y: 41)); p.addArc(center: CGPoint(x: 50, y: 41), radius: 11, startAngle: .degrees(180), endAngle: .degrees(0), clockwise: false); p.addLine(to: CGPoint(x: 61, y: 48))
            p.addRoundedRect(in: CGRect(x: 34, y: 48, width: 32, height: 25), cornerSize: CGSize(width: 5, height: 5))
            p.addEllipse(in: CGRect(x: 47, y: 56, width: 6, height: 6)); p.move(to: CGPoint(x: 50, y: 62)); p.addLine(to: CGPoint(x: 50, y: 68))
        case .servers:
            for y: CGFloat in [17, 42, 67] {
                p.addRoundedRect(in: CGRect(x: 16, y: y, width: 68, height: 18), cornerSize: CGSize(width: 5, height: 5))
                p.addEllipse(in: CGRect(x: 23, y: y + 6, width: 5, height: 5))
                p.move(to: CGPoint(x: 37, y: y + 9)); p.addLine(to: CGPoint(x: 75, y: y + 9))
            }
        case .radar:
            p.addEllipse(in: CGRect(x: 13, y: 13, width: 74, height: 74))
            p.addEllipse(in: CGRect(x: 28, y: 28, width: 44, height: 44))
            p.move(to: CGPoint(x: 50, y: 13)); p.addLine(to: CGPoint(x: 50, y: 87))
            p.move(to: CGPoint(x: 13, y: 50)); p.addLine(to: CGPoint(x: 87, y: 50))
            p.move(to: CGPoint(x: 50, y: 50)); p.addLine(to: CGPoint(x: 77, y: 29))
            p.addEllipse(in: CGRect(x: 67, y: 25, width: 9, height: 9))
        case .speed:
            p.addArc(center: CGPoint(x: 50, y: 54), radius: 36, startAngle: .degrees(195), endAngle: .degrees(345), clockwise: false)
            p.move(to: CGPoint(x: 22, y: 67)); p.addLine(to: CGPoint(x: 29, y: 62))
            p.move(to: CGPoint(x: 34, y: 39)); p.addLine(to: CGPoint(x: 39, y: 42))
            p.move(to: CGPoint(x: 50, y: 22)); p.addLine(to: CGPoint(x: 50, y: 30))
            p.move(to: CGPoint(x: 50, y: 56)); p.addLine(to: CGPoint(x: 70, y: 34))
            p.addEllipse(in: CGRect(x: 44, y: 50, width: 12, height: 12))
        case .settings:
            p.addEllipse(in: CGRect(x: 28, y: 28, width: 44, height: 44))
            p.addEllipse(in: CGRect(x: 43, y: 43, width: 14, height: 14))
            for i in 0..<8 {
                let angle = Double(i) * .pi / 4
                let a = CGPoint(x: 50 + CGFloat(cos(angle)) * 32, y: 50 + CGFloat(sin(angle)) * 32)
                let b = CGPoint(x: 50 + CGFloat(cos(angle)) * 43, y: 50 + CGFloat(sin(angle)) * 43)
                p.move(to: a); p.addLine(to: b)
            }
        case .location:
            p.move(to: CGPoint(x: 50, y: 91)); p.addCurve(to: CGPoint(x: 22, y: 40), control1: CGPoint(x: 26, y: 76), control2: CGPoint(x: 16, y: 58))
            p.addCurve(to: CGPoint(x: 78, y: 40), control1: CGPoint(x: 28, y: 8), control2: CGPoint(x: 72, y: 8))
            p.addCurve(to: CGPoint(x: 50, y: 91), control1: CGPoint(x: 84, y: 58), control2: CGPoint(x: 74, y: 76))
            p.addEllipse(in: CGRect(x: 40, y: 30, width: 20, height: 20))
        case .refresh:
            p.addArc(center: CGPoint(x: 50, y: 50), radius: 34, startAngle: .degrees(205), endAngle: .degrees(70), clockwise: false)
            p.move(to: CGPoint(x: 17, y: 29)); p.addLine(to: CGPoint(x: 15, y: 12)); p.addLine(to: CGPoint(x: 32, y: 15))
            p.move(to: CGPoint(x: 83, y: 71)); p.addLine(to: CGPoint(x: 85, y: 88)); p.addLine(to: CGPoint(x: 68, y: 85))
        case .download, .upload:
            let isUp: Bool
            if case .upload = kind { isUp = true } else { isUp = false }
            let y: CGFloat = isUp ? 48 : 67
            p.addRoundedRect(in: CGRect(x: 18, y: y, width: 64, height: 17), cornerSize: CGSize(width: 5, height: 5))
            let shaftStart: CGFloat = isUp ? 61 : 13
            let shaftEnd: CGFloat = isUp ? 15 : 59
            p.move(to: CGPoint(x: 50, y: shaftStart)); p.addLine(to: CGPoint(x: 50, y: shaftEnd))
            if isUp { p.move(to: CGPoint(x: 31, y: 34)); p.addLine(to: CGPoint(x: 50, y: 14)); p.addLine(to: CGPoint(x: 69, y: 34)) }
            else { p.move(to: CGPoint(x: 31, y: 42)); p.addLine(to: CGPoint(x: 50, y: 61)); p.addLine(to: CGPoint(x: 69, y: 42)) }
        case .bolt:
            p.move(to: CGPoint(x: 58, y: 7)); p.addLine(to: CGPoint(x: 23, y: 54)); p.addLine(to: CGPoint(x: 45, y: 54)); p.addLine(to: CGPoint(x: 39, y: 93)); p.addLine(to: CGPoint(x: 78, y: 39)); p.addLine(to: CGPoint(x: 55, y: 39)); p.closeSubpath()
        case .support:
            p.move(to: CGPoint(x: 19, y: 19)); p.addRoundedRect(in: CGRect(x: 18, y: 14, width: 64, height: 54), cornerSize: CGSize(width: 9, height: 9))
            p.move(to: CGPoint(x: 34, y: 66)); p.addLine(to: CGPoint(x: 28, y: 86)); p.addLine(to: CGPoint(x: 48, y: 68))
            for x: CGFloat in [36, 50, 64] { p.addEllipse(in: CGRect(x: x - 2.5, y: 38, width: 5, height: 5)) }
        }
        return p.applying(CGAffineTransform(scaleX: rect.width / 100, y: rect.height / 100))
    }
}
