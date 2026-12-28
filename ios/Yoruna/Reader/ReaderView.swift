import SwiftUI

struct ReaderView: View {
    @Environment(Library.self) private var library
    @Environment(AppSettings.self) private var settings
    @Environment(ReadingGoal.self) private var goal
    @Environment(MusicPlayer.self) private var music
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.dismiss) private var dismiss

    let manga: Manga
    /// In reading order.
    let chapters: [Chapter]
    @State var chapter: Chapter

    @State private var pages: [URL] = []
    @State private var page = 0
    @State private var problem: Error?
    @State private var showsControls = true
    @State private var isAutoScrolling = false
    @State private var attempt = 0
    @State private var translator = PageTranslator()
    @State private var note: String?
    @State private var eyeBreak = EyeBreak()
    /// Set when the slider or an opened chapter moves the reader, so that it does not follow its own scrolling.
    @State private var jump: Int?

    private var index: Int? { chapters.firstIndex { $0.id == chapter.id } }
    private var previous: Chapter? { index.flatMap { $0 > 0 ? chapters[$0 - 1] : nil } }
    private var next: Chapter? { index.flatMap { $0 + 1 < chapters.count ? chapters[$0 + 1] : nil } }

    private var options: PageTranslator.Options {
        PageTranslator.Options(
            engine: PageTranslator.hasPhoneEngine ? settings.translateEngine : .online,
            from: settings.translateFrom.isEmpty ? chapter.language : settings.translateFrom,
            to: settings.translateTo,
            textSize: settings.translateTextSize
        )
    }

    private var canTranslate: Bool { !PageTranslator.isSame(options.from, options.to) }

    private var decorator: PageDecorator? {
        guard canTranslate, settings.translatesPages else { return nil }
        return { [translator, options] image, url in
            await translator.translated(image, url: url, options: options)
        }
    }

    private var decoration: String { canTranslate && settings.translatesPages ? options.name : "" }

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            content
            nightLight
            if showsControls { controls.transition(.opacity) }
            if let note { NoteBanner(text: note).transition(.move(edge: .top).combined(with: .opacity)) }
        }
        .overlay { MusicOverlay(isInReader: true) }
        .translates(with: translator)
        .task(id: scenePhase) { await countTime() }
        .task(id: note) {
            guard note != nil, (try? await Task.sleep(for: .seconds(4))) != nil else { return }
            withAnimation { note = nil }
        }
        .onChange(of: translator.hasFailed) { _, hasFailed in
            guard hasFailed else { return }
            settings.translatesPages = false
            withAnimation {
                note = options.engine == .online
                    ? "Gagal menerjemahkan. Cek koneksimu."
                    : "Terjemahan gagal. Unduh bahasanya, lalu nyalakan lagi."
            }
        }
        .task(id: "\(decoration)|\(page)|\(pages.first?.absoluteString ?? "")") { await prepareAhead() }
        .onChange(of: decoration, initial: true) { tellAboutGoogle() }
        .statusBarHidden(!showsControls)
        .persistentSystemOverlays(showsControls ? .automatic : .hidden)
        .task(id: "\(chapter.id)\(attempt)") { await load() }
        .onChange(of: page) { remember() }
        .onChange(of: settings.readingMode) {
            isAutoScrolling = false
            jump = page
        }
        .onChange(of: isAutoScrolling) { _, isOn in UIApplication.shared.isIdleTimerDisabled = isOn }
        .onAppear { music.isReading = true }
        .onDisappear {
            music.isReading = false
            UIApplication.shared.isIdleTimerDisabled = false
        }
    }

    /// Above the pages and below the buttons.
    @ViewBuilder private var nightLight: some View {
        if settings.nightFilter != .off {
            TimelineView(.everyMinute) { timeline in
                if let color = settings.nightFilter.color(at: timeline.date) {
                    Rectangle().fill(color)
                }
            }
            .blendMode(.multiply)
            .ignoresSafeArea()
            .allowsHitTesting(false)
            .accessibilityHidden(true)
        }
    }

    @ViewBuilder private var content: some View {
        if let problem {
            VStack(spacing: 14) {
                EmptyNote(icon: "wifi.exclamationmark", title: "Bab ini belum bisa dibuka", text: problem.localizedDescription)
                ErrorButtons(
                    error: problem,
                    page: { await WebSites.shared.page(of: manga, chapter: chapter) },
                    onRetry: { attempt += 1 }
                )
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
                decorator: decorator,
                decoration: decoration,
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
                ZoomablePage(url: url, decorator: decorator, decoration: decoration, onTap: toggleControls)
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
                if canTranslate { translateButton }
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

    private var translateButton: some View {
        Button {
            translator.reset()
            settings.translatesPages.toggle()
        } label: {
            ZStack {
                if translator.isBusy {
                    ProgressView()
                } else {
                    Image(systemName: "character.bubble").symbolVariant(settings.translatesPages ? .fill : .none)
                }
            }
            .frame(width: 40, height: 40)
        }
        .accessibilityLabel(settings.translatesPages ? "Matikan terjemahan" : "Terjemahkan halaman")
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
        problem = nil
        pages = []
        do {
            let loaded = try await library.pages(of: chapter, in: manga, isSaving: settings.dataSaver.isOn)
            if loaded.isEmpty { throw LibraryError.noImages(chapter.name) }
            let start = min(library.page(of: chapter, in: manga), loaded.count - 1)
            page = start
            jump = start
            pages = loaded
            remember()
        } catch {
            if Task.isCancelled { return }
            problem = error
        }
    }

    /// Counts towards the daily goal while a chapter is on the screen.
    private func countTime() async {
        while scenePhase == .active, (try? await Task.sleep(for: .seconds(10))) != nil {
            guard !pages.isEmpty else { continue }
            if eyeBreak.tick(at: .now, everyMinutes: settings.eyeBreakMinutes) {
                withAnimation { note = "Istirahat sebentar: lihat yang jauh selama 20 detik" }
            }
            if goal.add(seconds: 10) {
                withAnimation { note = "Target baca hari ini tercapai!" }
            }
        }
    }

    /// Google gets the text of the pages, so the user hears that once.
    private func tellAboutGoogle() {
        guard !decoration.isEmpty, options.engine == .online, !settings.hasToldAboutGoogle else { return }
        settings.hasToldAboutGoogle = true
        withAnimation { note = "Halaman diterjemahkan Google, jadi teksnya dikirim ke sana. Bisa diganti di setelan." }
    }

    /// Translates the next pages, so that they are ready when the reader gets there.
    private func prepareAhead() async {
        guard let decorator = decoratorAhead, !pages.isEmpty else { return }
        // Someone who scrolls fast does not need every page on the way
        guard (try? await Task.sleep(for: .milliseconds(300))) != nil else { return }
        let factor: CGFloat = settings.readingMode == .strip ? 1 : 1.5
        let width = UIScreen.main.bounds.width * UIScreen.main.scale * factor
        for url in pages.dropFirst(page + 1).prefix(settings.translateAhead) {
            guard !Task.isCancelled else { return }
            // Goes on when the reader moves to the next page, since that is the page it works on
            await Task(priority: .utility) {
                guard let image = try? await ImageStore.shared.image(for: url, width: width) else { return }
                _ = await decorator(image, url)
            }.value
        }
    }

    private var decoratorAhead: PageDecorator? {
        guard canTranslate, settings.translatesPages, settings.translateAhead > 0 else { return nil }
        return { [translator, options] image, url in
            await translator.translated(image, url: url, options: options, isAhead: true)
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

private struct NoteBanner: View {
    let text: String

    var body: some View {
        Text(text)
            .font(.subheadline.bold())
            .multilineTextAlignment(.center)
            .padding(.horizontal, 18)
            .padding(.vertical, 12)
            .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
            .frame(maxHeight: .infinity, alignment: .top)
            .padding(.top, 72)
            .padding(.horizontal, 20)
            .allowsHitTesting(false)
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
