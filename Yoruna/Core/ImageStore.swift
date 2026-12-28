import ImageIO
import SwiftUI
import UIKit

/// Loads pictures, no larger than they are shown, so that long chapters do not fill the memory.
final class ImageStore: @unchecked Sendable {
    static let shared = ImageStore()

    private let memory = NSCache<NSString, UIImage>()
    private let session: URLSession

    init() {
        memory.totalCostLimit = 160 << 20
        let configuration = URLSessionConfiguration.default
        configuration.urlCache = URLCache(memoryCapacity: 8 << 20, diskCapacity: 400 << 20)
        configuration.httpMaximumConnectionsPerHost = 4
        configuration.timeoutIntervalForRequest = 30
        configuration.httpAdditionalHeaders = ["User-Agent": "Yoruna/1.0 (iOS)"]
        session = URLSession(configuration: configuration)
    }

    private func key(_ url: URL, _ width: CGFloat) -> NSString { "\(Int(width))|\(url.absoluteString)" as NSString }

    func cached(_ url: URL, width: CGFloat) -> UIImage? { memory.object(forKey: key(url, width)) }

    func data(for url: URL) async throws -> Data {
        if url.isFileURL { return try Data(contentsOf: url) }
        var lastError: Error = URLError(.badServerResponse)
        for attempt in 0..<3 {
            if attempt > 0 { try await Task.sleep(for: .seconds(attempt)) }
            do {
                let (data, response) = try await session.data(for: url.pictureRequest)
                if (response as? HTTPURLResponse)?.statusCode == 200 { return data }
            } catch {
                try Task.checkCancellation()
                lastError = error
            }
        }
        throw lastError
    }

    /// `width` is in pixels.
    func image(for url: URL, width: CGFloat) async throws -> UIImage {
        if let image = cached(url, width: width) { return image }
        let data = try await data(for: url)
        let image = try await Task.detached(priority: .userInitiated) { try Self.decode(data, width: width) }.value
        memory.setObject(image, forKey: key(url, width), cost: Int(image.size.width * image.size.height * 4))
        return image
    }

    static func decode(_ data: Data, width: CGFloat) throws -> UIImage {
        guard
            let source = CGImageSourceCreateWithData(data as CFData, [kCGImageSourceShouldCache: false] as CFDictionary),
            let info = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any],
            let w = info[kCGImagePropertyPixelWidth] as? CGFloat,
            let h = info[kCGImagePropertyPixelHeight] as? CGFloat, w > 0
        else { throw URLError(.cannotDecodeContentData) }
        let scale = min(1, width / w)
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceShouldCacheImmediately: true,
            kCGImageSourceThumbnailMaxPixelSize: max(w, h) * scale,
        ]
        guard let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary) else {
            throw URLError(.cannotDecodeContentData)
        }
        return UIImage(cgImage: image)
    }
}

struct CoverImage: View {
    let url: URL?
    @State private var image: UIImage?

    var body: some View {
        Rectangle()
            .fill(.white.opacity(0.07))
            .aspectRatio(2 / 3, contentMode: .fit)
            .overlay {
                if let image {
                    Image(uiImage: image).resizable().scaledToFill().transition(.opacity)
                } else {
                    Image(systemName: "book.closed.fill").font(.title2).foregroundStyle(.white.opacity(0.25))
                }
            }
            .clipped()
            .task(id: url) {
                guard let url else { return }
                let loaded = try? await ImageStore.shared.image(for: url, width: 512)
                withAnimation(.easeOut(duration: 0.25)) { image = loaded }
            }
    }
}
