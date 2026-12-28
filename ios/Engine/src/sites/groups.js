// Small engines that a few Indonesian sites share.
import { decode } from "../base64.js"
import { ask, encode, lastPart, local, resolve, SiteError, split } from "../web.js"
import { attr, data, has, open, ownText, Page, text } from "../page.js"
import { ago, byIso, byPattern, byUsual } from "../dates.js"
import { original } from "./zeistmanga.js"

const STATUS = {
  ongoing: "ongoing", berjalan: "ongoing", completed: "completed", complete: "completed", tamat: "completed",
  hiatus: "hiatus",
}
const status = (value) => STATUS[(value ?? "").trim().toLowerCase()] ?? ""

export function loneseal(site) {
  const host = split(site.url).host.split(".").slice(-2).join(".")
  const api = site.set?.api?.replace("{base}", site.url) ?? `https://api.${host}/api`
  const get = (path) => ask(site, api + path, { json: true })

  function image(link) {
    const url = resolve(api + "/", link ?? "")
    if (!url) return ""
    const { path, query } = split(url)
    if (path.endsWith("/agc-mirror/image-proxy")) {
      return decodeURIComponent(/[?&]url=([^&]+)/.exec(query)?.[1] ?? "") || url
    }
    return path.startsWith("/api/uploads/") ? `https://${split(api).host}${path}${query}` : url
  }
  async function list(number, pairs) {
    const got = await get("/search?" + encode([["type", "COMIC"], ["limit", 20], ["page", number], ...pairs]))
    return {
      mangas: got.data.map((c) => ({ url: `/comic/${c.slug}`, title: c.title, cover: image(c.poster_image_url) })),
      hasMore: number * got.limit < got.total,
    }
  }

  return {
    popular: (number) => list(number, [["sort", "views"], ["order", "desc"]]),
    async latest() {
      const got = await get("/comic/home-sections?sections=latest_comic_updates&updateLimit=240")
      const mangas = (got.latest_comic_updates ?? []).map((c) => ({
        url: `/comic/${c.series_slug}`,
        title: c.series_title,
        cover: image(c.poster_image_url),
      }))
      return { mangas, hasMore: false }
    },
    search: (number, query) => list(number, [["q", query], ["sort", "views"], ["order", "desc"]]),

    async manga(url) {
      const got = await get("/series/comic/" + lastPart(url))
      return {
        title: got.title,
        author: got.author_name ?? "",
        artist: got.artist_name ?? "",
        status: status(got.comic_status),
        summary: text(new Page(got.synopsis ?? "", site.url).one("body")),
        tags: [got.primary_genre ?? "", ...got.genres.map((g) => g.name)],
        cover: image(got.poster_image_url),
        chapters: got.units.map((c) => ({
          url: `/comic/${got.slug}/chapter/${c.slug}`,
          name: "Chapter " + Number(c.number),
          number: Number(c.number),
          date: byIso(c.created_at),
        })),
      }
    },

    async pages(url) {
      const [, comic, chapter] = /\/comic\/([^/]+)\/chapter\/([^/]+)/.exec(url) ?? []
      const got = (await get(`/series/comic/${comic}/chapter/${chapter}`)).chapter ?? {}
      const pages = got.pages ?? []
      if (got.is_scrambled || pages.some((p) => p.scramble_data)) throw new SiteError("locked", "scrambled")
      const isAd = (src) => /^(?:99[5-9](?:-\d+)?\.\w+|00\.[01]\.jpg)$/.test(lastPart(split(src)?.path ?? ""))
      return pages.map((p) => original(image(p.image_url))).filter((src) => !isAd(src)).map((src) => ({ url: src }))
    },
  }
}

export function hwalumi(site) {
  async function list(number, path, pairs) {
    const page = await open(site, `${site.url}/${path}?${encode([...pairs, ["lang", "id"], ["page", number]])}`)
    const cards = page.all('a[href^="/comic/"]:has(img:not([src*="flagcdn"])):not([aria-hidden=true] a)')
    const mangas = cards.map((card) => {
      const img = page.one("img", card)
      return { url: "/comic/" + lastPart(split(page.link(card)).path), title: attr(img, "alt") || text(card), cover: page.link(img, "src") }
    })
    return { mangas, hasMore: !!page.one(`a[href*="page=${number + 1}"]`) }
  }

  return {
    popular: (number) => list(number, "all-series", [["sort", "popular"]]),
    latest: (number) => list(number, "all-series", [["sort", "latest"]]),
    search: (number, query) => list(number, "browse", [["q", query], ["sort", "latest"]]),

    async manga(url) {
      const page = await open(site, site.full(url))
      const field = (label) => {
        const value = page.text(`div:has(> span:containsOwn(${label})) > span:last-child`)
        return value.toLowerCase() === "updating" ? "" : value
      }
      let summary = ""
      try {
        summary = decode(attr(page.one("div[data-sr]"), "data-sr")).trim()
      } catch {}
      return {
        title: page.text("h1"),
        author: field("Author"),
        artist: field("Artist"),
        status: status(page.text("div:has(> div:containsOwn(Status)) > div:last-child")),
        summary: summary || page.text("p.text-sm"),
        tags: page.all('a[href*="genre="]').map(text),
        cover: page.link(page.one('aside img[src*="/cover"]'), "src"),
        chapters: page.all('a[href*="/read/"][data-chapter]').map((row) => ({
          url: local(site.url, page.link(row)),
          name: page.text("> div", row),
          date: ago(page.text("span.tabular-nums:not([title])", row)),
        })),
      }
    },

    async pages(url) {
      const page = await open(site, site.full(url))
      const all = page.all('img[alt^="Page "]').map((node) => page.link(node, "src"))
      return all.filter((src) => src && !src.includes("/api/image/p/")).map((src) => ({ url: src }))
    },
  }
}

export function colorlibanime(site) {
  const cover = (page, box) => page.link(page.one(".set-bg", box), "data-setbg").replace(/\?[^?]*$/, "")

  async function list(number, sort, query = "") {
    const page = await open(site, `${site.url}/manga?${encode([["page", number], ["sort", sort], ["search", query]])}`)
    const cards = page.all(".product__page__content > [style]:has(.col-6) .product__item")
    const mangas = cards.map((card) => ({
      url: local(site.url, page.link(page.one("a.img-link", card))),
      title: page.text("h5", card),
      cover: cover(page, card),
    }))
    return { mangas, hasMore: !!page.one(".fa-angle-right") }
  }

  return {
    popular: (number) => list(number, "view"),
    latest: (number) => list(number, "updated"),
    search: (number, query) => list(number, "view", query),

    async manga(url) {
      const page = await open(site, site.full(url))
      const box = page.one(".anime__details__content")
      if (!box) throw new SiteError("changed", "details")
      const changed = Number(/Date\((\d+)\)/.exec(data(page.one("script:containsData(lastUpdated)")))?.[1] ?? 0)
      return {
        title: page.text("h3", box),
        author: page.text("h3 + span", box),
        artist: "",
        status: status(page.text("li:contains(status)", box).split(" ").slice(1).join(" ")),
        summary: page.all("p", box).map(text).join(" "),
        tags: [],
        cover: cover(page, box),
        chapters: page.all(".anime__details__episodes a").map((row, i) => ({
          url: local(site.url, page.link(row)),
          name: text(row),
          date: i ? 0 : changed,
        })),
      }
    },

    async pages(url) {
      const page = await open(site, site.full(url))
      return page.all(".container .read-img > img").map((node) => ({ url: page.link(node, "src") }))
    },
  }
}

export function zmanga(site) {
  const folder = site.set?.searchPath ?? "advanced-search"
  const image = (page, node) => {
    if (!node) return ""
    return page.link(node, has(node, "data-lazy-src") ? "data-lazy-src" : "src")
  }
  async function list(number, pairs) {
    const page = await open(site, `${site.url}/${folder}/${number > 1 ? `page/${number}/` : ""}?${encode(pairs)}`)
    const mangas = page.all("div.flexbox2-item").map((card) => ({
      url: local(site.url, page.link(page.one("div.flexbox2-content a", card))),
      title: page.text("div.flexbox2-title > span", card),
      cover: image(page, page.one("img", card)),
    }))
    return { mangas, hasMore: !!page.one("div.pagination .next") }
  }

  return {
    popular: (number) => list(number, [["order", "popular"]]),
    latest: (number) => list(number, [["order", "update"]]),
    search: (number, query) => list(number, [["title", query], ["order", ""]]),

    async manga(url) {
      const page = await open(site, site.full(url))
      const info = (label) => page.text(`.series-infolist li:contains(${label}) span`)
      const type = ownText(page.one("div.block span.type"))
      const time = (value) => byPattern(value, ...(site.set?.dateFormat ?? ["MMM d, yyyy", "en"])) || byUsual(value, site.lang)
      return {
        title: page.text(".series-title h2, h1"),
        author: info("Author"),
        artist: info("Artist"),
        status: status(ownText(page.one(".series-infoz .status"))),
        summary: page.text("div.series-synops"),
        tags: [...page.all("div.series-genres a").map(text), type === "-" ? "" : type],
        cover: image(page, page.one("div.series-thumb img")),
        chapters: page.all("ul.series-chapterlist div.flexch-infoz a").map((row) => ({
          url: local(site.url, page.link(row)),
          name: ownText(page.one("span", row)),
          date: time(page.text("span.date", row)),
        })),
      }
    },

    async pages(url) {
      const page = await open(site, site.full(url))
      const all = page.all("div.reader-area img:not(noscript img)").map((node) => image(page, node).replaceAll("%5C", ""))
      return all.map((src) => ({ url: src }))
    },
  }
}
