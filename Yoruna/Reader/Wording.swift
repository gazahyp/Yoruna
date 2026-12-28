import Foundation

/// Makes translations sound like people who talk in a comic, and not like a letter from an office.
enum Wording {
    /// Things that belong to someone: "kaki saya" is "kakiku".
    private static let owner = #"\b(kaki|tangan|mata|kepala|wajah|rambut|tubuh|hati|hidup|nama|rumah|kamar|teman|sahabat|"#
        + #"pacar|kekasih|ibu|ayah|kakak|adik|anak|putra|putri|suami|istri|keluarga|senior|guru|murid|mobil|perasaan|"#
        + #"pikiran|pekerjaan|impian|masalah) (saya|Anda)\b(?! (dan|atau)\b)"#

    static func polish(_ source: String, _ translation: String, to target: String) -> String {
        // Breathing has no translation, but there is a Spanish word that looks like it
        if source.hasMatch(of: #"^\W*h+a+[hn]+\W*$"#, ignoringCase: true) { return source }
        var text = translation.trimmingCharacters(in: .whitespacesAndNewlines)
        // The translator on the phone puts a space before "..." and "?!"
        if ["id", "en"].contains(target) { text = text.replacing(pattern: #"\s+(?=(\.\.|[!?,.](\W|$)))"#, with: "") }
        if source.hasMatch(of: #"씨|さん|[A-Za-z]-(san|ssi)\b"#, ignoringCase: true) {
            // The words for these say nothing about being a man or a woman, but the translator picks one
            switch target {
            case "id": text = text.replacing(pattern: #"\b(Tuan|Pak|Bapak|Nona|Nyonya)\s+(?=\p{Lu})"#, with: "")
            case "en": text = text.replacing(pattern: #"\b(Mr|Mrs|Ms|Miss)\b\.?\s+(?=\p{Lu})"#, with: "")
            default: break
            }
        }
        guard target == "id" else { return text }
        // "Anda" always has a capital letter, so that is no sign of the start of a sentence
        text = text
            .replacing(pattern: owner, ignoringCase: true) { found in
                found[1] + (found[2].lowercased() == "saya" ? "ku" : "mu")
            }
            .replacing(pattern: #"(?<=[\p{L}\d,] )Anda\b"#, with: "kamu")
            .replacing(pattern: #"\b(Anda|ANDA)\b"#) { found in inCase(of: found[0], "kamu") }
            .replacing(pattern: #"\b([Ss]aya|SAYA)\b"#) { found in inCase(of: found[0], "aku") }
        // A surprised "eh?" is taken for a greeting
        if source.hasMatch(of: #"^\W*eh\b"#, ignoringCase: true) {
            text = text.replacing(pattern: #"\b(Hai|HAI)\b"#) { found in inCase(of: found[0], "hah") }
        }
        return text
    }

    /// Capital letters stay where they were at the start of a sentence or in a loud word.
    private static func inCase(of old: String, _ word: String) -> String {
        if old == old.uppercased() { return word.uppercased() }
        return old.first?.isUppercase == true ? word.prefix(1).uppercased() + word.dropFirst() : word
    }
}
