import AppKit

enum Mark {
    static let glyph: [(CGFloat,CGFloat)] = [
        (77,37),(43,37),(35,44),(29,70),(68,70),(73,51),(53,51),
        (51,58),(63,58),(62,63),(39,63),(43,47),(47,44),(75,44)
    ]

    static func image(size: CGFloat, icon: Bool, online: Bool = false) -> NSImage {
        let image = NSImage(size: NSSize(width: size, height: size), flipped: true) { _ in
            guard let ctx = NSGraphicsContext.current?.cgContext else { return false }
            ctx.scaleBy(x: size / 108, y: size / 108)
            func rgb(_ hex: Int) -> CGColor {
                CGColor(red: CGFloat(hex >> 16) / 255, green: CGFloat(hex >> 8 & 255) / 255,
                        blue: CGFloat(hex & 255) / 255, alpha: 1)
            }
            if icon {
                let frame = CGRect(x: 9, y: 9, width: 90, height: 90)
                let cut = CGPath(roundedRect: frame, cornerWidth: 21, cornerHeight: 21, transform: nil)
                ctx.addPath(cut)
                ctx.clip()
                ctx.setFillColor(rgb(0x0a0823)); ctx.fill(frame)
                let sun = CGRect(x: 31, y: 23, width: 46, height: 46)
                ctx.saveGState()
                ctx.addEllipse(in: sun); ctx.clip()
                for (i, hue) in [0xffbe59,0xff9457,0xff655f,0xff477c,0xff239a,0xff1fb9].enumerated() {
                    ctx.setFillColor(rgb(hue))
                    ctx.fill(CGRect(x: 30, y: 22 + i * 8, width: 48, height: 8 - i / 2))
                }
                ctx.restoreGState()
                ctx.setStrokeColor(rgb(0x8a42ed)); ctx.setLineWidth(0.65)
                for y in [67, 70, 75, 82, 92] {
                    ctx.move(to: CGPoint(x: 0, y: y))
                    ctx.addLine(to: CGPoint(x: 108, y: y))
                }
                for x in stride(from: -114, through: 222, by: 28) {
                    ctx.move(to: CGPoint(x: 54 + (x-54)/6, y: 66))
                    ctx.addLine(to: CGPoint(x: x, y: 106))
                }
                ctx.strokePath()
                ctx.setFillColor(rgb(0xff47bc)); ctx.fill(CGRect(x: 0,y: 65,width: 108,height: 1))
                ctx.translateBy(x: -8, y: -9)
                ctx.scaleBy(x: 1.17,y: 1.17)
            } else {
                ctx.translateBy(x: 54, y: 54)
                ctx.scaleBy(x: 2.05, y: 2.05)
                ctx.translateBy(x: -53, y: -54)
            }
            let path = CGMutablePath()
            path.addLines(between: glyph.map { CGPoint(x: $0.0, y: $0.1) })
            path.closeSubpath()
            if icon {
                ctx.setLineWidth(5)
                ctx.setStrokeColor(rgb(0x080921))
                ctx.addPath(path); ctx.strokePath()
            }
            ctx.setFillColor(icon ? rgb(0x18faff) : CGColor(gray: 0, alpha: 1))
            ctx.addPath(path); ctx.fillPath()
            if icon {
                ctx.addPath(path); ctx.clip()
                ctx.setFillColor(rgb(0xf1ffff))
                ctx.fill(CGRect(x: 0, y: 0, width: 108, height: 50))
            } else if online {
                ctx.fillEllipse(in: CGRect(x: 68, y: 68, width: 9, height: 9))
            }
            return true
        }
        image.isTemplate = !icon
        return image
    }
}
