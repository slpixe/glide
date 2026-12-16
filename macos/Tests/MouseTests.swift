import AppKit

func checkMouse() {
    var events: [CGEvent] = []
    var time = 1.0
    let mouse = QuartzMouse(location: { CGPoint(x: 20, y: 25) }, screens: {
        [CGRect(x: -100, y: 0, width: 100, height: 100),
         CGRect(x: 0, y: 0, width: 100, height: 100)]
    }, interval: 0.4, clock: { time }, post: { events.append($0) })
    func send(_ b: UInt8, _ x: Int8 = 0, _ y: Int8 = 0, _ w: Int8 = 0, _ h: Int8 = 0) {
        mouse.apply(Report(Data([b, UInt8(bitPattern: x), UInt8(bitPattern: y),
                                 UInt8(bitPattern: w), UInt8(bitPattern: h)]))!)
        time += 0.005
    }
    send(1); send(0); send(1); send(1, -30, 3); send(1, -120, 100)
    mouse.releaseAll()
    precondition(events.map { $0.type } == [
        .leftMouseDown, .leftMouseUp, .leftMouseDown, .leftMouseDragged, .leftMouseDragged, .leftMouseUp
    ])
    precondition(events[2].getIntegerValueField(.mouseEventClickState) == 2)
    precondition(events[3].location == CGPoint(x: -10, y: 28))
    precondition(events[4].location == CGPoint(x: -100, y: 99))
    precondition(events[5].location == events[4].location)
    for i in 1...4 {
        send(1 << i)
        let button = events.last!
        precondition(button.type == (i == 1 ? .rightMouseDown : .otherMouseDown))
        precondition(button.getIntegerValueField(.mouseEventButtonNumber) == i)
        mouse.releaseAll()
        precondition(events.last!.type == (i == 1 ? .rightMouseUp : .otherMouseUp))
        precondition(events.last!.getIntegerValueField(.mouseEventButtonNumber) == i)
    }
    send(0, 0, 0, 2, -3)
    let scroll = events.last!
    precondition(scroll.type == .scrollWheel)
    precondition(scroll.getIntegerValueField(.scrollWheelEventDeltaAxis1) == 2)
    precondition(scroll.getIntegerValueField(.scrollWheelEventDeltaAxis2) == 3)
}
