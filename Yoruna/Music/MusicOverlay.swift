import SwiftUI
import WebKit

/// The movable music icon with its small player, and the music page that slides over everything.
struct MusicOverlay: View {
    @Environment(MusicPlayer.self) private var music
    @Environment(AppSettings.self) private var settings
    @AppStorage("musicBubbleX") private var x = 1.0
    @AppStorage("musicBubbleY") private var y = 0.72
    @State private var drag: CGSize = .zero
    @State private var isDragged = false
    @State private var showsCard = false
    @State private var touches = 0

    private let size: CGFloat = 52
    private let gap: CGFloat = 10
    private let cardWidth: CGFloat = 300

    var body: some View {
        GeometryReader { area in
            let place = place(in: area.size)
            ZStack {
                if settings.showsMusicBubble, !music.isOpen {
                    if showsCard, !isDragged, let track = music.track {
                        card(track)
                            .position(cardPlace(next: place, in: area.size))
                            .transition(.scale(scale: 0.9).combined(with: .opacity))
                    }
                    bubble
                        .scaleEffect(isDragged ? 1.15 : 1)
                        .position(place)
                        .gesture(dragGesture(in: area.size))
                }
                if music.isStarted {
                    MusicPage()
                        .offset(y: music.isOpen ? 0 : area.size.height + 200)
                        .allowsHitTesting(music.isOpen)
                        .accessibilityHidden(!music.isOpen)
                        .animation(.spring(response: 0.4, dampingFraction: 0.9), value: music.isOpen)
                }
            }
        }
        .task(id: touches) {
            guard showsCard else { return }
            try? await Task.sleep(for: .seconds(7))
            if !Task.isCancelled { withAnimation(.easeOut) { showsCard = false } }
        }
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

    private func cardPlace(next place: CGPoint, in area: CGSize) -> CGPoint {
        let edge = cardWidth / 2 + gap
        return CGPoint(
            x: min(max(place.x, edge), max(area.width - edge, edge)),
            y: place.y > area.height / 2 ? place.y - 108 : place.y + 108
        )
    }

    private func dragGesture(in area: CGSize) -> some Gesture {
        DragGesture(minimumDistance: 6)
            .onChanged { value in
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

    private var bubble: some View {
        Button {
            if music.track == nil {
                music.open()
            } else {
                withAnimation(.bouncy) { showsCard.toggle() }
                touches += 1
            }
        } label: {
            bubbleFace
                .frame(width: size, height: size)
                .overlay { Circle().strokeBorder(.white.opacity(0.25)) }
                .shadow(color: .black.opacity(0.35), radius: 8, y: 3)
        }
        .buttonStyle(BouncyButtonStyle())
        .accessibilityLabel("Musik")
        .accessibilityIdentifier("ikon-musik")
    }

    private var bubbleFace: some View {
        ZStack {
            Circle().fill(.ultraThinMaterial)
            if let track = music.track {
                artwork(track).frame(width: size - 10, height: size - 10).clipShape(Circle())
                if !track.isPlaying {
                    Circle().fill(.black.opacity(0.45)).frame(width: size - 10, height: size - 10)
                    Image(systemName: "pause.fill")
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
    }

    private func artwork(_ track: MusicTrack) -> some View {
        AsyncImage(url: URL(string: track.artwork)) { image in
            image.resizable().scaledToFill()
        } placeholder: {
            Image(systemName: "music.note").foregroundStyle(settings.theme.primary)
        }
    }

    private func card(_ track: MusicTrack) -> some View {
        VStack(spacing: 10) {
            HStack(spacing: 12) {
                Button {
                    showsCard = false
                    music.open()
                } label: {
                    HStack(spacing: 12) {
                        artwork(track).frame(width: 46, height: 46).clipShape(RoundedRectangle(cornerRadius: 12))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(track.title).font(.subheadline.bold()).lineLimit(1)
                            Text(track.artist).font(.caption).foregroundStyle(.secondary).lineLimit(1)
                        }
                        Spacer(minLength: 0)
                    }
                }
                .buttonStyle(.plain)
                control("xmark", "Hentikan musik") {
                    showsCard = false
                    music.stop()
                }
            }
            ProgressView(value: track.progress)
            HStack(spacing: 24) {
                control("backward.fill", "Lagu sebelumnya") { music.previous() }
                control(track.isPlaying ? "pause.fill" : "play.fill", track.isPlaying ? "Jeda" : "Putar") { music.togglePlay() }
                    .font(.title2)
                control("forward.fill", "Lagu berikutnya") { music.next() }
            }
        }
        .padding(14)
        .frame(width: cardWidth)
        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 26, style: .continuous))
        .glassCard(26)
    }

    private func control(_ icon: String, _ label: String, action: @escaping () -> Void) -> some View {
        Button {
            touches += 1
            action()
        } label: {
            Image(systemName: icon).frame(width: 40, height: 32).contentShape(Rectangle())
        }
        .accessibilityLabel(label)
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

    func makeUIView(context: Context) -> WKWebView { view }
    func updateUIView(_ view: WKWebView, context: Context) {}
}
