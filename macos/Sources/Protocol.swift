import CryptoKit
import Foundation
import Security

// All fixed-width records are sent inside a TLS 1.3 connection. See protocol/README.md.
enum Wire {
    static let port: UInt16 = 41256
    static let service = "_glidepad._tcp"
    static let pair: UInt8 = 1
    static let challenge: UInt8 = 2
    static let paired: UInt8 = 3
    static let confirm: UInt8 = 4
    static let authenticate: UInt8 = 16
    static let ready: UInt8 = 17
    static let forbidden: UInt8 = 32
    static let needsPermission: UInt8 = 33
    static let ping: UInt8 = 128
    static let pong: UInt8 = 129

    static func hash(_ data: Data) -> Data { Data(SHA256.hash(data: data)) }

    static func random() throws -> Data {
        var bytes = Data(count: 32)
        guard bytes.withUnsafeMutableBytes({
            SecRandomCopyBytes(kSecRandomDefault, 32, $0.baseAddress!)
        }) == errSecSuccess else { throw ReceiverError.random }
        return bytes
    }

    static func equal(_ left: Data, _ right: Data) -> Bool {
        guard left.count == right.count else { return false }
        var difference: UInt8 = 0
        for (l, r) in zip(left, right) { difference |= l ^ r }
        return difference == 0
    }

    static func commitment(phone: Data, pin: Data) -> Data {
        hash(Data("Glide/1/commit".utf8) + phone + pin)
    }

    static func code(phone: Data, mac: Data, pin: Data) -> String {
        let bytes = hash(Data("Glide/1/check".utf8) + phone + mac + pin)
        let prefix = bytes.prefix(4).reduce(UInt32(0)) { ($0 << 8) | UInt32($1) }
        let digits = String(format: "%08u", prefix % 100_000_000)
        return "\(digits.prefix(4)) \(digits.suffix(4))"
    }
}

enum ReceiverError: Error {
    case random, certificate, identity, storage
}

// The same five bytes as Android's HID report. Reject reserved bits and -128.
struct Report {
    let buttons: UInt8
    let dx: Int
    let dy: Int
    let wheel: Int
    let pan: Int

    init?(_ message: Data) {
        guard message.count == 5, let first = message.first, first <= 31,
              !message.dropFirst().contains(128) else { return nil }
        buttons = first
        func signed(_ i: Int) -> Int { Int(Int8(bitPattern: message[message.startIndex + i])) }
        dx = signed(1)
        dy = signed(2)
        wheel = signed(3)
        pan = signed(4)
    }
}

protocol MouseSink: AnyObject {
    var permitted: Bool { get }
    func apply(_ report: Report)
    func releaseAll()
}
