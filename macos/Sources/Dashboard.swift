import SwiftUI

struct Screen {
    var name = ""
    var id = ""
    var addresses = ""
    var status = ""
    var allowTunnel = false
    var tunnel = ""
    var access = false
    var paused = false
    var paired = false
    var connected = false
    var pairing = false
    var code: String?
    var approved = false
}

enum Action {
    case permission, pair, allow, cancel, pause, forget, tunnel
}

final class Model: ObservableObject {
    @Published var state = Screen()
    var action: (Action) -> Void = { _ in }
}

private let ice = Color(red: 0.19, green: 0.96, blue: 1.0)
private let pink = Color(red: 1.0, green: 0.37, blue: 0.78)
private let mint = Color(red: 0.34, green: 0.90, blue: 0.79)
private let ink = Color(red: 0.035, green: 0.035, blue: 0.105)
private let muted = Color(red: 0.74, green: 0.73, blue: 0.85)

private struct Cut: Shape {
    func path(in rect: CGRect) -> Path {
        let a = rect.minX, b = rect.minY, c = rect.maxX, d = rect.maxY
        var path = Path()
        path.addLines([CGPoint(x: a + 9, y: b), CGPoint(x: c, y: b), CGPoint(x: c, y: d - 9),
                       CGPoint(x: c - 9, y: d), CGPoint(x: a, y: d), CGPoint(x: a, y: b + 9)])
        path.closeSubpath()
        return path
    }
}

private struct KeyStyle: ButtonStyle {
    var colour: Color
    var primary: Bool
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 14, weight: .semibold))
            .foregroundStyle(primary ? ink : colour)
            .padding(.horizontal, 14)
            .frame(minHeight: 38)
            .background(Cut().fill(primary ? colour : colour.opacity(0.08)))
            .overlay(Cut().stroke(colour.opacity(0.7), lineWidth: 1))
            .contentShape(Cut())
            .opacity(configuration.isPressed ? 0.65 : 1)
    }
}

struct Dashboard: View {
    @ObservedObject var model: Model
    var state: Screen { model.state }
    private func key(_ text: String, _ action: Action, colour: Color = ice, primary: Bool = false) -> some View {
        Button(text) { model.action(action) }
            .buttonStyle(KeyStyle(colour: colour, primary: primary))
    }
    private func title(_ label: String) -> some View {
        HStack(spacing: 8) {
            Text("///").foregroundStyle(pink)
            Text(label).tracking(1.8).fixedSize()
            Rectangle().fill(ice.opacity(0.2)).frame(height: 1)
        }
        .font(.system(size: 12, weight: .semibold, design: .monospaced))
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 17) {
            HStack(spacing: 9) {
                Image(nsImage: Mark.image(size: 57, icon: true))
                VStack(alignment: .leading, spacing: 4) {
                    Text("Glide Receiver").font(.system(size: 22, weight: .bold))
                    Text(state.name).lineLimit(1).foregroundStyle(muted)
                }
                Spacer()
                Image(systemName: state.paused ? "pause.circle" : "wifi")
                    .font(.system(size: 23, weight: .medium))
                    .foregroundStyle(state.connected ? mint : ice)
            }
            title("CONNECTION")
            HStack {
                Circle().fill(state.connected ? mint : state.paused ? pink : ice).frame(width: 8, height: 8)
                Text(state.status).font(.system(size: 14, weight: .medium))
                Spacer()
                if !state.pairing && state.paired {
                    key(state.paused ? "Resume" : "Pause", .pause)
                }
            }
            if !state.access && state.code == nil {
                HStack(spacing: 12) {
                    Text("Allow Accessibility so Glide can control the pointer on this Mac.")
                        .foregroundStyle(muted).fixedSize(horizontal: false, vertical: true)
                    Spacer()
                    key("Open settings", .permission)
                }
                .padding(14).background(Cut().fill(ice.opacity(0.07)))
            }
            if let code = state.code {
                title("COMPARE BOTH SCREENS")
                Text(code)
                    .font(.system(size: 46, weight: .bold, design: .monospaced))
                    .foregroundStyle(ice).frame(maxWidth: .infinity)
                    .padding(.vertical, 16).background(Cut().fill(ice.opacity(0.08)))
                Text(state.approved ? "Tap Codes match on your phone to finish." :
                    "Only allow this phone if both codes match. It will be able to move and click your pointer."
                    + (state.paired ? " This replaces the paired phone." : ""))
                    .foregroundStyle(muted).fixedSize(horizontal: false, vertical: true)
                Spacer(minLength: 0)
                HStack {
                    key("Cancel", .cancel, colour: pink)
                    Spacer()
                    if !state.approved { key("Allow phone", .allow, primary: true) }
                }
            } else {
                title(state.pairing ? "PAIR THIS MAC" : "WI-FI")
                if !state.pairing {
                    Toggle("Allow Tailscale connections", isOn: Binding(
                        get: { state.allowTunnel }, set: { _ in model.action(.tunnel) }
                    )).toggleStyle(.switch).tint(ice).controlSize(.small).disabled(state.connected)
                }
                VStack(alignment: .leading, spacing: 9) {
                    if state.pairing {
                        Text("In Glide, choose Assign → Wi-Fi Mac. Select the receiver ID or enter an address below.")
                    } else if state.connected {
                        Text("Glide is controlling this Mac. Close this window to keep the receiver in the menu bar.")
                    } else if state.paused {
                        Text("The receiver is offline. Resume when you want your phone to connect.")
                    } else if state.paired {
                        Text("Open Glide on your phone and connect to the Wi-Fi slot for this Mac.")
                    } else {
                        Text(state.allowTunnel ? "Use local Wi-Fi or enter the Tailscale IP on the phone." : "Connect the phone and Mac to the same private network.")
                    }
                    HStack {
                        Text("Glide " + state.id).foregroundStyle(ice)
                        Spacer()
                        Text(state.addresses.isEmpty ? "No LAN address" : state.addresses)
                            .multilineTextAlignment(.trailing)
                    }
                    .font(.system(size: 13, weight: .medium, design: .monospaced))
                    .textSelection(.enabled)
                    if state.allowTunnel {
                        HStack {
                            Text("Tailscale").foregroundStyle(mint)
                            Spacer()
                            Text(state.tunnel.isEmpty ? "VPN unavailable" : state.tunnel)
                        }.font(.system(size: 13, weight: .medium, design: .monospaced))
                            .textSelection(.enabled)
                    }
                }
                .foregroundStyle(muted).fixedSize(horizontal: false, vertical: true)
                .padding(15).background(Cut().fill(ice.opacity(0.06)))
                Spacer(minLength: 0)
                HStack {
                    if state.paired && !state.pairing { key("Forget phone", .forget, colour: pink) }
                    Spacer()
                    if state.pairing { key("Cancel pairing", .cancel, colour: pink) }
                    else if !state.paused { key(state.paired ? "Replace phone" : "Pair phone", .pair, primary: true) }
                }
            }
        }
        .font(.system(size: 14))
        .foregroundStyle(Color.white)
        .padding(24)
        .frame(width: 446, height: state.code != nil ? 466 : 542)
        .background(LinearGradient(colors: [Color(red: 0.11, green: 0.085, blue: 0.23), ink, ink],
                                   startPoint: .topTrailing, endPoint: .bottomLeading))
        .environment(\.colorScheme, .dark)
    }
}
