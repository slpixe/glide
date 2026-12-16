import Darwin
import Foundation
import Network

struct LocalNetwork {
    let address: UInt32
    let mask: UInt32

    var label: String {
        [24, 16, 8, 0].map { String((address >> $0) & 255) }.joined(separator: ".")
    }

    static func isPrivate(_ address: UInt32) -> Bool {
        address >> 24 == 10 || address >> 20 == 0xac1 || address >> 16 == 0xc0a8
    }

    func accepts(_ peer: UInt32) -> Bool {
        guard Self.isPrivate(address), Self.isPrivate(peer), mask != 0,
              (peer & mask) == (address & mask), peer != address else { return false }
        let host = peer & ~mask
        return host != 0 && host != ~mask
    }

    // CGNAT by itself is not proof of a VPN. Require the local endpoint
    // to be assigned to an active utun interface as well as explicit opt-in.
    static func tunnelIP(_ ip: UInt32) -> Bool {
        ip >> 22 == 0x191 && ip >> 8 != 0x646400 &&
        ip >> 8 != 0x646464 && ip >> 9 != (0x64735c00 >> 9)
    }

    static func all(tunnel: Bool = false) -> [LocalNetwork] {
        var first: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&first) == 0 else { return [] }
        defer { freeifaddrs(first) }
        var items: [LocalNetwork] = []
        var item = first
        while let entry = item?.pointee {
            item = entry.ifa_next
            guard let addr = entry.ifa_addr, let mask = entry.ifa_netmask,
                  addr.pointee.sa_family == AF_INET,
                  (Int32(entry.ifa_flags) & (IFF_UP | IFF_RUNNING)) == (IFF_UP | IFF_RUNNING),
                  String(cString: entry.ifa_name).hasPrefix(tunnel ? "utun" : "en") else { continue }
            func word(_ value: UnsafeMutablePointer<sockaddr>) -> UInt32 {
                value.withMemoryRebound(to: sockaddr_in.self, capacity: 1) {
                    UInt32(bigEndian: $0.pointee.sin_addr.s_addr)
                }
            }
            let address = word(addr)
            if tunnel ? tunnelIP(address) : isPrivate(address) { items.append(LocalNetwork(address: address, mask: word(mask))) }
        }
        return items
    }

    static func ip(_ endpoint: NWEndpoint?) -> UInt32? {
        guard case .hostPort(let host, _)? = endpoint else { return nil }
        let ip: IPv4Address?
        switch host {
        case .ipv4(let v4): ip = v4
        case .ipv6(let v6): ip = v6.asIPv4
        default: ip = nil
        }
        return ip?.rawValue.reduce(UInt32(0)) { ($0 << 8) | UInt32($1) }
    }

    static func allowed(_ connection: NWConnection, started: Bool, allowTunnel: Bool) -> Bool {
        guard let peer = ip(connection.endpoint) else { return false }
        #if TESTING
        return peer == 0x7f000001
        #else
        let local = ip(connection.currentPath?.localEndpoint)
        if allowTunnel, tunnelIP(peer) {
            return all(tunnel: true).contains {
                peer != $0.address && (!started || $0.address == local)
            }
        }
        return all().contains { $0.accepts(peer) && (!started || $0.address == local) }
        #endif
    }
}
