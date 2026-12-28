import SwiftUI
import WebKit

/// The movable music icon, which grows into a small player, and the music page that slides over everything.
struct MusicOverlay: View {
    @Environment(MusicPlayer.self) private var music
    @Environment(AppSettings.self) private var settings
    /// Above the reader instead of above the rest of the app.
    var isInReader = false
    @AppStorage("musicBubbleX") private var x = 1.0
    @AppStorage("musicBubbleY") private var y = 0.72
    @State private var drag: CGSize = .zero
    @State private var isDragged = false
    @State private var isResting = false
    @State private var showsCard = false
    @State private var showsTimer = false
    /// Changes with every touch, which keeps the card up a while longer.
    @State private var touches = 0

    private let size: CGFloat = 50
    private let gap: CGFloat = 8
    private let artSize: CGFloat = 40
    private let cardWidth: CGFloat = 284

    private var cardHeight: CGFloat {
        if showsTimer { return 118 + 66 }
        return music.showsLyrics ? 118 + 92 : 118
    }

    /// There is only one page. The reader borrows it while it is open, so that a song goes on when a comic opens.
    private var showsPage: Bool {
        let isBorrowed = music.isReading && music.isOpen
        return isInReader ? isBorrowed : music.isStarted && !isBorrowed
    }

    private static let grow = Animation.spring(response: 0.38, dampingFraction: 0.74)

    var body: some View {
        GeometryReader { area in
            ZStack {
                if settings.showsMusicBubble, !music.isOpen, isInReader == music.isReading {
                    bubble
                        .scaleEffect(isDragged ? 1.15 : 1)
                        .opacity(isResting ? (hidingShift == 0 ? 0.35 : 0.85) : 1)
                        .offset(x: isResting ? hidingShift : 0)
                        .position(showsCard ? cardPlace(in: area.size) : place(in: area.size))
                        .gesture(dragGesture(in: area.size))
                }
                if showsPage {
                    MusicPage()
                        .offset(y: music.isOpen ? 0 : area.size.height + 200)
                        .allowsHitTesting(music.isOpen)
                        .accessibilityHidden(!music.isOpen)
                        .animation(.spring(response: 0.4, dampingFraction: 0.9), value: music.isOpen)
                }
            }
        }
        .task(id: CardState(touches: touches, isShown: showsCard, isReading: music.showsLyrics)) {
            // Lyrics are there to stay and read
            guard showsCard, !music.showsLyrics else { return }
            try? await Task.sleep(for: .seconds(7))
            if !Task.isCancelled { setCard(false) }
        }
        .task(id: showsCard || isDragged) {
            withAnimation(.spring(response: 0.35, dampingFraction: 0.7)) { isResting = false }
            guard !showsCard, !isDragged else { return }
            try? await Task.sleep(for: .seconds(4))
            if !Task.isCancelled { withAnimation(.spring(response: 0.7, dampingFraction: 0.75)) { isResting = true } }
        }
        .onChange(of: music.track == nil) { _, isGone in if isGone { setCard(false) } }
    }

    private struct CardState: Equatable {
        let touches: Int
        let isShown: Bool
        let isReading: Bool
    }

    private func setCard(_ isShown: Bool) {
        withAnimation(Self.grow) {
            showsCard = isShown
            if !isShown { showsTimer = false }
        }
    }

    /// At rest the icon makes room for the page: at the side of the screen it hides, elsewhere it only fades.
    private var hidingShift: CGFloat {
        if x <= 0.12 { return -(gap + size * 0.55) }
        return x >= 0.88 ? gap + size * 0.55 : 0
    }

    /// Room the icon can move in, above the tab bar.
    private func room(in area: CGSize) -> CGSize {
        CGSize(width: max(area.width - size - gap * 2, 1), height: max(area.height - size - gap * 2 - 50, 1))
    }

    private func place(in area: CGSize) -> CGPoint {
        let room = room(in: area)
        let left = min(max(x * room.width + drag.width, 0), room.width)
        let top = min(max(y * room.height + drag.height, 0), room.height)
        return CGPoint(x: left + gap + size / 2, y: top + gap + size / 2)
    }

    private func cardPlace(in area: CGSize) -> CGPoint {
        let place = place(in: area)
        let side = cardWidth / 2 + gap
        let end = cardHeight / 2 + gap
        return CGPoint(
            x: min(max(place.x, side), max(area.width - side, side)),
            y: min(max(place.y, end), max(area.height - end - 50, end))
        )
    }

    private func dragGesture(in area: CGSize) -> some Gesture {
        DragGesture(minimumDistance: 6)
            .onChanged { value in
                if showsCard { setCard(false) }
                if !isDragged { withAnimation(.bouncy) { isDragged = true } }
                drag = value.translation
            }
            .onEnded { _ in
                let place = place(in: area)
                let room = room(in: area)
                x = (place.x - gap - size / 2) / room.width
                y = (place.y - gap - size / 2) / room.height
                drag = .zero
                withAnimation(.bouncy) { isDragged = false }
            }
    }

    /// The icon and the card are one shape. The picture of the song stays and only moves a little.
    private var bubble: some View {
        let shape = RoundedRectangle(cornerRadius: size / 2, style: .continuous)
        return ZStack(alignment: .topLeading) {
            if let track = music.track {
                if showsCard {
                    card(track).frame(width: cardWidth, height: cardHeight, alignment: .top).transition(.opacity)
                }
                artwork(track)
                    .frame(width: artSize, height: artSize)
                    .clipShape(RoundedRectangle(cornerRadius: showsCard ? 11 : artSize / 2, style: .continuous))
                    .offset(x: showsCard ? 9 : 5, y: showsCard ? 9 : 5)
                    .onTapGesture { setCard(false) }
                    .allowsHitTesting(showsCard)
                    .accessibilityHidden(true)
            }
            if !showsCard { icon.transition(.opacity) }
        }
        .frame(
            width: showsCard ? cardWidth : size,
            height: showsCard ? cardHeight : size,
            alignment: .topLeading
        )
        .background(.regularMaterial, in: shape)
        .clipShape(shape)
        .overlay { shape.strokeBorder(.white.opacity(0.22)) }
        .shadow(color: .black.opacity(0.35), radius: 8, y: 3)
    }

    private var icon: some View {
        Button {
            if music.track == nil { music.open() } else { setCard(true) }
        } label: {
            ZStack {
                if let track = music.track {
                    if !track.isPlaying {
                        Circle().fill(.black.opacity(0.45)).frame(width: artSize, height: artSize)
                        Image(systemName: "pause.fill").foregroundStyle(.white)
                    }
                    Circle()
                        .trim(from: 0, to: track.progress)
                        .stroke(settings.theme.primary, style: StrokeStyle(lineWidth: 2.5, lineCap: .round))
                        .rotationEffect(.degrees(-90))
                        .padding(2)
                } else {
                    Image(systemName: "music.note").font(.title3.bold()).foregroundStyle(settings.theme.primary)
                }
            }
            .frame(width: size, height: size)
            .contentShape(Circle())
        }
        .buttonStyle(BouncyButtonStyle())
        .accessibilityLabel("Musik")
        .accessibilityIdentifier("ikon-musik")
    }

    private func artwork(_ track: MusicTrack) -> some View {
        AsyncImage(url: URL(string: track.artwork)) { image in
            image.resizable().scaledToFill()
        } placeholder: {
            ZStack {
                Rectangle().fill(.white.opacity(0.1))
                Image(systemName: "music.note").foregroundStyle(settings.theme.primary)
            }
        }
    }

    private func card(_ track: MusicTrack) -> some View {
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                Button {
                    setCard(false)
                    music.open()
                } label: {
                    VStack(alignment: .leading, spacing: 1) {
                        Text(track.title).font(.subheadline.bold()).lineLimit(1)
                        Text(track.artist).font(.caption).foregroundStyle(.secondary).lineLimit(1)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                control("moon", "Timer tidur", isOn: music.sleepTimer != nil) {
                    withAnimation(Self.grow) { showsTimer.toggle() }
                }
                control("xmark", "Hentikan musik") {
                    setCard(false)
                    music.stop()
                }
            }
            .font(.footnote)
            .frame(height: artSize)
            .padding(.leading, 9 + artSize + 10)
            .padding(.trailing, 6)
            .padding(.top, 9)
            ProgressView(value: track.progress).padding(.horizontal, 12).padding(.top, 6)
            // Five places of the same width, so that the play button is exactly in the middle
            HStack(spacing: 0) {
                control(music.isRepeating ? "repeat.1" : "repeat", "Ulangi lagu ini", isOn: music.isRepeating) {
                    music.isRepeating.toggle()
                }
                .frame(maxWidth: .infinity)
                control("backward.fill", "Lagu sebelumnya") { music.previous() }.frame(maxWidth: .infinity)
                playButton(track).frame(maxWidth: .infinity)
                control("forward.fill", "Lagu berikutnya") { music.next() }.frame(maxWidth: .infinity)
                control("quote.bubble", "Lirik", isOn: music.showsLyrics) {
                    withAnimation(Self.grow) {
                        showsTimer = false
                        music.showsLyrics.toggle()
                    }
                }
                .frame(maxWidth: .infinity)
            }
            .padding(.horizontal, 6)
            .frame(height: 58)
            if showsTimer {
                SleepPanel { touches += 1 }.padding(.horizontal, 12)
            } else if music.showsLyrics {
                LyricsPanel(track: track).padding(.horizontal, 14).padding(.bottom, 10)
            }
        }
    }

    private func playButton(_ track: MusicTrack) -> some View {
        Button {
            touches += 1
            music.togglePlay()
        } label: {
            Image(systemName: track.isPlaying ? "pause.fill" : "play.fill")
                .font(.title3)
                .foregroundStyle(settings.theme.background)
                .frame(width: 44, height: 44)
                .background(settings.theme.primary, in: Circle())
                .contentShape(Circle())
        }
        .buttonStyle(BouncyButtonStyle())
        .accessibilityLabel(track.isPlaying ? "Jeda" : "Putar")
    }

    private func control(
        _ icon: String,
        _ label: String,
        isOn: Bool? = nil,
        action: @escaping () -> Void
    ) -> some View {
        Button {
            touches += 1
            action()
        } label: {
            Image(systemName: icon)
                .symbolVariant(isOn == true ? .fill : .none)
                .foregroundStyle(isOn == false ? AnyShapeStyle(.secondary) : AnyShapeStyle(settings.theme.primary))
                .frame(width: 32, height: 36)
                .contentShape(Rectangle())
        }
        .buttonStyle(BouncyButtonStyle())
        .accessibilityLabel(label)
        .accessibilityAddTraits(isOn == true ? .isSelected : [])
    }
}

private struct SleepPanel: View {
    @Environment(MusicPlayer.self) private var music
    @Environment(AppSettings.self) private var settings
    let onTouch: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            TimelineView(.periodic(from: .now, by: 1)) { context in
                Text(state(at: context.date)).font(.caption).foregroundStyle(.secondary)
            }
            HStack(spacing: 6) {
                ForEach([15, 30, 45, 60], id: \.self) { minutes in
                    choice("\(minutes)", "\(minutes) menit", isOn: isAfter(minutes)) { music.sleep(after: minutes) }
                }
                choice("Lagu ini", "Setelah lagu ini", isOn: isAfterSong) { music.sleepAfterSong() }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func state(at now: Date) -> String {
        switch music.sleepTimer {
        case nil: "Hentikan musik setelah berapa menit"
        case .after(_, let end): "Berhenti \(SleepTimer.minutesLeft(until: end, now: now)) menit lagi"
        case .endOfSong: "Berhenti setelah lagu ini"
        }
    }

    private func isAfter(_ minutes: Int) -> Bool {
        if case .after(minutes, _) = music.sleepTimer { return true }
        return false
    }

    private var isAfterSong: Bool {
        if case .endOfSong = music.sleepTimer { return true }
        return false
    }

    private func choice(_ text: String, _ label: String, isOn: Bool, action: @escaping () -> Void) -> some View {
        Button {
            onTouch()
            if isOn { music.sleepTimer = nil } else { action() }
        } label: {
            Text(text)
                .font(.footnote.weight(.semibold))
                .foregroundStyle(isOn ? settings.theme.background : .white)
                .lineLimit(1)
                .frame(maxWidth: .infinity)
                .frame(height: 32)
                .background(isOn ? settings.theme.primary : .white.opacity(0.12), in: Capsule())
        }
        .buttonStyle(BouncyButtonStyle())
        .accessibilityLabel(label)
        .accessibilityAddTraits(isOn ? .isSelected : [])
    }
}

private struct LyricsPanel: View {
    @Environment(MusicPlayer.self) private var music
    let track: MusicTrack

    var body: some View {
        Group {
            switch music.lyrics {
            case .loading: note("Mencari di lrclib.net…")
            case .missing: note("Lirik lagu ini belum ada")
            case .failed: Button { music.loadLyrics() } label: { note("Lirik gagal dimuat. Ketuk untuk coba lagi.") }
            case .ready(let lyrics): LyricLines(lyrics: lyrics, track: track)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .task(id: track.lyricsKey) { music.loadLyrics() }
    }

    private func note(_ text: String) -> some View {
        Text(text).font(.caption).foregroundStyle(.secondary).multilineTextAlignment(.center)
    }
}

private struct LyricLines: View {
    let lyrics: Lyrics
    let track: MusicTrack
    /// When `track` was read. The page tells its position once a second, which is too coarse for singing along.
    @State private var readAt = Date.now
    @State private var current: Int?

    var body: some View {
        ScrollViewReader { scroll in
            ScrollView(showsIndicators: false) {
                LazyVStack(spacing: 6) {
                    ForEach(Array(lyrics.lines.enumerated()), id: \.offset) { index, line in
                        Text(line.text)
                            .font(.subheadline.weight(index == current ? .bold : .regular))
                            .foregroundStyle(index == current || !lyrics.isSynced ? .primary : .tertiary)
                            .multilineTextAlignment(.center)
                            .frame(maxWidth: .infinity)
                            .id(index)
                    }
                }
            }
            .onChange(of: current, initial: true) {
                guard let current else { return }
                withAnimation(.easeOut(duration: 0.3)) { scroll.scrollTo(current, anchor: .center) }
            }
        }
        .onChange(of: track, initial: true) { readAt = .now }
        .task(id: track) {
            while !Task.isCancelled {
                let passed = track.isPlaying ? Date.now.timeIntervalSince(readAt) : 0
                let line = lyrics.line(at: track.position + passed)
                if line != current { current = line }
                try? await Task.sleep(for: .milliseconds(200))
            }
        }
    }
}
private struct MusicPage: View {
    @Environment(MusicPlayer.self) private var music

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 8) {
                button("chevron.down", "Tutup musik") { music.close() }
                Text("Musik").font(.headline)
                Spacer()
                button("chevron.backward", "Kembali") { music.goBack() }
                button("house.fill", "Beranda musik") { music.goHome() }
                button("arrow.clockwise", "Muat ulang") { music.retry() }
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 4)
            ZStack {
                WebPage(view: music.webView)
                if let error = music.errorText {
                    ThemeBackground()
                    VStack(spacing: 14) {
                        EmptyNote(icon: "wifi.exclamationmark", title: "Musik belum bisa dibuka", text: error)
                        Button("Coba lagi") { music.retry() }.buttonStyle(.borderedProminent)
                    }
                } else if music.isLoading {
                    ProgressView().padding(20).background(.ultraThinMaterial, in: Circle())
                }
            }
        }
        .background { ThemeBackground() }
    }

    private func button(_ icon: String, _ label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) { Image(systemName: icon).frame(width: 42, height: 42) }.accessibilityLabel(label)
    }
}

private struct WebPage: UIViewRepresentable {
    let view: WKWebView

    func makeUIView(context: Context) -> Holder { Holder(page: view) }
    func updateUIView(_ holder: Holder, context: Context) {}

    /// Takes the page when it comes on the screen, since the app and the reader take turns with it.
    final class Holder: UIView {
        private let page: WKWebView

        init(page: WKWebView) {
            self.page = page
            super.init(frame: .zero)
        }

        @available(*, unavailable) required init?(coder: NSCoder) { fatalError("Not made from a file") }

        override func didMoveToWindow() {
            super.didMoveToWindow()
            guard window != nil, page.superview !== self else { return }
            page.frame = bounds
            page.autoresizingMask = [.flexibleWidth, .flexibleHeight]
            addSubview(page)
        }
    }
}
