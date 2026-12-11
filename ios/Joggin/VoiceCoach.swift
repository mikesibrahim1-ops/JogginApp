import AVFoundation

/// Speaks the kilometre cues. Music is lowered (ducked) for as long as any cue is queued and
/// comes back up only after the last one ends, the same fix as Android V1.80.
final class VoiceCoach: NSObject, AVSpeechSynthesizerDelegate {
    private let synth = AVSpeechSynthesizer()
    private var pending = 0

    override init() {
        super.init()
        synth.delegate = self
    }

    /// The cue for finishing kilometre `km`.
    static func kmCue(_ s: AppStrings, km: Int, elapsedSec: Int64, splitSec: Int64) -> String {
        s.coachKmCue(km: km, total: s.spokenDuration(elapsedSec), split: s.spokenDuration(splitSec))
    }

    /// The kilometre crossed going from `prevM` to `newM` metres, or nil.
    static func kmCrossed(prevM: Double, newM: Double) -> Int? {
        let before = Int(prevM / 1000), after = Int(newM / 1000)
        return after > before && after >= 1 ? after : nil
    }

    func speak(_ text: String, language: AppLanguage) {
        if pending == 0 { activateSession() }
        pending += 1
        let u = AVSpeechUtterance(string: text)
        u.voice = AVSpeechSynthesisVoice(language: language.voiceCode) ?? AVSpeechSynthesisVoice(language: "en-GB")
        synth.speak(u)
    }

    func stop() {
        synth.stopSpeaking(at: .immediate)
        pending = 0
        deactivateSession()
    }

    func speechSynthesizer(_ s: AVSpeechSynthesizer, didFinish u: AVSpeechUtterance) { cueFinished() }
    func speechSynthesizer(_ s: AVSpeechSynthesizer, didCancel u: AVSpeechUtterance) { cueFinished() }

    private func cueFinished() {
        pending -= 1
        if pending <= 0 { pending = 0; deactivateSession() }
    }

    private func activateSession() {
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playback, mode: .voicePrompt, options: [.duckOthers, .interruptSpokenAudioAndMixWithOthers])
        try? session.setActive(true)
    }

    private func deactivateSession() {
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }
}
