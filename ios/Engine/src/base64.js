// JavaScriptCore has no atob, and the HTML parser needs it while it loads: import this file first.
const LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

function atob(text) {
  let bits = 0
  let size = 0
  let out = ""
  for (const letter of text) {
    const n = LETTERS.indexOf(letter)
    if (n < 0) continue
    bits = ((bits << 6) | n) & 0xffffff
    size += 6
    if (size >= 8) {
      size -= 8
      out += String.fromCharCode((bits >> size) & 255)
    }
  }
  return out
}
globalThis.atob ??= atob

/** Text (UTF-8) out of base64, or "" when it is broken. */
export function decode(base64) {
  try {
    return decodeURIComponent(atob(base64).replace(/[^]/g, (c) => "%" + c.charCodeAt(0).toString(16).padStart(2, "0")))
  } catch {
    return ""
  }
}
