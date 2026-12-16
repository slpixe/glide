import Foundation
import Network
import Security

// All listener, peer and input state lives on the main queue. No synchronous
// network reads, modal event loops or second writer can race a drag release.
final class Receiver {
    let identity: ReceiverIdentity
    let mouse: MouseSink
    let name: String
    var changed: () -> Void = {}
    var showCode: (String?) -> Void = { _ in }
    var port: UInt16? { listener?.port?.rawValue }
    var connected: Bool { active != nil }
    var pairing: Bool { pairDeadline != nil }
    private(set) var allowTunnel = false
    private(set) var paused = false
    private(set) var status = "Choose Pair phone to begin"
    private var listener: NWListener?
    private var peers: [Peer] = []
    private var active: Peer?
    private var candidate: Peer?
    private var pairDeadline: TimeInterval?
    private var clock: DispatchSourceTimer?
    private var now: TimeInterval { ProcessInfo.processInfo.systemUptime }
    private var lastCheck = 0.0
    private var lastAttempt = -1.0
    private var listening = false

    init(identity: ReceiverIdentity, mouse: MouseSink, name: String) {
        self.identity = identity
        self.mouse = mouse
        self.name = String(name.unicodeScalars.filter {
            CharacterSet.alphanumerics.contains($0) || " ._-".unicodeScalars.contains($0)
        }.prefix(30))
    }

    func setTunnel(_ enabled: Bool) {
        guard allowTunnel != enabled else { return }
        if listener != nil { stop() }
        allowTunnel = enabled
        start()
        changed()
    }

    func start() {
        guard !paused, listener == nil, pairing || identity.paired else { return }
        do {
            let tls = NWProtocolTLS.Options()
            let options = tls.securityProtocolOptions
            guard let local = sec_identity_create(identity.identity) else { throw ReceiverError.identity }
            sec_protocol_options_set_local_identity(options, local)
            sec_protocol_options_set_min_tls_protocol_version(options, .TLSv13)
            let tcp = NWProtocolTCP.Options()
            tcp.noDelay = true
            let params = NWParameters(tls: tls, tcp: tcp)
            params.allowLocalEndpointReuse = true
            params.includePeerToPeer = false
            #if TESTING
            params.requiredLocalEndpoint = .hostPort(host: "127.0.0.1", port: .any)
            let service = try NWListener(using: params)
            #else
            params.prohibitedInterfaceTypes = allowTunnel ? [.cellular, .loopback] : [.cellular, .loopback, .other]
            let service = try NWListener(using: params, on: NWEndpoint.Port(rawValue: Wire.port)!)
            // Discovery is a hint, never an identity. No user or computer name in mDNS.
            service.service = NWListener.Service(name: "Glide " + identity.serviceID, type: Wire.service)
            #endif
            listener = service
            status = "Starting…"
            service.stateUpdateHandler = { [weak self, weak service] state in
                guard let self, let service, self.listener === service else { return }
                switch state {
                case .ready:
                    self.listening = true
                    self.showStatus()
                case .waiting:
                    self.listening = false
                    self.status = "Waiting for the local network"
                case .failed:
                    self.stop()
                    self.status = "Cannot listen. Check Local Network access or port \(Wire.port)."
                default: break
                }
                self.changed()
            }
            service.newConnectionHandler = { [weak self, weak service] connection in
                guard let self, let service, self.listener === service, !self.paused,
                      self.peers.count < 5, LocalNetwork.allowed(connection, started: false, allowTunnel: self.allowTunnel)
                else { connection.cancel(); return }
                let peer = Peer(owner: self, connection: connection, deadline: self.now + 6)
                self.peers.append(peer)
                peer.start()
            }
            service.start(queue: .main)
            let timer = DispatchSource.makeTimerSource(queue: .main)
            timer.schedule(deadline: .now() + 1, repeating: 1, leeway: .milliseconds(100))
            timer.setEventHandler { [weak self] in self?.expire() }
            clock = timer
            timer.resume()
        } catch {
            status = "Cannot initialise the local receiver"
        }
        changed()
    }

    private func showStatus() {
        if paused { status = "Paused" }
        else if listener != nil && !listening { status = "Waiting for the local network" }
        else if pairing { status = "Pairing open for two minutes" }
        else if connected { status = "Phone connected" }
        else if identity.paired { status = "Waiting for phone" }
        else { status = "Choose Pair phone to begin" }
    }

    func setPaused(_ value: Bool) {
        paused = value
        if value { stop() }
        else { start() }
        showStatus()
        changed()
    }

    func beginPairing() {
        guard !paused else { return }
        candidate?.close()
        pairDeadline = now + 120
        start()
        if listener != nil { showStatus() }
        else { pairDeadline = nil }
        changed()
    }

    func endPairing() {
        pairDeadline = nil
        candidate?.close()
        if !identity.paired { stop() }
        showStatus()
        changed()
    }

    func forget() throws {
        stop()
        try identity.replacePhone(with: nil)
        showStatus()
        changed()
    }

    func stop() {
        pairDeadline = nil
        listener?.cancel()
        listener = nil
        listening = false
        clock?.cancel()
        clock = nil
        for peer in peers { peer.close() }
        showStatus()
        changed()
    }

    private func expire() {
        if let expiry = pairDeadline, now >= expiry { endPairing() }
        for peer in peers where peer.deadline <= now { peer.close() }
        if now - lastCheck >= 2 {
            lastCheck = now
            if let peer = active, !mouse.permitted || !LocalNetwork.allowed(peer.connection, started: true, allowTunnel: allowTunnel) {
                peer.close()
            }
        }
    }

    fileprivate func lost(_ peer: Peer) {
        peers.removeAll { $0 === peer }
        if candidate === peer {
            candidate = nil
            showCode(nil)
        }
        if active === peer {
            active = nil
            mouse.releaseAll()
        }
        showStatus()
        changed()
    }

    fileprivate func hello(_ peer: Peer, _ message: Data) {
        let payload = Data(message.dropFirst())
        switch message.first {
        case Wire.pair:
            guard pairing, candidate == nil, now - lastAttempt >= 1,
                  let challenge = try? Wire.random() else { return peer.refuse() }
            lastAttempt = now
            candidate = peer
            peer.send(Data([Wire.challenge]) + challenge)
            peer.read(32) { [weak self] peer, nonce in
                guard let self, self.candidate === peer, self.pairing,
                      Wire.equal(payload, Wire.commitment(phone: nonce, pin: self.identity.pin))
                else { peer.refuse(); return }
                peer.deadline = self.now + 60
                self.showCode(Wire.code(phone: nonce, mac: challenge, pin: self.identity.pin))
                peer.read(1) { [weak self] peer, confirmation in
                    guard confirmation.first == Wire.confirm else { return peer.refuse() }
                    peer.matched = true
                    if !peer.approved {
                        // Keep observing EOF while the Mac user compares the code.
                        // A cancelled phone must not replace a previous pairing.
                        peer.read(1) { peer, _ in peer.close() }
                    }
                    self?.finishIfApproved(peer)
                }
            }
        case Wire.authenticate:
            guard identity.trusts(payload) else { return peer.refuse() }
            guard mouse.permitted else { return peer.refuse(Wire.needsPermission) }
            active?.close()
            active = peer
            peer.deadline = now + 4
            peer.send(Data([Wire.ready]))
            showStatus()
            changed()
            nextReport(peer)
        default: peer.refuse()
        }
    }

    func approve(_ allow: Bool) {
        guard let peer = candidate else { return }
        guard allow else { return endPairing() }
        peer.approved = true
        finishIfApproved(peer)
    }

    private func finishIfApproved(_ peer: Peer) {
        guard peer.approved && peer.matched, candidate === peer, let expiry = pairDeadline,
              now < expiry, now < peer.deadline, !paused else { return }
        do {
            let token = try Wire.random()
            try identity.replacePhone(with: token)
            active?.close()
            pairDeadline = nil
            candidate = nil
            showCode(nil)
            let label = Data((name.isEmpty ? "Mac" : name).utf8)
            peer.finish(Data([Wire.paired]) + token + Data([UInt8(label.count)]) + label)
            showStatus()
        } catch {
            peer.close()
            status = "Could not save the pairing"
        }
        changed()
    }

    private func nextReport(_ peer: Peer) {
        peer.read(5) { [weak self] peer, message in
            guard let self, self.active === peer, !self.paused,
                  self.now < peer.deadline else { peer.close(); return }
            peer.deadline = self.now + 4
            if message.first == Wire.ping && message.dropFirst().allSatisfy({ $0 == 0 }) {
                peer.send(Data([Wire.pong]))
            } else if let report = Report(message) {
                self.mouse.apply(report)
            } else {
                return peer.close()
            }
            self.nextReport(peer)
        }
    }
}

private final class Peer {
    weak var owner: Receiver?
    let connection: NWConnection
    var deadline: TimeInterval
    var matched = false
    var approved = false
    private var closed = false

    init(owner: Receiver, connection: NWConnection, deadline: TimeInterval) {
        self.owner = owner
        self.connection = connection
        self.deadline = deadline
    }

    func start() {
        connection.stateUpdateHandler = { [weak self] state in
            guard let self, !self.closed else { return }
            switch state {
            case .ready:
                guard let owner = self.owner,
                      LocalNetwork.allowed(self.connection, started: true, allowTunnel: owner.allowTunnel) else { return self.close() }
                self.read(33) { peer, hello in peer.owner?.hello(peer, hello) }
            case .failed, .cancelled, .waiting: self.close()
            default: break
            }
        }
        connection.start(queue: .main)
    }

    func read(_ count: Int, _ receive: @escaping (Peer, Data) -> Void) {
        // TLS may split or coalesce messages. Network waits for a complete
        // record or EOF. Never decode or reuse a truncated mouse report.
        connection.receive(minimumIncompleteLength: count, maximumLength: count) {
            [weak self] data, _, _, error in
            guard let self, !self.closed else { return }
            guard error == nil, let data, data.count == count else { return self.close() }
            receive(self, data)
        }
    }

    func send(_ bytes: Data) {
        connection.send(content: bytes, completion: .contentProcessed { [weak self] error in
            if error != nil { self?.close() }
        })
    }

    func refuse(_ reason: UInt8 = Wire.forbidden) { finish(Data([reason])) }

    func finish(_ bytes: Data) {
        connection.send(content: bytes, completion: .contentProcessed { [weak self] _ in self?.close() })
    }

    func close() {
        if closed { return }
        closed = true
        connection.cancel()
        owner?.lost(self)
    }
}
