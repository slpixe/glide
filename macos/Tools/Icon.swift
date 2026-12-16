import AppKit
@main struct Icon {
    static func main() throws {
        let folder = URL(fileURLWithPath: CommandLine.arguments[1])
        for n in [16, 32, 128, 256, 512] {
            for scale in 1...2 {
                let width = n * scale
                let image = Mark.image(size: CGFloat(width), icon: true)
                let bitmap = NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: width, pixelsHigh: width,
                    bitsPerSample: 8, samplesPerPixel: 4, hasAlpha: true, isPlanar: false,
                    colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 0)!
                NSGraphicsContext.saveGraphicsState()
                NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: bitmap)
                image.draw(in: CGRect(origin: .zero, size: image.size))
                NSGraphicsContext.restoreGraphicsState()
                let name = "icon_\(n)x\(n)" + (scale == 1 ? "" : "@2x") + ".png"
                try bitmap.representation(using: .png, properties: [:])!.write(to: folder.appendingPathComponent(name))
            }
        }
    }
}
