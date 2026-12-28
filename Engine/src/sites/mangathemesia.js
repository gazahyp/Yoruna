import { decode } from "../base64.js"
import { encode, local, SiteError } from "../web.js"
import { attr, has, open, ownText, text } from "../page.js"
import { byIso, byPattern, byUsual } from "../dates.js"
import { pick, statusFrom, STATUS_WORDS } from "./shared.js"

const each = (selector, words) => words.map((w) => selector.replaceAll("%s", w)).join(", ")
const INFO = ".infotable tr:contains(%s) td:last-child, .tsinfo .imptdt:contains(%s) i, .fmed b:contains(%s)+span"
const PEOPLE = INFO + ", span:contains(%s)"

const BASE = {
  mangaUrlDirectory: "/manga",
  datePattern: "MMMM d, yyyy",
  searchMangaSelector: ".utao .uta .imgu, .listupd .bs .bsx, .listo .bs .bsx",
  searchMangaNextPageSelector: "div.pagination .next, div.hpage .r",
  seriesDetailsSelector: "div.bigcontent, div.animefull, div.main-info, div.postbody",
  seriesTitleSelector: ".entry-title, .ts-breadcrumb li:last-child span",
  seriesArtistSelector: each(PEOPLE, [
    "artist", "Artiste", "Artista", "الرسام", "الناشر", "İllüstratör", "Çizer", "Sanatçı", "นักวาด",
  ]),
  seriesAuthorSelector: each(PEOPLE, [
    "Author", "Auteur", "autor", "المؤلف", "Mangaka", "seniman", "Pengarang", "Yazar", "ผู้แต่ง", "นักเขียน",
  ]),
  seriesDescriptionSelector: ".desc, .entry-content[itemprop=description]",
  seriesGenreSelector: "div.gnr a, .mgen a, .seriestugenre a, " + each("span:contains(%s)", ["genre", "التصنيف"]),
  seriesTypeSelector:
    each(
      ".infotable tr:contains(%s) td:last-child, .tsinfo .imptdt:contains(%s) i, .tsinfo .imptdt:contains(%s) a, " +
        ".fmed b:contains(%s)+span, span:contains(%s) a",
      ["type", "ประเภท", "النوع", "tipe", "Türü"],
    ) + ', a[href*="type="]',
  seriesStatusSelector: each(INFO + ", span:contains(%s)", [
    "status", "Statut", "Durum", "連載状況", "Estado", "الحالة", "حالة العمل", "สถานะ", "stato", "Statüsü",
  ]),
  seriesThumbnailSelector: ".infomanga > div[itemprop=image] img, .thumb img",
  chapterListSelector: "div.bxcl li, div.cl li, #chapterlist li, ul li:has(div.chbox):has(div.eph-num)",
  pageSelector: "div#readerarea img",
}

const image = (page, node) => {
  if (!node) return ""
  const name = ["data-lazy-src", "data-src", "data-cfsrc"].find((n) => has(node, n)) ?? "src"
  return page.link(node, name)
}
const person = (node) => {
  const name = ownText(node)
  return ["", "-", "N/A", "n/a", "Unknown"].includes(name) ? "" : name
}

export default (site) => {
  const set = pick(BASE, site.set)

  async function list(number, query, order) {
    const pairs = [...(query ? [["title", query]] : []), ["page", number], ["order", order]]
    const folder = set.mangaUrlDirectory.replace(/^\/|\/$/g, "")
    const page = await open(site, `${site.url}/${folder}/?${encode(pairs)}`)
    const mangas = page.all(set.searchMangaSelector).map((card) => {
      const link = page.one("a", card)
      return {
        url: local(site.url, page.link(link)),
        title: attr(link, "title") || text(link),
        cover: image(page, page.one("img.ts-post-image", card) ?? page.one("img", card)),
      }
    })
    const next = set.searchMangaNextPageSelector
    return { mangas, hasMore: !!next && !!page.one(next) }
  }

  const time = (value) => byPattern(value, set.datePattern, site.lang) || byUsual(value, site.lang)

  return {
    popular: (number) => list(number, "", "popular"),
    latest: (number) => list(number, "", "update"),
    search: (number, query) => list(number, query, ""),

    async manga(url) {
      const page = await open(site, site.full(url))
      const box = page.one(set.seriesDetailsSelector)
      if (!box) throw new SiteError("changed", "details")
      const type = ownText(page.one(set.seriesTypeSelector, box))
      const genres = page.all(set.seriesGenreSelector, box).map(text)
      const chapters = page.all(set.chapterListSelector).map((row) => {
        const link = page.one("a", row)
        return {
          url: local(site.url, page.link(link)),
          name: page.all(".lch a, .chapternum", row).map(text).join(" ") || text(link),
          date: time(page.text(".chapterdate", row)),
        }
      })
      if (chapters.length && !chapters[0].date) {
        const changed = page.one(
          ".listinfo time[itemprop=dateModified], .fmed:contains(update) time, span:contains(update) time",
        )
        chapters[0].date = byIso(attr(changed, "datetime").slice(0, 10))
      }
      return {
        title: page.text(set.seriesTitleSelector, box),
        author: person(page.one(set.seriesAuthorSelector, box)),
        artist: person(page.one(set.seriesArtistSelector, box)),
        summary: page.text(set.seriesDescriptionSelector, box),
        tags: type ? [...genres, type] : genres,
        status: statusFrom(page.text(set.seriesStatusSelector, box), STATUS_WORDS),
        cover: image(page, page.one(set.seriesThumbnailSelector, box)),
        chapters,
      }
    },

    async pages(url) {
      const page = await open(site, site.full(url))
      const shown = page.all(set.pageSelector).map((node) => image(page, node)).filter(Boolean)
      if (shown.length) return shown.map((src) => ({ url: src }))
      const script = page.one('script[src^="data:text/javascript;base64,dHNfcmVhZGVyLnJ1bih7"]')
      const code = script ? decode(attr(script, "src").split("base64,")[1]) : page.html
      const found = /["']?(?:images|imageUrls)["']?\s*[:=]\s*(\[.*?])/.exec(code)
      if (!found) return []
      try {
        return JSON.parse(found[1]).map((src) => ({ url: /^\/(?!\/)/.test(src) ? site.url + src : src }))
      } catch {
        return []
      }
    },
  }
}
