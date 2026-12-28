// Sites on Blogger: the lists and chapters come from the feeds of the blog.
import { ask, encode, local, SiteError } from "../web.js"
import { attr, data, open, ownText, Page, text } from "../page.js"
import { byIso } from "../dates.js"
import { pick, statusFrom, unique } from "./shared.js"

const BASE = {
  supportsLatest: true,
  popularMangaSelector: "div.PopularPosts div.grid > figure",
  popularMangaSelectorTitle: "figcaption > a",
  popularMangaSelectorUrl: "figcaption > a",
  includedCategories: [
    "Series", "Manga", "Manhwa", "Manhua", "Doujinshi", "Web Novel (JP)", "Web Novel (KR)", "Web Novel (CN)",
  ],
  excludedCategories: ["Anime", "Novel", "Novela", "{chapter}"],
  mangaDetailsSelector: ".grid.gtc-235fr",
  mangaDetailsSelectorThumbnail: "img",
  mangaDetailsSelectorDescription: "#synopsis",
  mangaDetailsSelectorGenres: "div.mt-15 > a[rel=tag]",
  mangaDetailsSelectorAuthor: "span#author",
  mangaDetailsSelectorArtist: "span#artist",
  mangaDetailsSelectorStatus: "span[data-status]",
  mangaDetailsSelectorInfo: ".y6x11p",
  mangaDetailsSelectorInfoTitle: "strong",
  mangaDetailsSelectorInfoDescription: "span.dt",
  chapterCategory: "Chapter",
  preferChapterUpdatedDate: false,
  useNewChapterFeed: false,
  useOldChapterFeed: false,
  scriptSelector: "#clwd > script",
  pageListSelector: "div.check-box div.separator",
}
const WORDS = {
  ongoing: ["ongoing", "en curso", "en emisión", "em lançamento", "activo", "ativo", "lançando", "مستمر", "مستمرة"],
  completed: ["completed", "completo", "finalizado", "مكتمل", "مكتملة"],
  hiatus: ["hiatus", "pausado"],
  cancelled: ["cancelled", "cancelado", "dropped", "dropado", "abandonado"],
}
const PER_PAGE = 20
const CHAPTERS_PER_PAGE = 150

/** A picture of Blogger in its own size instead of the small one. */
export function original(url) {
  if (!/^https?:\/\/[^/]+\.(?:blogspot|googleusercontent)\.com\//.test(url)) return url
  if (/\/img\/a\/[^/=]+$/.test(url)) return url + "=s0"
  return url.replace(/([/=])[swh]\d+(?:-[a-z]+\d*)*(?=\/[^/]*$|$)/, "$1s0")
}

export default (site) => {
  const set = pick(BASE, site.set)
  const feedUrl = (label, pairs) =>
    `${site.url}/feeds/posts/default${label ? `/-/${label}` : ""}?${encode([["alt", "json"], ...pairs])}`
  const linkOf = (entry) => local(site.url, entry.link.find((l) => l.rel === "alternate").href)

  function fromEntry(entry) {
    let cover = entry.media$thumbnail?.url
    if (cover) cover = cover.replace(/\/s.+?-c\//, "/w600/").replace(/=s(?!.*=s).+?-c$/, "=w600")
    else {
      const body = new Page(entry.content?.$t ?? "", site.url + "/")
      cover = body.link(body.one("img"), "src")
    }
    return { url: linkOf(entry), title: entry.title.$t, cover }
  }

  async function list(number, query = "", order = null) {
    const label = (name) => `label:"${name.replace("{chapter}", set.chapterCategory).trim()}" `
    const wanted = set.includedCategories.map(label).join("")
    const unwanted = set.excludedCategories.map((name) => "-" + label(name)).join("")
    const pairs = [
      ...(order ? [["orderby", order]] : []),
      ["max-results", PER_PAGE + 1],
      ["start-index", PER_PAGE * (number - 1) + 1],
      ["q", `{${wanted}}${unwanted}${query}`.trim()],
    ]
    const answer = await ask(site, feedUrl("", pairs), { json: true })
    const entries = (answer.feed?.entry ?? []).filter((e) => e.link?.some((l) => l.rel === "alternate"))
    return { mangas: entries.slice(0, PER_PAGE).map(fromEntry), hasMore: entries.length > PER_PAGE }
  }

  function chapterFeed(page, title) {
    const script = page.one(set.scriptSelector)
    const run = script && /clwd\.run\(["'](.*?)["']\)/.exec(data(script))?.[1]
    const older = () => {
      const src = /([^']+)\?/.exec(attr(page.one("#myUL > script"), "src"))?.[1]
      return src && `${site.url}${src}?alt=json`
    }
    const newer = () => {
      const label = script ? run : /label\s*=\s*'([^']+)'/.exec(data(page.one("#latest > script")))?.[1]
      return label && feedUrl(encodeURIComponent(label), [])
    }
    if (set.useNewChapterFeed || set.useOldChapterFeed) {
      const found = set.useNewChapterFeed ? newer() : older()
      if (!found) throw new SiteError("changed", "feed")
      return found
    }
    const found = script ? null : older() || newer()
    if (found) return found
    const label = (run || title).split("/").map(encodeURIComponent).join("/")
    return feedUrl(`${encodeURIComponent(set.chapterCategory)}/${label}`, [])
  }

  async function chaptersFrom(feed) {
    const all = []
    for (;;) {
      const part = encode([["start-index", all.length + 1], ["max-results", CHAPTERS_PER_PAGE]])
      const answer = await ask(site, `${feed}&${part}`, { json: true })
      const entries = answer.feed?.entry ?? []
      all.push(...entries)
      if (!entries.length || all.length >= Number(answer.feed.openSearch$totalResults?.$t ?? 0)) break
    }
    return all
      .filter((e) => e.category?.some((c) => c.term === set.chapterCategory) && e.link?.some((l) => l.rel === "alternate"))
      .map((e) => {
        const [first, second] = set.preferChapterUpdatedDate ? [e.updated, e.published] : [e.published, e.updated]
        return { url: linkOf(e), name: e.title.$t, date: byIso((first ?? second)?.$t.trim()) }
      })
  }

  return {
    async popular(number) {
      if (!set.supportsLatest) return list(number, "", "published")
      const page = await open(site, site.url + "/")
      const mangas = page.all(set.popularMangaSelector).map((card) => ({
        url: local(site.url, page.link(page.one(set.popularMangaSelectorUrl, card))),
        title: page.text(set.popularMangaSelectorTitle, card),
        cover: page.link(page.one("img", card), "src"),
      }))
      return { mangas: mangas.filter((m) => m.url), hasMore: false }
    },
    latest: (number) => list(number, "", "published"),
    search: (number, query) => list(number, query),

    async manga(url, title) {
      const page = await open(site, site.full(url))
      const box = page.one(set.mangaDetailsSelector)
      if (!box) throw new SiteError("changed", "details")
      const got = {
        title: "",
        author: page.text(set.mangaDetailsSelectorAuthor, box),
        artist: page.text(set.mangaDetailsSelectorArtist, box),
        summary: page.all(set.mangaDetailsSelectorDescription, box).map(text).join("\n\n"),
        tags: page.all(set.mangaDetailsSelectorGenres, box).map(text),
        status: statusFrom(page.text(set.mangaDetailsSelectorStatus, box), WORDS),
        cover: page.link(page.one(set.mangaDetailsSelectorThumbnail, box), "src"),
      }
      for (const row of page.all(set.mangaDetailsSelectorInfo, box)) {
        const name = ownText(row) || page.text(set.mangaDetailsSelectorInfoTitle, row)
        const value = page.all(set.mangaDetailsSelectorInfoDescription, row).map(text).join(" ")
        const isAbout = (...words) => words.some((w) => name.includes(w))
        if (!got.status && isAbout("Status", "Estado", "الحالة")) got.status = statusFrom(value, WORDS)
        else if (!got.author && isAbout("Author", "Autor", "Mangaka", "الكاتب", "Yazar")) got.author = value
        else if (!got.artist && isAbout("Artist", "Artista", "الرسام", "Çizer")) got.artist = value
      }
      got.chapters = await chaptersFrom(chapterFeed(page, title))
      return got
    },

    async pages(url) {
      let page = await open(site, site.full(url))
      const raw = set.rawPages && page.one(set.rawPages)
      if (raw) page = new Page(text(raw), page.url)
      const nodes = page.all(set.pageListSelector).flatMap((box) => page.all("img[src]", box))
      return unique(nodes, (node) => node).map((node) => ({ url: original(page.link(node, "src")) }))
    },
  }
}
