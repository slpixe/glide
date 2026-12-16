import AppKit
import ApplicationServices
import SwiftUI

@main
@MainActor
final class GlideApp: NSObject, NSApplicationDelegate, NSWindowDelegate, NSMenuDelegate {
    private let model = Model()
    private let mouse = QuartzMouse()
    private var receiver: Receiver!
    private var item: NSStatusItem!
    private var panel: NSWindow!
    private var code: String?
    private var approved = false
    private var monitor: Timer?
    private var sleeping = false
    private var offline = false

    static func main() {
        let app = NSApplication.shared
        let delegate = GlideApp()
        app.setActivationPolicy(.accessory)
        app.delegate = delegate
        withExtendedLifetime(delegate) { app.run() }
    }

    func applicationDidFinishLaunching(_ note: Notification) {
        do {
            let support = try FileManager.default.url(for: .applicationSupportDirectory,
                                    in: .userDomainMask, appropriateFor: nil, create: true)
            let id = try ReceiverIdentity(folder: support.appendingPathComponent("Glide Receiver"))
            receiver = Receiver(identity: id, mouse: mouse, name: Host.current().localizedName ?? "Mac")
        } catch {
            let alert = NSAlert()
            alert.messageText = "Couldn’t open Glide Receiver"
            alert.informativeText = "Check that your Application Support folder is writable and /usr/bin/openssl is available. The receiver is offline."
            alert.runModal()
            NSApp.terminate(nil)
            return
        }
        panel = NSWindow(contentViewController: NSHostingController(rootView: Dashboard(model: model)))
        panel.styleMask = [.titled, .closable]
        panel.title = "Glide Receiver"
        panel.appearance = NSAppearance(named: .darkAqua)
        panel.isReleasedWhenClosed = false
        panel.delegate = self
        panel.center()
        item = NSStatusBar.system.statusItem(withLength: NSStatusItem.squareLength)
        let menu = NSMenu()
        menu.autoenablesItems = false
        menu.delegate = self
        item.menu = menu
        model.action = { [weak self] action in self?.handle(action) }
        receiver.changed = { [weak self] in self?.refresh() }
        receiver.showCode = { [weak self] value in
            guard let self else { return }
            self.code = value
            self.approved = false
            if value != nil { self.show() } else { self.refresh() }
        }
        let workspace = NSWorkspace.shared.notificationCenter
        for name in [NSWorkspace.willSleepNotification, NSWorkspace.screensDidSleepNotification,
                     NSWorkspace.sessionDidResignActiveNotification] {
            workspace.addObserver(self, selector: #selector(suspend), name: name, object: nil)
        }
        for name in [NSWorkspace.didWakeNotification, NSWorkspace.screensDidWakeNotification,
                     NSWorkspace.sessionDidBecomeActiveNotification] {
            workspace.addObserver(self, selector: #selector(resume), name: name, object: nil)
        }
        NotificationCenter.default.addObserver(self, selector: #selector(displayChanged),
            name: NSApplication.didChangeScreenParametersNotification, object: nil)
        receiver.setTunnel(UserDefaults.standard.bool(forKey: "allowTailscale"))
        receiver.start()
        refresh()
        if !receiver.identity.paired || !mouse.permitted { show() }
    }

    func applicationWillTerminate(_ notification: Notification) {
        monitor?.invalidate()
        receiver?.stop()
    }

    @objc private func displayChanged() { mouse.screensChanged() }

    @objc private func suspend() {
        guard !sleeping else { return }
        sleeping = true
        offline = receiver.paused
        receiver.setPaused(true)
    }

    @objc private func resume() {
        guard sleeping else { return }
        sleeping = false
        receiver.setPaused(offline)
    }

    func applicationShouldHandleReopen(_ sender: NSApplication, hasVisibleWindows flag: Bool) -> Bool {
        show()
        return true
    }

    private func refresh() {
        guard let receiver, item != nil else { return }
        let addresses = LocalNetwork.all().prefix(2).map(\.label).joined(separator: "\n")
        model.state = Screen(name: receiver.name, id: receiver.identity.serviceID,
                             addresses: addresses, status: receiver.status, allowTunnel: receiver.allowTunnel,
                             tunnel: LocalNetwork.all(tunnel: true).first?.label ?? "", access: mouse.permitted,
                             paused: receiver.paused, paired: receiver.identity.paired,
                             connected: receiver.connected, pairing: receiver.pairing, code: code, approved: approved)
        item.button?.image = Mark.image(size: 18, icon: false, online: receiver.connected)
        item.button?.toolTip = "Glide Receiver · " + receiver.status
    }

    @objc private func show() {
        refresh()
        NSApp.activate(ignoringOtherApps: true)
        panel.makeKeyAndOrderFront(nil)
        if monitor == nil {
            monitor = Timer.scheduledTimer(withTimeInterval: 2, repeats: true) { [weak self] _ in
                MainActor.assumeIsolated { self?.refresh() }
            }
        }
    }

    func windowWillClose(_ notification: Notification) {
        monitor?.invalidate()
        monitor = nil
        if receiver.pairing { receiver.endPairing() }
    }

    private func handle(_ action: Action) {
        switch action {
        case .permission:
            let permission = kAXTrustedCheckOptionPrompt.takeUnretainedValue() as String
            if AXIsProcessTrustedWithOptions([permission: true] as CFDictionary) {
                _ = CGRequestPostEventAccess()
            } else if let settings = URL(string: "x-apple.systempreferences:com.apple.preference.security?Privacy_Accessibility") {
                NSWorkspace.shared.open(settings)
            }
        case .tunnel:
            guard !receiver.connected, !receiver.pairing else { return }
            let allowed = !receiver.allowTunnel
            UserDefaults.standard.set(allowed, forKey: "allowTailscale")
            receiver.setTunnel(allowed)
        case .pair: pair()
        case .allow:
            guard code != nil else { return }
            approved = true
            receiver.approve(true)
        case .cancel: receiver.endPairing()
        case .pause: toggle()
        case .forget:
            let alert = NSAlert()
            alert.messageText = "Forget this phone?"
            alert.informativeText = "This ends any open connection and revokes the phone’s access to this Mac. You can pair again later."
            alert.addButton(withTitle: "Cancel")
            alert.addButton(withTitle: "Forget phone")
            alert.beginSheetModal(for: panel) { [weak self] answer in
                guard let self, answer == .alertSecondButtonReturn else { return }
                do { try self.receiver.forget() }
                catch { self.receiver.setPaused(true); self.panel.presentError(error) }
            }
        }
        refresh()
    }

    @objc private func pair() {
        guard !sleeping, !receiver.paused else { return }
        receiver.beginPairing()
        show()
    }

    @objc private func toggle() {
        if !sleeping { receiver.setPaused(!receiver.paused) }
    }

    @objc private func quit() { NSApp.terminate(nil) }

    func menuNeedsUpdate(_ menu: NSMenu) {
        menu.removeAllItems()
        func add(_ title: String, _ action: Selector?, _ key: String = "") {
            let entry = menu.addItem(withTitle: title, action: action, keyEquivalent: key)
            entry.target = self
            entry.isEnabled = action != nil
        }
        add("Glide Receiver", nil)
        add(receiver.status, nil)
        menu.addItem(.separator())
        add("Show receiver…", #selector(show))
        if !receiver.paused && !receiver.pairing {
            add(receiver.identity.paired ? "Replace phone…" : "Pair phone…", #selector(pair))
        }
        if !sleeping { add(receiver.paused ? "Resume" : "Pause", #selector(toggle)) }
        menu.addItem(.separator())
        add("Quit Glide Receiver", #selector(quit), "q")
    }
}
