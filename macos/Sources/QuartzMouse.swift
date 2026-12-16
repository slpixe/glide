import AppKit
import ApplicationServices

/// Translate the existing relative HID reports to mouse events only.
/// The event writer and screen geometry are injectable for tests.
final class QuartzMouse: MouseSink {
    private let location: () -> CGPoint
    private let screens: () -> [CGRect]
    private let post: (CGEvent) -> Void
    private let interval: TimeInterval
    private let clock: () -> TimeInterval
    private var held: UInt8 = 0
    private var lastButton = -1
    private var lastClick = CGPoint.zero
    private var lastTime: TimeInterval = 0
    private var counts = [Int64](repeating: 0, count: 5)
    private var cached: [CGRect] = []
    private var position: CGPoint?
    private var lastMove: TimeInterval = 0

    var permitted: Bool { AXIsProcessTrusted() && CGPreflightPostEventAccess() }

    init(location: @escaping () -> CGPoint = { CGEvent(source: nil)?.location ?? .zero },
         screens: @escaping () -> [CGRect] = QuartzMouse.activeScreens,
         interval: TimeInterval = NSEvent.doubleClickInterval,
         clock: @escaping () -> TimeInterval = { ProcessInfo.processInfo.systemUptime },
         post: @escaping (CGEvent) -> Void = { $0.post(tap: .cghidEventTap) }) {
        self.location = location
        self.screens = screens
        self.interval = interval
        self.clock = clock
        self.post = post
    }

    private static func activeScreens() -> [CGRect] {
        var count: UInt32 = 0
        var ids = [CGDirectDisplayID](repeating: 0, count: 32)
        if CGGetActiveDisplayList(UInt32(ids.count), &ids, &count) != .success {
            return [CGDisplayBounds(CGMainDisplayID())]
        }
        return ids.prefix(Int(count)).map(CGDisplayBounds)
    }

    func screensChanged() {
        cached = []
        position = nil
    }

    private func bounded(_ point: CGPoint) -> CGPoint {
        if cached.isEmpty { cached = screens() }
        var nearest = point
        var best = CGFloat.infinity
        for screen in cached {
            if screen.contains(point) { return point }
            let x = min(screen.maxX - 1, max(screen.minX, point.x))
            let y = min(screen.maxY - 1, max(screen.minY, point.y))
            let d = (point.x - x) * (point.x - x) + (point.y - y) * (point.y - y)
            if d < best {
                best = d
                nearest = CGPoint(x: x, y: y)
            }
        }
        return nearest
    }

    private func event(_ type: CGEventType, button: Int, point: CGPoint, dx: Int = 0, dy: Int = 0) {
        // Quartz exposes names for 0–2, but mouseEventButtonNumber also supports 3/4.
        let mouse: CGMouseButton = button == 0 ? .left : button == 1 ? .right : .center
        guard let input = CGEvent(mouseEventSource: nil, mouseType: type,
                                  mouseCursorPosition: point, mouseButton: mouse) else { return }
        input.setIntegerValueField(.mouseEventButtonNumber, value: Int64(button))
        input.setIntegerValueField(.mouseEventDeltaX, value: Int64(dx))
        input.setIntegerValueField(.mouseEventDeltaY, value: Int64(dy))
        if type != .mouseMoved { input.setIntegerValueField(.mouseEventClickState, value: counts[button]) }
        post(input)
    }

    private func setButtons(_ next: UInt8, at point: CGPoint, now: TimeInterval) {
        let changes = held ^ next
        if changes == 0 { return }
        for i in 0..<5 where changes & (1 << i) != 0 {
            let down = next & (1 << i) != 0
            if down {
                let consecutive = lastButton == i && now - lastTime <= interval
                    && hypot(point.x - lastClick.x, point.y - lastClick.y) <= 4
                counts[i] = consecutive ? min(counts[i] + 1, 3) : 1
                lastButton = i
                lastClick = point
                lastTime = now
            }
            switch i {
            case 0: event(down ? .leftMouseDown : .leftMouseUp, button: i, point: point)
            case 1: event(down ? .rightMouseDown : .rightMouseUp, button: i, point: point)
            default: event(down ? .otherMouseDown : .otherMouseUp, button: i, point: point)
            }
        }
        held = next
    }

    func apply(_ report: Report) {
        let now = clock()
        // Consecutive split reports can arrive before Quartz has updated its
        // global position. Re-anchor on a gap so the built-in trackpad still works.
        let current = now - lastMove > 0.05 ? location() : position ?? location()
        setButtons(report.buttons, at: current, now: now)
        var point = current
        if report.dx != 0 || report.dy != 0 {
            point = bounded(CGPoint(x: current.x + CGFloat(report.dx), y: current.y + CGFloat(report.dy)))
            let button = held == 0 ? 0 : held.trailingZeroBitCount
            let type: CGEventType
            if held == 0 { type = .mouseMoved }
            else if button == 0 { type = .leftMouseDragged }
            else if button == 1 { type = .rightMouseDragged }
            else { type = .otherMouseDragged }
            event(type, button: button, point: point,
                  dx: Int(point.x - current.x), dy: Int(point.y - current.y))
            position = point
            lastMove = now
            if hypot(point.x - lastClick.x, point.y - lastClick.y) > 4 { lastButton = -1 }
        }
        if report.wheel != 0 || report.pan != 0,
           let scroll = CGEvent(scrollWheelEvent2Source: nil, units: .line, wheelCount: 2,
                                wheel1: Int32(report.wheel), wheel2: Int32(-report.pan), wheel3: 0) {
            scroll.location = point
            post(scroll)
        }
    }

    func releaseAll() {
        if held != 0 { setButtons(0, at: position ?? location(), now: clock()) }
        lastButton = -1
        position = nil
    }
}
