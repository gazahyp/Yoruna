import SwiftUI
import UIKit

/// One page that can be pinched or double tapped to look closer.
struct ZoomablePage: View {
    let url: URL
    let decorator: PageDecorator?
    let decoration: String
    let onTap: () -> Void
    @State private var image: UIImage?
    @State private var hasFailed = false
    @State private var attempt = 0

    var body: some View {
        ZStack {
            if let image {
                ZoomView(image: image, onTap: onTap)
            } else {
                Color.black.contentShape(Rectangle()).onTapGesture(perform: onTap)
                if hasFailed {
                    Button("Muat ulang halaman") { attempt += 1 }.buttonStyle(.bordered)
                } else {
                    ProgressView()
                }
            }
        }
        .task(id: "\(attempt)\(decoration)") {
            hasFailed = false
            let width = UIScreen.main.bounds.width * UIScreen.main.scale * 1.5
            image = try? await ImageStore.shared.image(for: url, width: width)
            hasFailed = image == nil && !Task.isCancelled
            guard let original = image, let decorated = await decorator?(original, url), !Task.isCancelled else { return }
            image = decorated
        }
    }
}

private struct ZoomView: UIViewRepresentable {
    let image: UIImage
    let onTap: () -> Void

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> UIScrollView {
        let scroll = UIScrollView()
        scroll.maximumZoomScale = 4
        scroll.showsVerticalScrollIndicator = false
        scroll.showsHorizontalScrollIndicator = false
        scroll.contentInsetAdjustmentBehavior = .never
        scroll.delegate = context.coordinator
        let picture = context.coordinator.picture
        picture.contentMode = .scaleAspectFit
        picture.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        picture.frame = scroll.bounds
        scroll.addSubview(picture)
        let double = UITapGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.doubleTapped))
        double.numberOfTapsRequired = 2
        let single = UITapGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.tapped))
        single.require(toFail: double)
        scroll.addGestureRecognizer(double)
        scroll.addGestureRecognizer(single)
        return scroll
    }

    func updateUIView(_ scroll: UIScrollView, context: Context) {
        context.coordinator.picture.image = image
        context.coordinator.onTap = onTap
    }

    final class Coordinator: NSObject, UIScrollViewDelegate {
        let picture = UIImageView()
        var onTap: () -> Void = {}

        func viewForZooming(in scrollView: UIScrollView) -> UIView? { picture }

        @objc func tapped() { onTap() }

        @objc func doubleTapped(_ gesture: UITapGestureRecognizer) {
            guard let scroll = gesture.view as? UIScrollView else { return }
            if scroll.zoomScale > 1 {
                scroll.setZoomScale(1, animated: true)
                return
            }
            let point = gesture.location(in: picture)
            let size = CGSize(width: scroll.bounds.width / 2.5, height: scroll.bounds.height / 2.5)
            let origin = CGPoint(x: point.x - size.width / 2, y: point.y - size.height / 2)
            scroll.zoom(to: CGRect(origin: origin, size: size), animated: true)
        }
    }
}
