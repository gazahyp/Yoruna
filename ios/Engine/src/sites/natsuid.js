import { ask, encode, local, pathOf, SiteError } from "../web.js"
import { attr, open, ownText, Page, text } from "../page.js"
import { byIso } from "../dates.js"
import { pick } from "./shared.js"

const BASE = {
  chapterListSelector: "div a:has(time)",
  chapterNameSelector: "span",
  pageListSelector: "section[data-image-data] img",
  chapterPage: null,
}
const STATUS = { Ongoing: "ongoing", Completed: "completed", Cancelled: "cancelled", "On Hiatus": "hiatus" }

export default (site) => {
  const set = pick(BASE, site.set)
  const ajax = site.url + "/wp-admin/admin-ajax.php"
  const api = site.url + "/wp-json/wp/v2/manga"
  let nonce = null

  async function getNonce() {
    if (nonce) return nonce
    const page = await open(site, `${ajax}?type=search_form&action=get_nonce`)
    nonce = attr(page.one("input[name=search_nonce]"), "value")
    if (!nonce) throw new SiteError("changed", "nonce")
    return nonce
  }

  const plain = (html) => text(new Page(html ?? "", site.url).one("body"))
  const terms = (item, kind) => {
    const list = item._embedded?.["wp:term"]?.find((group) => group[0]?.taxonomy === kind)
    return (list ?? []).map((term) => plain(term.name))
  }

  const fromItem = (item) => ({
    url: `/manga/${item.slug}/`,
    title: plain(item.title.rendered),
    cover: item._embedded?.["wp:featuredmedia"]?.[0]?.source_url ?? item.yoast_head_json?.og_image?.[0]?.url ?? "",
    author: terms(item, "series-author").join(", "),
    artist: terms(item, "artist").join(", "),
    tags: [...terms(item, "genre"), ...terms(item, "type")],
    status: STATUS[terms(item, "status")[0]] ?? "",
    summary: plain(item.content?.rendered),
  })

  async function list(number, query, order) {
    const multipart = [
      ["nonce", await getNonce()], ["inclusion", "OR"], ["exclusion", "OR"], ["page", number], ["genre", "[]"],
      ["genre_exclude", "[]"], ["author", "[]"], ["artist", "[]"], ["project", "0"], ["type", "[]"], ["status", "[]"],
      ["order", "desc"], ["orderby", order], ["query", query],
    ]
    const page = await open(site, `${ajax}?action=advanced_search`, { multipart })
    const links = page.all('div > a[href*="/manga/"]:has(> img)')
    const slugs = [...new Set(links.map((a) => decodeURIComponent(pathOf(page.link(a)).split("/")[2])))]
    if (!slugs.length) return { mangas: [], hasMore: false }
    const pairs = [...slugs.map((slug) => ["slug[]", slug]), ["per_page", slugs.length + 1], ["_embed", ""]]
    const items = await ask(site, `${api}?${encode(pairs)}`, { json: true })
    const comics = items.filter((item) => !terms(item, "type").includes("Novel"))
    const bySlug = new Map(comics.map((item) => [decodeURIComponent(item.slug), item]))
    return {
      mangas: slugs.filter((slug) => bySlug.has(slug)).map((slug) => fromItem(bySlug.get(slug))),
      hasMore: !!page.one("button:has(svg)"),
    }
  }

  return {
    popular: (number) => list(number, "", "popular"),
    latest: (number) => list(number, "", "updated"),
    search: (number, query) => list(number, query, "popular"),

    async manga(url) {
      const slug = decodeURIComponent(url.split("/")[2])
      const [item] = await ask(site, `${api}?${encode([["slug[]", slug], ["_embed", ""]])}`, { json: true })
      if (!item) throw new SiteError("http", "404")
      const number = set.chapterPage ?? 99 + Math.floor(Math.random() * 9900)
      const pairs = [["manga_id", item.id], ["page", number], ["action", "chapter_list"]]
      const page = await open(site, `${ajax}?${encode(pairs)}`)
      const chapters = page.all(set.chapterListSelector).map((a) => {
        const name = page.one(set.chapterNameSelector, a)
        return {
          url: local(site.url, page.link(a)),
          name: ownText(name) || text(name),
          date: byIso(attr(page.one("time", a), "datetime")),
        }
      })
      return { ...fromItem(item), chapters }
    },

    async pages(url) {
      const page = await open(site, site.full(url))
      return page.all(set.pageListSelector).map((node) => ({ url: page.link(node, "src") }))
    },
  }
}
