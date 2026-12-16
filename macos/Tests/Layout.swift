import SwiftUI

@main struct Layout {
    @MainActor static func main() throws {
        _ = NSApplication.shared
        for mode in ["setup", "code", "paired"] {
            let model = Model()
            let paired = mode == "paired"
            let code = mode == "code"
            model.state = Screen(name: "Studio", id: "54101cd2a9", addresses: "192.168.2.30",
              status: paired ? "Phone connected" : code ? "Pairing open for two minutes" : "Choose Pair phone to begin",
              access: paired, paired: paired, connected: paired, pairing: code, code: code ? "1234 5678" : nil)
            let renderer = ImageRenderer(content: Dashboard(model: model))
            renderer.scale = 2
            let image = NSBitmapImageRep(cgImage: renderer.cgImage!)
            try image.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: ".build/\(mode).png"))
        }
    }
}
