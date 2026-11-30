import AVFoundation

/// 底部 Tab 栏中间的「听日历」播放器（对应 Android `ui/TabAudio.kt`）。
///
/// 官方是音频节目流；复刻版没有版权音频，这里用系统 TTS 朗读当日农历/宜忌作为等价功能：
/// 点一下开始，再点一下停止；播放中按钮切成暂停图标。天气页的「语音播报」复用同一套引擎。
@MainActor
final class TabAudio: NSObject, ObservableObject {
    static let shared = TabAudio()

    @Published private(set) var playing = false

    private let synthesizer = AVSpeechSynthesizer()
    private var configured = false

    private override init() {
        super.init()
        synthesizer.delegate = self
    }

    /// 朗读 / 停止切换。
    func toggle(_ text: String) {
        if playing {
            stop()
        } else {
            speak(text)
        }
    }

    func speak(_ text: String) {
        guard !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return }
        configureIfNeeded()
        if synthesizer.isSpeaking {
            synthesizer.stopSpeaking(at: .immediate)
        }
        let utterance = AVSpeechUtterance(string: text)
        utterance.voice = AVSpeechSynthesisVoice(language: "zh-CN")
        utterance.rate = AVSpeechUtteranceDefaultSpeechRate
        playing = true
        synthesizer.speak(utterance)
    }

    func stop() {
        if synthesizer.isSpeaking {
            synthesizer.stopSpeaking(at: .immediate)
        }
        playing = false
    }

    /// 语音播报使用播放通道，静音键打开时也能朗读（与 TTS 收听场景一致）。
    private func configureIfNeeded() {
        guard !configured else { return }
        configured = true
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playback, mode: .spokenAudio, options: [.duckOthers])
        try? session.setActive(true)
    }
}

extension TabAudio: AVSpeechSynthesizerDelegate {
    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) {
        Task { @MainActor in self.playing = false }
    }

    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didCancel utterance: AVSpeechUtterance) {
        Task { @MainActor in self.playing = false }
    }

    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didStart utterance: AVSpeechUtterance) {
        Task { @MainActor in self.playing = true }
    }
}

/// 底部「听日历」的服务端等价文本：农历 + 宜 + 忌（与 Android 根容器逐字一致）。
enum TabAudioText {
    static func today(_ date: SolarDate) -> String {
        let detail = AlmanacRepository.shared.detailOf(date)
        return "农历\(detail.day.lunarDisplay)。宜\(detail.yi.joined(separator: "，"))。忌\(detail.ji.joined(separator: "，"))。"
    }
}
