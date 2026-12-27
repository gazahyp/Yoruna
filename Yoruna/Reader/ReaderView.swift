import SwiftUI

struct ReaderView: View {
    @Environment(Library.self) private var library
    @Environment(AppSettings.self) private var settings
    @Environment(\.dismiss) private var dismiss

    let manga: Manga
    /// In reading order.
    let chapters: [Chapter]
    @State var chapter: Chapter

    @State private var pages: [URL] = []
    @State private var page = 0
    @State private var errorText: String?
    @State private var showsControls = true
    @State private var isAutoScrolling = false
    @State private var attempt = 0
    /// Set when the slider or an opened chapter moves the reader, so that it does not follow its own scrolling.
    @State private var jump: Int?

    private var index: Int? { chapters.firstIndex { $0.id == chapter.id } }
    private var previous: Chapter? { index.flatMap { $0 > 0 ? chapters[$0 - 1] : nil } }
    private var next: Chapter? { index.flatMap { $0 + 1 < chapters.count ? chapters[$0 + 1] : nil } }

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            content
            if showsControls { controls.transition(.opacity) }
        }
        .statusBarHidden(!showsControls)
        .persistentSystemOverlays(showsControls ? .automatic : .hidden)
        .task(id: "\(chapter.id)\(attempt)") { await load() }
        .onChange(of: page) { remember() }
        .onChange(of: settings.readingMode) {
            isAutoScrolling = false
            jump = page
        }
        .onChange(of: isAutoScrolling) { _, isOn in UIApplication.shared.isIdleTimerDisabled = isOn }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
    }

    @ViewBuilder private var content: some View {
        if let errorText {
            VStack(spacing: 14) {
                EmptyNote(icon: "wifi.exclamationmark", title: "Bab ini belum bisa dibuka", text: errorText)
                Button("Coba lagi") { attempt += 1 }.buttonStyle(.borderedProminent)
            }
        } else if pages.isEmpty {
            ProgressView()
        } else if settings.readingMode == .strip {
            StripReader(
                pages: pages,
                page: $page,
                jump: $jump,
                isAutoScrolling: $isAutoScrolling,
                speed: settings.scrollSpeed,
                onTap: toggleControls
            )
            .id(chapter.id)
            .ignoresSafeArea()
        } else {
            pager.id(chapter.id).ignoresSafeArea()
        }
    }

    private var pager: some View {
        TabView(selection: $page) {
            ForEach(Array(pages.enumerated()), id: \.offset) { index, url in
                ZoomablePage(url: url, onTap: toggleControls)
                    .environment(\.layoutDirection, .leftToRight)
                    .tag(index)
            }
        }
        .tabViewStyle(.page(indexDisplayMode: .never))
        .environment(\.layoutDirection, settings.readingMode == .rightToLeft ? .rightToLeft : .leftToRight)
    }

    private var controls: some View {
        VStack {
            HStack(spacing: 12) {
                RoundButton(icon: "xmark", label: "Tutup") { dismiss() }
                VStack(alignment: .leading, spacing: 2) {
                    Text(manga.title).font(.subheadline.bold()).lineLimit(1)
                    Text(chapter.name).font(.caption).foregroundStyle(.secondary).lineLimit(1)
                }
                Spacer(minLength: 0)
                modeMenu
            }
            .padding(10)
            .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 26, style: .continuous))
            Spacer()
            VStack(spacing: 8) {
                pageControls
                HStack {
                    Text(pages.isEmpty ? "" : "\(page + 1) dari \(pages.count)").font(.caption.monospacedDigit())
                    Spacer()
                    if settings.readingMode == .strip { autoScrollControls }
                }
                .padding(.horizontal, 6)
            }
            .padding(12)
            .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 26, style: .continuous))
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 6)
    }

    private var pageControls: some View {
        HStack(spacing: 10) {
            RoundButton(icon: "backward.end.fill", label: "Bab sebelumnya") { open(previous) }.disabled(previous == nil)
            if pages.count > 1 {
                Slider(
                    value: Binding(get: { Double(page) }, set: { move(to: Int($0.rounded())) }),
                    in: 0...Double(pages.count - 1)
                )
                .accessibilityLabel("Halaman")
            } else {
                Spacer()
            }
            RoundButton(icon: "forward.end.fill", label: "Bab berikutnya") { open(next) }.disabled(next == nil)
        }
    }

    private var modeMenu: some View {
        @Bindable var settings = settings
        return Menu {
            Picker("Cara baca", selection: $settings.readingMode) {
                ForEach(ReadingMode.allCases) { Text($0.name).tag($0) }
            }
        } label: {
            Image(systemName: "book.pages").frame(width: 40, height: 40)
        }
        .accessibilityLabel("Cara baca")
    }

    private var autoScrollControls: some View {
        HStack(spacing: 14) {
            Button { settings.scrollSpeed = max(30, settings.scrollSpeed - 30) } label: { Image(systemName: "tortoise.fill") }
                .accessibilityLabel("Lebih pelan")
            Button {
                isAutoScrolling.toggle()
                if isAutoScrolling { withAnimation { showsControls = false } }
            } label: {
                Label("Gulir otomatis", systemImage: isAutoScrolling ? "pause.fill" : "play.fill").font(.caption.bold())
            }
            Button { settings.scrollSpeed = min(600, settings.scrollSpeed + 30) } label: { Image(systemName: "hare.fill") }
                .accessibilityLabel("Lebih cepat")
        }
    }

    private func toggleControls() {
        withAnimation(.easeOut(duration: 0.2)) { showsControls.toggle() }
        if showsControls { isAutoScrolling = false }
    }

    private func move(to target: Int) {
        guard target != page else { return }
        page = target
        jump = target
    }

    private func open(_ target: Chapter?) {
        guard let target else { return }
        isAutoScrolling = false
        pages = []
        page = 0
        chapter = target
    }

    private func load() async {
        errorText = nil
        pages = []
        do {
            let loaded = try await library.pages(of: chapter, in: manga)
            if loaded.isEmpty { throw LibraryError.noImages(chapter.name) }
            let start = min(library.page(of: chapter, in: manga), loaded.count - 1)
            page = start
            jump = start
            pages = loaded
            remember()
        } catch {
            if Task.isCancelled { return }
            errorText = error.localizedDescription
        }
    }

    private func remember() {
        guard !pages.isEmpty else { return }
        library.remember(page: page, of: pages.count, chapter: chapter, manga: manga)
        guard settings.readingMode == .strip else { return }
        let width = UIScreen.main.bounds.width * UIScreen.main.scale
        for url in pages.dropFirst(page + 1).prefix(3) {
            Task(priority: .utility) { _ = try? await ImageStore.shared.image(for: url, width: width) }
        }
    }
}

private struct RoundButton: View {
    let icon: String
    let label: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: icon).frame(width: 40, height: 40).background(.white.opacity(0.1), in: Circle())
        }
        .buttonStyle(BouncyButtonStyle())
        .accessibilityLabel(label)
    }
}
