import CryptoKit
import Foundation
import Security

/// One local identity per Mac login. The phone pins the exact certificate after pairing.
/// Only a verifier for the phone's random token is persisted on the receiver.
final class ReceiverIdentity {
    private struct Record: Codable {
        var key: Data
        var certificate: Data
        var verifier: Data?
    }

    private let file: URL
    private var record: Record
    let pin: Data
    let identity: SecIdentity
    var paired: Bool { record.verifier != nil }
    var serviceID: String { pin.prefix(5).map { String(format: "%02x", $0) }.joined() }

    init(folder: URL) throws {
        let fm = FileManager.default
        try fm.createDirectory(at: folder, withIntermediateDirectories: true, attributes: [.posixPermissions: 0o700])
        let attrs = try fm.attributesOfItem(atPath: folder.path)
        guard attrs[.type] as? FileAttributeType == .typeDirectory,
              attrs[.ownerAccountID] as? UInt32 == getuid() else { throw ReceiverError.storage }
        try fm.setAttributes([.posixPermissions: 0o700], ofItemAtPath: folder.path)
        file = folder.appendingPathComponent("identity.plist")
        let exists = fm.fileExists(atPath: file.path)
        if exists {
            record = try PropertyListDecoder().decode(Record.self, from: Data(contentsOf: file))
        } else {
            let key = P256.Signing.PrivateKey()
            record = Record(key: key.x963Representation, certificate: try Self.selfSigned(key))
        }
        let options: [CFString: Any] = [
            kSecAttrKeyType: kSecAttrKeyTypeECSECPrimeRandom,
            kSecAttrKeyClass: kSecAttrKeyClassPrivate,
            kSecAttrKeySizeInBits: 256,
        ]
        guard let key = SecKeyCreateWithData(record.key as CFData, options as CFDictionary, nil),
              let leaf = SecCertificateCreateWithData(nil, record.certificate as CFData),
              let combined = SecIdentityCreate(nil, leaf, key)
        else { throw ReceiverError.identity }
        pin = Wire.hash(record.certificate)
        identity = combined
        if !exists { try persist(record) }
    }

    func trusts(_ token: Data) -> Bool {
        guard token.count == 32, let expected = record.verifier else { return false }
        return Wire.equal(Wire.hash(token), expected)
    }

    func replacePhone(with token: Data?) throws {
        var updated = record
        updated.verifier = token.map(Wire.hash)
        try persist(updated)
        record = updated
    }

    private func persist(_ value: Record) throws {
        let data = try PropertyListEncoder().encode(value)
        try data.write(to: file, options: [.atomic])
        try FileManager.default.setAttributes([.posixPermissions: 0o600], ofItemAtPath: file.path)
    }

    // macOS ships the X.509 encoder. Pass the ephemeral signing input through a
    // pipe, never through process arguments, the environment or temporary files.
    private static func selfSigned(_ key: P256.Signing.PrivateKey) throws -> Data {
        let process = Process()
        let input = Pipe(), output = Pipe()
        process.executableURL = URL(fileURLWithPath: "/usr/bin/openssl")
        process.arguments = ["req", "-x509", "-new", "-key", "/dev/stdin",
                             "-subj", "/CN=Glide Receiver", "-days", "3650", "-sha256", "-outform", "DER"]
        process.environment = ["PATH": "/usr/bin:/bin"]
        process.standardInput = input
        process.standardOutput = output
        process.standardError = FileHandle.nullDevice
        try process.run()
        try input.fileHandleForWriting.write(contentsOf: Data((key.pemRepresentation + "\n").utf8))
        try input.fileHandleForWriting.close()
        let cert = output.fileHandleForReading.readDataToEndOfFile()
        process.waitUntilExit()
        guard process.terminationStatus == 0 && !cert.isEmpty else { throw ReceiverError.certificate }
        return cert
    }
}
