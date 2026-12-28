// Indonesian sites with an engine of their own.
import { ask, encode, local, pathOf, resolve, SiteError } from "../web.js"
import { data, has, open, Page, text } from "../page.js"
import { ago, byIso, byPattern } from "../dates.js"

const STATUS = [
  ["berjalan", "ongoing"], ["ongoing", "ongoing"], ["tamat", "completed"], ["completed", "completed"],
  ["hiatus", "hiatus"],
]
const status = (value) => STATUS.find(([word]) => (value ?? "").toLowerCase().includes(word))?.[1] ?? ""

export function komikindo(site) {
  const folder = site.set?.mangaListPath ?? "daftar-manga"
  const image = (page, node) => (node ? page.link(node, has(node, "data-lazy-src") ? "data-lazy-src" : "src") : "")
  const cover = (page, node) => image(page, node).split("?")[0].replace(/-(?:236x\d+|\d+x319)(?=\.\w+$)/, "")

  async function list(number, pairs) {
    const page = await open(site, `${site.url}/${folder}/${number > 1 ? `page/${number}/` : ""}?${encode(pairs)}`)
    const mangas = page.all("div.animepost, article.k3-card").map((card) => ({
      url: local(site.url, page.link(page.one("div.animposx > a, h3 > a", card))),
      title: page.text(".tt, h3", card),
      cover: cover(page, page.one("img", card)),
    }))
    return { mangas: mangas.filter((m) => m.url), hasMore: !!page.one("a.next.page-numbers") }
  }

  function chapter(page, row) {
    const link = page.one(".lchx a", row)
    if (!link) return []
    page.$(link).find("small").remove()
    const date = page.text(".dt a", row)
    return [{
      url: local(site.url, page.link(link)),
      name: text(link),
      date: date.includes("lalu") ? ago(date) : byPattern(date, "MMM d, yyyy", "en"),
    }]
  }

  return {
    popular: (number) => list(number, [["order", "popular"]]),
    latest: (number) => list(number, [["order", "update"]]),
    search: (number, query) => list(number, [["title", query]]),

    async manga(url) {
      const page = await open(site, site.full(url))
      const title = page.text("h1.entry-title")
      if (!title) throw new SiteError("changed", "details")
      const info = (...labels) => {
        const row = labels.map((l) => page.one(`:is(.spe, .ks-facts) > span:has(> b:containsOwn(${l}))`)).find(Boolean)
        return row ? text(row).split(":").slice(1).join(":").trim() : ""
      }
      const about = page.all("div.desc > .entry-content-single p").map(text).join(" ")
      const story = [about.replace(/^.*?bercerita tentang /, ""), page.all("#sinopsis > p").map(text).join(" ")]
      const tags = ".genre-info a, .ks-genres a, span:has(> b:matchesOwn(^(Grafis|Tema|Konten|Jenis Komik):)) a"
      return {
        title: title.replace(/^Komik/, "").trim(),
        author: info("Author", "Pengarang"),
        artist: "",
        status: status(info("Status")),
        summary: story.filter(Boolean).join("\n\n"),
        tags: page.all(tags).map(text),
        cover: cover(page, page.one(".thumb img, .ks-cover img")),
        chapters: page.all("#chapter_list li").flatMap((row) => chapter(page, row)),
      }
    },

    async pages(url) {
      const page = await open(site, site.full(url))
      return page.all("div:has(> img[alt*=Chapter]) > img").map((node) => ({ url: image(page, node) }))
    },
  }
}

export function manhwaindo(site) {
  const image = (page, node) => (node ? page.link(node, "src").replace(/^http:/, "https:") : "")

  async function list(number, sort, query) {
    const pairs = [...(query ? [["title", query]] : []), ["sort", sort]]
    const page = await open(site, `${site.url}/series/${number > 1 ? `page/${number}/` : ""}?${encode(pairs)}`)
    const mangas = page.all("a.bm-card").map((card) => ({
      url: local(site.url, page.link(card)),
      title: page.text(".bm-card__title", card),
      cover: image(page, page.one("img", card)),
    }))
    return { mangas, hasMore: !!page.one("nav.bm-pager a.next") }
  }

  async function chapters(page) {
    const script = data(page.one("script:containsData(agcChapterListConfig)"))
    const first = JSON.parse(/agcInitialChapters\s*=\s*(\[.*?\]);/s.exec(script)?.[1] ?? "[]")
    const total = Number(/total:\s*(\d+)/.exec(script)?.[1] ?? 0)
    const id = /seriesId:\s*(\d+)/.exec(script)?.[1]
    const dates = new Map(first.map((c) => [c.id, c.date]))
    const headers = { Referer: page.url }
    const all =
      first.length < total && id
        ? await ask(site, `${site.url}/wp-json/agc/v1/chapters?series=${id}`, { json: true, headers })
        : first
    return all.map((c) => ({
      url: local(site.url, c.url),
      name: "Chapter " + c.chapter,
      date: (c.date ?? dates.get(c.id) ?? 0) * 1000 || ago(c.time),
    }))
  }

  return {
    popular: (number) => list(number, "views"),
    latest: (number) => list(number, "modified"),
    search: (number, query) => list(number, "modified", query),

    async manga(url) {
      const page = await open(site, site.full(url))
      const title = page.text("h1.bm-series__title")
      if (!title) throw new SiteError("changed", "details")
      const meta = (label) => page.text(`.bm-meta div:has(> dt:containsOwn(${label})) > dd`)
      const type = page.text(".bm-series__badges .bm-badge:not(.bm-badge--status)")
      return {
        title,
        author: meta("Penulis"),
        artist: "",
        status: status(page.text(".bm-series__badges .bm-badge--status")),
        summary: page.story(page.one(".bm-synopsis__body")),
        tags: [type, ...page.all(".bm-chips a.bm-chip").map(text)],
        cover: image(page, page.one(".bm-series__cover img")),
        chapters: await chapters(page),
      }
    },

    async pages(url) {
      const page = await open(site, site.full(url))
      const list = page.all(".reader-area img").map((node) => image(page, node))
      return [...new Set(list)].map((src) => ({ url: src }))
    },
  }
}

export function komiku(site) {
  const api = site.url + "/api"
  const fromItem = (item) => ({
    url: `/manga/${item.slug}/`,
    title: item.title,
    cover: Object.values(item.thumbnail?.variants ?? {})[0] ?? "",
    status: status(item.status?.slug),
    summary: item.synopsis ?? "",
    tags: [item.type?.name ?? "", ...(item.genres ?? []).map((g) => g.name ?? "")],
    author: "",
    artist: "",
  })
  async function list(number, path, pair) {
    const got = await ask(site, `${api}/${path}?${encode([pair, ["page", number]])}`, { json: true })
    return { mangas: got.items.map(fromItem), hasMore: got.page * got.per_page < got.total }
  }
  const comic = (slug) => `${api}/comics/${slug}`

  return {
    popular: (number) => list(number, "comics", ["sort", "popular"]),
    latest: (number) => list(number, "comics", ["sort", "latest"]),
    search: (number, query) => list(number, "search", ["q", query]),

    async manga(url) {
      const slug = url.split("/")[2]
      const [details, got] = await Promise.all([
        ask(site, comic(slug), { json: true }),
        ask(site, comic(slug) + "/chapters", { json: true }),
      ])
      const chapters = got.chapters.map((c) => ({
        url: `/${slug}-chapter-${String(c.number).replace(".", "-")}/`,
        name: "Chapter " + c.number,
        number: Number(c.number),
        date: byIso(c.published_at),
      }))
      return { ...fromItem(details.comic), chapters: chapters.reverse() }
    },

    async pages(url) {
      const [, slug, number, part] = /^\/(.+)-chapter-0*(\d+)(?:-(\d+))?\/?$/.exec(url) ?? []
      if (!slug) throw new SiteError("changed", "address")
      const address = `${comic(slug)}/chapters/${part ? `${number}.${part}` : number}/pages`
      const got = await ask(site, address, { json: true })
      return got.pages.map((page) => ({ url: page.src }))
    },
  }
}

export function shinigami(site) {
  const get = (path) => ask(site, "https://api.shinigami.io/v1" + path, { json: true })
  const cover = (item) => item.cover_image_url?.trim() || item.cover_portrait_url?.trim() || ""
  async function list(number, pair) {
    const got = await get("/manga/list?" + encode([["offset", (number - 1) * 30], ["limit", 30], pair]))
    return {
      mangas: got.data.map((item) => ({ url: item.manga_id, title: item.title, cover: cover(item) })),
      hasMore: !!got.meta.has_next,
    }
  }

  return {
    popular: (number) => list(number, ["sort", "popularity"]),
    latest: (number) => list(number, ["sort", "latest"]),
    search: (number, query) => list(number, ["q", query]),
    address: (id, isChapter) => `${site.url}/${isChapter ? "chapter" : "series"}/${id}`,

    async manga(id) {
      const { data: item } = await get("/manga/detail/" + id)
      const names = (kind) => (item.taxonomy?.[kind] ?? []).map((t) => t.name)
      const chapters = []
      let cursor = null
      for (let i = 0; i < 200; i++) {
        const got = await get(`/chapter/${id}/list${cursor ? "?" + encode([["cursor", cursor]]) : ""}`)
        chapters.push(...got.data)
        if (!got.meta?.next_cursor || got.meta.next_cursor === cursor) break
        cursor = got.meta.next_cursor
      }
      return {
        title: item.title ?? "",
        author: names("Author").join(", "),
        artist: names("Artist").join(", "),
        status: ["", "ongoing", "completed", "hiatus"][item.status] ?? "",
        summary: item.description ?? "",
        tags: [...names("Genre"), ...names("Format")],
        cover: cover(item),
        chapters: chapters.map((c) => ({
          url: c.chapter_id,
          name: `Chapter ${c.chapter_number} ${c.chapter_title ?? ""}`.trim(),
          number: c.chapter_number,
          date: byIso(c.release_date),
        })),
      }
    },

    async pages(id) {
      const { data: got } = await get("/chapter/detail/" + id)
      return got.chapter.data.map((name) => ({ url: got.base_url + got.chapter.path + name }))
    },
  }
}

export function westmanga(site) {
  const COUNTRY = { JP: "Manga", CN: "Manhua", KR: "Manhwa" }
  const full = (link) => (link ? resolve(site.url + "/", link) : "")
  let pass = null

  async function get(path, isSecondTry = false) {
    if (!pass || Date.now() / 1000 > pass.expires_at - 300) {
      pass = await ask(site, site.url + "/api/visit-token", { json: true })
    }
    const answer = await ask(site, site.url + "/api" + path, {
      headers: { "X-WM-Visit": pass.token },
      allow: isSecondTry ? [] : [403, 429],
    })
    if (answer.status >= 400) {
      pass = null
      return get(path, true)
    }
    return JSON.parse(answer.body)
  }
  async function list(number, pair) {
    const got = await get("/contents?" + encode([["page", number], ["per_page", 20], ["type", "Comic"], pair]))
    return {
      mangas: got.data.map((item) => ({ url: `/comic/${item.slug}`, title: item.title, cover: full(item.cover) })),
      hasMore: got.paginator.current_page < got.paginator.last_page,
    }
  }

  return {
    popular: (number) => list(number, ["orderBy", "Popular"]),
    latest: (number) => list(number, ["orderBy", "Update"]),
    search: (number, query) => list(number, ["q", query]),

    async manga(url) {
      const { data: item } = await get("/comic/" + pathOf(site.url + url).split("/")[2])
      return {
        title: item.title,
        author: item.author ?? "",
        artist: "",
        status: status(item.status),
        summary: item.sinopsis ? text(new Page(item.sinopsis, site.url).one("body")) : "",
        tags: [COUNTRY[item.country_id] ?? "", ...(item.genres ?? []).map((g) => g.name)],
        cover: full(item.cover),
        chapters: item.chapters.map((c) => ({
          url: `/view/${c.slug}`,
          name: "Chapter " + c.number,
          number: Number.isNaN(parseFloat(c.number)) ? null : parseFloat(c.number),
          date: c.created_at.time * 1000,
        })),
      }
    },

    async pages(url) {
      const { data: got } = await get("/v/" + url.split("/")[2])
      return got.images.map((src) => ({ url: full(src) }))
    },
  }
}
