// The sites of the Android extensions, for the iPhone app. The app runs this file with JavaScriptCore: it gives
// `nativeFetch(id, request)` and `nativeDone(id, result)`, and calls `Yoruna.start`, `Yoruna.call` and `Yoruna.answered`.
import "./base64.js"
import { answered, SiteError } from "./web.js"
import { unique } from "./sites/shared.js"
import madara from "./sites/madara.js"
import mangathemesia from "./sites/mangathemesia.js"
import natsuid from "./sites/natsuid.js"
import zeistmanga from "./sites/zeistmanga.js"
import { colorlibanime, hwalumi, loneseal, zmanga } from "./sites/groups.js"
import { komikindo, komiku, manhwaindo, shinigami, westmanga } from "./sites/indonesia.js"

const KINDS = {
  Madara: madara,
  MangaThemesia: mangathemesia,
  NatsuId: natsuid,
  ZeistManga: zeistmanga,
  KomikIndo: komikindo,
  Komiku: komiku,
  ManhwaIndo: manhwaindo,
  Shinigami: shinigami,
  WestManga: westmanga,
  LoneSeal: loneseal,
  Hwalumi: hwalumi,
  ColorlibAnime: colorlibanime,
  ZManga: zmanga,
}
let sites = new Map()

function start(list) {
  sites = new Map()
  // A list from the internet can be newer than this app
  for (const item of list.filter((item) => KINDS[item.kind])) {
    const url = item.url.replace(/\/+$/, "")
    const headers = {}
    for (const [name, value] of Object.entries(item.headers ?? {})) headers[name] = value.replace("{base}", url)
    const site = { ...item, url, headers, full: (path) => (/^https?:/.test(path) ? path : url + path) }
    sites.set(item.id, { site, engine: KINDS[item.kind](site) })
  }
}

/** The chapter number in a name such as "Vol.2 Ch. 12.5: Hujan", or null. */
export function numberIn(name, title = "") {
  let rest = (name ?? "").toLowerCase()
  if (title) rest = rest.replace(title.toLowerCase(), " ")
  rest = rest.replace(/(\d)[,-](\d)/g, "$1.$2")
  const named =
    /(?:chapter|chap|ch|bab|episode|ep|capítulo|capitulo|cap|bölüm|ตอนที่|الفصل|فصل)[^\d]{0,3}(\d+(?:\.\d+)?)/.exec(rest)
  if (named) return parseFloat(named[1])
  const other = /(\d+(?:\.\d+)?)/.exec(rest.replace(/\b(?:v|ver|vol|version|volume|season|s)[^a-z\d]{0,2}\d+/g, " "))
  return other ? parseFloat(other[1]) : null
}

const clean = (manga) => ({
  url: manga.url,
  title: (manga.title ?? "").trim(),
  cover: manga.cover ?? "",
  author: [...new Set([manga.author, manga.artist].filter(Boolean))].join(", "),
  summary: (manga.summary ?? "").trim(),
  status: manga.status ?? "",
  tags: unique((manga.tags ?? []).map((t) => t.trim()).filter(Boolean), (t) => t.toLowerCase()),
})

const ACTIONS = {
  async list({ engine }, { order, page, query }) {
    const wanted = order === "latest" ? "latest" : "popular"
    const got = query ? await engine.search(page, query) : await engine[wanted](page)
    const mangas = unique(got.mangas.filter((m) => m.url && m.title), (m) => m.url)
    return { mangas: mangas.map(clean), hasMore: got.hasMore && mangas.length > 0 }
  },

  async manga({ engine }, { url, title }) {
    const got = await engine.manga(url, title ?? "")
    const name = (got.title || title || "").trim()
    const chapters = unique(got.chapters.filter((c) => c.url), (c) => c.url).map((c) => ({
      url: c.url,
      name: c.name || "Chapter",
      number: c.number ?? numberIn(c.name, name),
      date: Math.max(0, Math.round(c.date || 0)),
    }))
    return { manga: { ...clean(got), url, title: name }, chapters }
  },

  async pages({ engine, site }, { url }) {
    const got = await engine.pages(url)
    const pages = got.map((p) => ({ url: p.url.trim(), referer: p.referer ?? site.url + "/" }))
    const usable = pages.filter((p) => /^https?:\/\//.test(p.url))
    if (!usable.length) throw new SiteError("changed", "pages")
    return usable
  },

  address: ({ engine, site }, { url, isChapter }) => engine.address?.(url, isChapter) ?? site.full(url),
}

async function run(siteId, action, input) {
  const entry = sites.get(siteId)
  if (!entry) throw new SiteError("missing", siteId)
  return ACTIONS[action](entry, JSON.parse(input))
}

function call(id, siteId, action, input) {
  const done = (result) => globalThis.nativeDone(id, JSON.stringify(result))
  run(siteId, action, input).then(
    (value) => done({ value }),
    // An error that is not ours means that the site answers in a way that the engine does not know.
    (error) => done({ error: { kind: error.kind ?? "changed", detail: String(error.detail ?? error.message ?? "") } }),
  )
}

globalThis.Yoruna = { start: (list) => start(JSON.parse(list)), call, answered, numberIn }
