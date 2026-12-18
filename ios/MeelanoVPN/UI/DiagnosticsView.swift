import SwiftUI

/// The support screen: what the tunnel last proved, what the core says it is, and what the feed
/// thinks of itself. A screenshot of this page should be enough for a first-line diagnosis.
struct DiagnosticsView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.palette) private var palette
    @State private var confirmingHistoryClear = false

    var body: some View {
        List {
            Section("وضعیت") {
                row("اتصال", model.statusLine)
                row("سرور انتخابی", model.selectedNode.map { "\($0.name) · \($0.host):\($0.port)" } ?? "—")
                row("تعداد سرورها", "\(model.nodes.count)")
                row("به‌روزرسانی فید", model.feedAge)
                if let err = model.feedError {
                    row("خطای فید", err)
                }
            }

            Section("هسته") {
                ForEach(model.diagnostics.sorted(by: { $0.key < $1.key }), id: \.key) { key, value in
                    row(key, value)
                }
            }

            Section {
                if model.connectionHistory.isEmpty {
                    Text("هنوز رویدادی ثبت نشده است")
                        .font(.footnote)
                        .foregroundColor(palette.faintC)
                } else {
                    ForEach(model.connectionHistory.reversed()) { event in
                        HStack(spacing: 10) {
                            Image(systemName: event.connected ? "checkmark.circle.fill" : "minus.circle")
                                .foregroundColor(event.connected ? palette.accentC : palette.mutedC)
                            VStack(alignment: .leading, spacing: 3) {
                                Text(event.connected ? "اتصال برقرار شد" : "اتصال قطع شد")
                                    .foregroundColor(palette.textC)
                                Text(Self.dateLabel(event.timestamp) + (event.latencyMs.map { " · \($0) ms" } ?? ""))
                                    .font(.caption)
                                    .foregroundColor(palette.faintC)
                            }
                        }
                        .padding(.vertical, 2)
                    }
                    Button("پاک‌کردن سابقهٔ محلی", role: .destructive) {
                        confirmingHistoryClear = true
                    }
                }
            } header: {
                Text("سابقهٔ محلیِ اتصال")
            } footer: {
                Text("حداکثر ۱۰۰ رویداد تا ۷ روز نگه‌داری می‌شود؛ نام و نشانی سرور یا شبکه ثبت نمی‌شود.")
            }

            Section {
                Button {
                    Task {
                        await model.loadDiagnostics()
                    }
                } label: {
                    HStack {
                        Image(systemName: "arrow.triangle.2.circlepath")
                        Text("به‌روزرسانی عیب‌یابی")
                    }
                }
                Button {
                    Task { await model.refreshFeed(force: true) }
                } label: {
                    HStack {
                        Image(systemName: "arrow.clockwise")
                        Text("دریافت دوبارهٔ فید")
                    }
                }
            }
        }
        .navigationTitle("عیب‌یابی")
        .navigationBarTitleDisplayMode(.inline)
        .confirmationDialog("سابقهٔ اتصال از این دستگاه پاک شود؟", isPresented: $confirmingHistoryClear, titleVisibility: .visible) {
            Button("پاک‌کردن سابقه", role: .destructive) { model.clearConnectionHistory() }
            Button("انصراف", role: .cancel) {}
        }
        .onAppear {
            model.refreshConnectionHistory()
            Task { await model.loadDiagnostics() }
        }
    }

    private static func dateLabel(_ timestamp: Int64) -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "fa_IR")
        formatter.dateStyle = .short
        formatter.timeStyle = .short
        return formatter.string(from: Date(timeIntervalSince1970: TimeInterval(timestamp)))
    }

    private func row(_ title: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title)
                .font(.caption)
                .foregroundColor(palette.faintC)
            Text(value)
                .font(.footnote)
                .foregroundColor(palette.textC)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.vertical, 2)
    }
}
