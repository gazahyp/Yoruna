// Addresses and requests. JavaScriptCore has no URL, fetch or timers, so the app gives us only `nativeFetch`.

const SHAPE = /^([a-z][a-z0-9+.-]*:)\/\/([^/?#]*)([^?#]*)(\?[^#]*)?(#.*)?$/i

export function split(url) {
  const m = SHAPE.exec(url)
  if (!m) return null
  return { scheme: m[1].toLowerCase(), host: m[2].toLowerCase(), path: m[3] || "/", query: m[4] || "" }
}

const tidy = (url) => url.trim().replace(/[\t\r\n]/g, "").replace(/[ "<>`{}|\\^]/g, encodeURIComponent)

/** The full address of a link on a page, or "" when it is not a web address. */
export function resolve(base, link) {
  const text = tidy(link ?? "")
  if (!text) return ""
  if (/^https?:\/\//i.test(text)) return text
  const b = split(base)
  if (!b || /^[a-z][a-z0-9+.-]*:/i.test(text)) return ""
  if (text.startsWith("//")) return b.scheme + text
  const root = `${b.scheme}//${b.host}`
  if (text.startsWith("?")) return root + b.path + text
  if (text.startsWith("#")) return root + b.path + b.query
  const [, path, rest] = /^([^?#]*)(.*)$/s.exec(text)
  const parts = path.startsWith("/") ? [] : b.path.split("/").slice(1, -1)
  const steps = path.replace(/^\//, "").split("/")
  steps.forEach((step, i) => {
    if (step === "..") parts.pop()
    else if (step !== ".") parts.push(step)
    if ((step === ".." || step === ".") && i === steps.length - 1) parts.push("")
  })
  return `${root}/${parts.join("/")}${rest}`
}

/** What we save of a link: only the path when it is on the site itself, so it survives a new domain. */
export function local(base, url) {
  const full = resolve(base, url)
  const a = split(full)
  if (!a) return ""
  const bare = (host) => host.replace(/^www\./, "")
  return bare(a.host) === bare(split(base).host) ? a.path + a.query : full
}

export const pathOf = (url) => split(url)?.path ?? "/"
export const lastPart = (path) => path.replace(/\/+$/, "").split("/").pop()

/** Pairs like [["a", "1"]] as a query or a form. A null value leaves only the name. */
export const encode = (pairs) =>
  pairs
    .filter((pair) => pair[1] !== undefined)
    .map(([k, v]) => encodeURIComponent(k) + (v === null ? "" : "=" + encodeURIComponent(v)))
    .join("&")

export class SiteError extends Error {
  /** kind: "http", "browser" (the site wants a real browser first), "login", "locked", "changed" or "offline" */
  constructor(kind, detail = "") {
    super(`${kind} ${detail}`.trim())
    this.kind = kind
    this.detail = String(detail)
  }
}

const waiting = new Map()
let lastId = 0

function send(request) {
  return new Promise((done, fail) => {
    const id = ++lastId
    waiting.set(id, { done, fail })
    globalThis.nativeFetch(id, JSON.stringify(request))
  })
}

/** The app calls this with the answer to a request. */
export function answered(id, text) {
  const call = waiting.get(id)
  if (!call) return
  waiting.delete(id)
  const answer = JSON.parse(text)
  if (answer.error) call.fail(new SiteError("offline", answer.error))
  else call.done(answer)
}

const WALL = /<title>\s*(?:Just a moment|Attention Required|DDoS-Guard|Checking your browser)|challenge-platform\/h\/|wsidchk|cf-turnstile/i

export async function ask(site, url, { form, multipart, json, headers = {}, allow = [] } = {}) {
  const request = { url, method: "GET", headers: { Referer: site.url + "/", ...site.headers, ...headers } }
  if (form) {
    request.method = "POST"
    request.headers["Content-Type"] = "application/x-www-form-urlencoded"
    request.body = encode(form)
  } else if (multipart) {
    const mark = "----YorunaForm" + String(Math.random()).slice(2)
    request.method = "POST"
    request.headers["Content-Type"] = "multipart/form-data; boundary=" + mark
    request.body =
      multipart.map(([k, v]) => `--${mark}\r\nContent-Disposition: form-data; name="${k}"\r\n\r\n${v}\r\n`).join("") +
      `--${mark}--\r\n`
  }
  if (json) request.headers.Accept = "application/json"
  const answer = await send(request)
  const isWall = answer.status !== 200 && WALL.test(answer.body.slice(0, 60000))
  if (isWall || (answer.status === 200 && /wsidchk/.test(answer.body.slice(0, 32000)))) throw new SiteError("browser", answer.status)
  if (answer.status >= 400 && !allow.includes(answer.status)) {
    throw new SiteError(answer.status === 403 ? "browser" : "http", answer.status)
  }
  if (!json) return answer
  try {
    return JSON.parse(answer.body)
  } catch {
    throw new SiteError("changed", "json")
  }
}