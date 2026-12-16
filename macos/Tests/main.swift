#if !TESTING
#error("Test receiver must only bind to loopback")
#endif
import Foundation

func emit(_ line: String) { print(line); fflush(stdout) }

final class TestMouse: MouseSink {
    var permitted = true
    func apply(_ report: Report) {
        emit("REPORT \(report.buttons) \(report.dx) \(report.dy) \(report.wheel) \(report.pan)")
    }
    func releaseAll() { emit("UP") }
}

func checkIdentity(_ folder: URL) throws -> ReceiverIdentity {
    let identity = try ReceiverIdentity(folder: folder)
    let key = try Wire.random()
    try identity.replacePhone(with: key)
    let copy = try ReceiverIdentity(folder: folder)
    precondition(copy.pin == identity.pin && copy.trusts(key))
    precondition(!copy.trusts(Data(repeating: 0, count: 32)))
    try copy.replacePhone(with: nil)
    let cleared = try ReceiverIdentity(folder: folder)
    precondition(!cleared.paired && !cleared.trusts(key))
    return cleared
}

checkMouse()
for ip: UInt32 in [0x64400001, 0x647fffff] { precondition(LocalNetwork.tunnelIP(ip)) }
for ip: UInt32 in [0x643fffff, 0x64800000, 0x64646464, 0x64640001, 0x64735c09, 0x64735d09, 0x08080808] {
    precondition(!LocalNetwork.tunnelIP(ip))
}
let subnet = LocalNetwork(address: 0xc0a8010c, mask: 0xffffff00)
precondition(subnet.accepts(0xc0a80103))
for ip: UInt32 in [0xc0a80100, 0xc0a801ff, 0xc0a8010c, 0xc0a80210, 0x08080808, 0x7f000001] {
    precondition(!subnet.accepts(ip))
}
let mouse = TestMouse()
let folder = URL(fileURLWithPath: CommandLine.arguments[1])
let receiver = Receiver(identity: try checkIdentity(folder), mouse: mouse, name: "Test Mac")
var automatic = false
receiver.showCode = { code in
    if let code {
        emit("CODE \(code)")
        if automatic { receiver.approve(true) }
    }
}
var lastPort: UInt16?
receiver.changed = {
    if let port = receiver.port, port != 0, lastPort != port {
        lastPort = port
        emit("PORT \(port)")
    }
}

DispatchQueue.global().async {
    while let command = readLine() {
        DispatchQueue.main.async {
            switch command {
            case "pair": receiver.beginPairing()
            case "auto": automatic = true; receiver.beginPairing()
            case "yes": receiver.approve(true)
            case "no": receiver.approve(false)
            case "pause": receiver.setPaused(true)
            case "resume": receiver.setPaused(false)
            case "forget": try! receiver.forget()
            case "no-access": mouse.permitted = false
            case "access": mouse.permitted = true
            case "quit": receiver.stop(); exit(0)
            default: fatalError("Unknown test command")
            }
            emit("OK " + command)
        }
    }
    exit(0)
}
receiver.beginPairing()
dispatchMain()
