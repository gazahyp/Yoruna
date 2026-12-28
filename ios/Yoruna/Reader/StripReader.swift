import SwiftUI
import UIKit

/// All pages of a chapter below each other, as one long strip.
struct StripReader: UIViewControllerRepresentable {
    let pages: [URL]
    @Binding var page: Int
    @Binding var jump: Int?
    @Binding var isAutoScrolling: Bool
    let speed: Double
    /// Changes the pages, and a name that tells when they have to change again.
    let decorator: PageDecorator?
    let decoration: String
    let onTap: () -> Void

    func makeUIViewController(context: Context) -> StripController {
        let controller = StripController(pages: pages)
        controller.pendingPage = jump
        controller.decorate(with: decorator, named: decoration)
        return controller
    }

    func updateUIViewController(_ controller: StripController, context: Context) {
        controller.onPage = { if page != $0 { page = $0 } }
        controller.onTap = onTap
        controller.onEnd = { isAutoScrolling = false }
        controller.speed = speed
        controller.decorate(with: decorator, named: decoration)
        controller.setAutoScrolling(isAutoScrolling)
        if let target = jump {
            controller.go(to: target)
            DispatchQueue.main.async { jump = nil }
        }
    }

    static func dismantleUIViewController(_ controller: StripController, coordinator: ()) {
        controller.setAutoScrolling(false)
    }
}

final class StripController: UIViewController, UITableViewDataSource, UITableViewDelegate {
    var onPage: (Int) -> Void = { _ in }
    var onTap: () -> Void = {}
    var onEnd: () -> Void = {}
    var speed = 90.0
    var pendingPage: Int?

    private let pages: [URL]
    private let table = UITableView()
    /// Height divided by width, known once a page is loaded.
    private var ratios: [Int: CGFloat] = [:]
    private var link: CADisplayLink?
    private var remainder = 0.0
    private var decorator: PageDecorator?
    private var decoration = ""

    init(pages: [URL]) {
        self.pages = pages
        super.init(nibName: nil, bundle: nil)
    }

    @available(*, unavailable) required init?(coder: NSCoder) { fatalError() }

    override func viewDidLoad() {
        super.viewDidLoad()
        table.frame = view.bounds
        table.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        table.dataSource = self
        table.delegate = self
        table.separatorStyle = .none
        table.backgroundColor = .black
        table.contentInsetAdjustmentBehavior = .never
        table.showsVerticalScrollIndicator = false
        table.estimatedRowHeight = 0
        table.register(StripCell.self, forCellReuseIdentifier: "page")
        table.addGestureRecognizer(UITapGestureRecognizer(target: self, action: #selector(tapped)))
        view.addSubview(table)
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        if let page = pendingPage, table.bounds.height > 0 {
            pendingPage = nil
            scroll(to: page)
        }
    }

    override func viewWillTransition(to size: CGSize, with coordinator: UIViewControllerTransitionCoordinator) {
        let page = currentPage
        super.viewWillTransition(to: size, with: coordinator)
        coordinator.animate { _ in
            self.table.reloadData()
            if let page { self.scroll(to: page) }
        }
    }

    @objc private func tapped() { onTap() }

    private var currentPage: Int? {
        // The last page is the current one at the very end, even when it is short
        if table.contentSize.height > 0, table.contentOffset.y >= table.contentSize.height - table.bounds.height - 2 {
            return pages.count - 1
        }
        return table.indexPathForRow(at: CGPoint(x: 1, y: table.contentOffset.y + table.bounds.height * 0.35))?.row
    }

    func decorate(with decorator: PageDecorator?, named name: String) {
        guard name != decoration else { return }
        decoration = name
        self.decorator = decorator
        if isViewLoaded { table.reloadData() }
    }

    func go(to page: Int) {
        guard isViewLoaded, table.bounds.height > 0, pendingPage == nil else {
            pendingPage = page
            return
        }
        scroll(to: page)
    }

    private func scroll(to page: Int) {
        guard pages.indices.contains(page) else { return }
        table.layoutIfNeeded()
        table.scrollToRow(at: IndexPath(row: page, section: 0), at: .top, animated: false)
    }

    func setAutoScrolling(_ isOn: Bool) {
        guard isOn != (link != nil) else { return }
        link?.invalidate()
        link = nil
        guard isOn else { return }
        remainder = 0
        link = CADisplayLink(target: self, selector: #selector(step))
        link?.add(to: .main, forMode: .common)
    }

    @objc private func step(_ link: CADisplayLink) {
        guard !table.isDragging, !table.isDecelerating else { return }
        let end = table.contentSize.height - table.bounds.height
        guard table.contentOffset.y < end else {
            onEnd()
            return
        }
        // The table rounds to pixels, so slow speeds would never move without the rest
        remainder += speed * (link.targetTimestamp - link.timestamp)
        let pixel = 1 / max(view.traitCollection.displayScale, 1)
        let distance = (remainder / pixel).rounded(.down) * pixel
        guard distance > 0 else { return }
        remainder -= distance
        table.contentOffset.y = min(end, table.contentOffset.y + distance)
    }

    func scrollViewDidScroll(_ scrollView: UIScrollView) {
        guard pendingPage == nil, let page = currentPage else { return }
        DispatchQueue.main.async { self.onPage(page) }
    }

    func tableView(_ tableView: UITableView, numberOfRowsInSection section: Int) -> Int { pages.count }

    func tableView(_ tableView: UITableView, heightForRowAt indexPath: IndexPath) -> CGFloat {
        (tableView.bounds.width * (ratios[indexPath.row] ?? 1.45)).rounded()
    }

    func tableView(_ tableView: UITableView, cellForRowAt indexPath: IndexPath) -> UITableViewCell {
        let cell = tableView.dequeueReusableCell(withIdentifier: "page", for: indexPath) as! StripCell
        let width = max(tableView.bounds.width, 1) * max(view.traitCollection.displayScale, 1)
        cell.show(pages[indexPath.row], width: width, decorator: decorator) { [weak self] image in
            self?.setRatio(image.size.height / image.size.width, row: indexPath.row)
        }
        return cell
    }

    private func setRatio(_ ratio: CGFloat, row: Int) {
        guard abs((ratios[row] ?? 1.45) - ratio) > 0.001 else { return }
        let old = table.rectForRow(at: IndexPath(row: row, section: 0))
        ratios[row] = ratio
        let isAbove = old.maxY <= table.contentOffset.y + 1
        let offset = table.contentOffset.y
        UIView.performWithoutAnimation {
            table.beginUpdates()
            table.endUpdates()
            table.layoutIfNeeded()
            // A page above the screen that grows must not push the page that is being read
            if isAbove { table.contentOffset.y = offset + (table.bounds.width * ratio).rounded() - old.height }
        }
    }
}

private final class StripCell: UITableViewCell {
    private let picture = UIImageView()
    private let spinner = UIActivityIndicatorView(style: .medium)
    private let retry = UIButton(type: .system)
    private var task: Task<Void, Never>?
    private var reload: () -> Void = {}

    override init(style: UITableViewCell.CellStyle, reuseIdentifier: String?) {
        super.init(style: style, reuseIdentifier: reuseIdentifier)
        backgroundColor = .black
        selectionStyle = .none
        picture.contentMode = .scaleToFill
        retry.setTitle("Muat ulang halaman", for: .normal)
        retry.addAction(UIAction { [weak self] _ in self?.reload() }, for: .touchUpInside)
        contentView.addSubview(picture)
        contentView.addSubview(spinner)
        contentView.addSubview(retry)
    }

    @available(*, unavailable) required init?(coder: NSCoder) { fatalError() }

    override func layoutSubviews() {
        super.layoutSubviews()
        picture.frame = contentView.bounds
        let center = CGPoint(x: contentView.bounds.midX, y: contentView.bounds.midY)
        spinner.center = center
        retry.bounds.size = CGSize(width: 220, height: 48)
        retry.center = center
    }

    override func prepareForReuse() {
        super.prepareForReuse()
        task?.cancel()
        picture.image = nil
    }

    func show(_ url: URL, width: CGFloat, decorator: PageDecorator?, onLoad: @escaping (UIImage) -> Void) {
        reload = { [weak self] in self?.show(url, width: width, decorator: decorator, onLoad: onLoad) }
        retry.isHidden = true
        task?.cancel()
        let known = ImageStore.shared.cached(url, width: width)
        if let known {
            picture.image = known
            spinner.stopAnimating()
            DispatchQueue.main.async { onLoad(known) }
            if decorator == nil { return }
        } else {
            spinner.startAnimating()
        }
        task = Task { @MainActor [weak self] in
            var image = known
            if image == nil {
                image = try? await ImageStore.shared.image(for: url, width: width)
                guard !Task.isCancelled, let self else { return }
                self.spinner.stopAnimating()
                self.picture.image = image
                self.retry.isHidden = image != nil
                if let image { onLoad(image) }
            }
            guard let original = image, let decorated = await decorator?(original, url), !Task.isCancelled else { return }
            self?.picture.image = decorated
        }
    }
}
