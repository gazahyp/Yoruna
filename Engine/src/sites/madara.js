import { ask, encode, lastPart, local, pathOf, SiteError } from "../web.js"
import { attr, has, open, ownText, Page, text } from "../page.js"
import { ago, byPattern, byUsual } from "../dates.js"
import { pick, statusFrom, unique } from "./shared.js"

const BASE = {
  chapterMode: "MangaPage",
  mangaSubString: "manga",
  archivePathFromHome: false,
  filterNonMangaItems: true,
  archiveSelector: "div.page-item-detail, .manga__item, .c-tabs-item__content",
  searchCardSelector: ".c-tabs-item__content",
  archiveUrlSelector: ".post-title a",
  titleHasTypeSuffix: false,
  mangaDetailsSelectorTitle: "div.post-title h3, div.post-title h1, #manga-title > h1",
  mangaDetailsSelectorAuthor: "div.author-content > a, div.manga-authors > a",
  mangaDetailsSelectorArtist: "div.artist-content > a",
  mangaDetailsSelectorStatus: "div.summary-content, div.summary-heading:contains(Status) + div",
  mangaDetailsSelectorDescription:
    "div.description-summary div.summary__content, div.summary_content div.post-content_item > h5 + div, " +
    "div.summary_content div.manga-excerpt",
  mangaDetailsSelectorThumbnail: "div.summary_image img",
  mangaDetailsSelectorGenre: "div.genres-content a",
  seriesTypeSelector: ".post-content_item:contains(Type) .summary-content",
  chapterListSelector: "li.wp-manga-chapter",
  chapterNameSelector: null,
  chapterUrlSelector: "a",
  chapterDateSelector: "span.chapter-release-date",
  pageListParseSelector:
    "div.page-break, li.blocks-gallery-item, .reading-content .text-left:not(:has(.blocks-gallery-item))",
  chapterDateFormat: ["MMMM d, yyyy", "en"],
  chapterDatesWithoutYear: false,
  chapterAjaxPaginatedParam: "t",
  ajaxTemplate: "madara-core/content/content-archive",
  pageSize: 25,
  nextPageSelector: "div.nav-previous, a.nextpostslink, #navigation-ajax",
  orderQueryParameter: "m_orderby",
  searchQueryParameter: "s",
  supportsSearchPaging: true,
}

const WORDS = {
  completed: [
    "completed", "completo", "completado", "concluído", "concluido", "finalizado", "achevé", "terminé", "hoàn thành",
    "مكتملة", "مكتمل", "已完结", "tamamlandı", "đã hoàn thành", "завершено", "tamamlanan", "complété", "tamat",
  ],
  ongoing: [
    "ongoing", "on going", "updating", "продолжается", "em lançamento", "em andamento", "en cours", "ativo", "lançando",
    "đang tiến hành", "còn nữa", "devam ediyor", "in corso", "in arrivo", "مستمرة", "مستمر", "en curso", "emision",
    "curso", "en marcha", "publicandose", "publicándose", "en emisión", "连载中", "đang làm", "em postagem",
    "devam eden", "em progresso", "atualizações semanais", "виходить", "đang ra", "berjalan",
  ],
  hiatus: [
    "on hold", "hiatus", "pausado", "en espera", "durduruldu", "beklemede", "đang chờ", "متوقف", "en pause",
    "заморожено", "en attente", "tạm dừng",
  ],
  cancelled: [
    "canceled", "cancelled", "cancelado", "iptal edildi", "đã hủy", "ملغي", "annulé", "abandonné", "заброшено",
  ],
}
const XHR = { "X-Requested-With": "XMLHttpRequest" }
const DAY = 86400000

/** The largest picture of a srcset. */
function largest(value) {
  const list = value
    .split(",")
    .map((part) => part.trim().split(/\s+/))
    .filter(([url]) => /^https?:\/\//.test(url))
  const sized = list.map(([url, size]) => [url, parseFloat(size)]).filter(([, n]) => n > 0)
  return (sized.sort((a, b) => b[1] - a[1])[0] ?? list[0])?.[0] ?? ""
}

function image(page, node) {
  if (!node) return ""
  const name = ["data-src", "data-lazy-src", "data-lzl-src", "data-cfsrc", "data-manga-src"].find((n) => has(node, n))
  if (name) return page.link(node, name)
  return (has(node, "srcset") && largest(attr(node, "srcset"))) || page.link(node, "src")
}

export default (site) => {
  const set = pick(BASE, site.set)
  const ajax = site.url + "/wp-admin/admin-ajax.php"
  let home = null

  async function folder() {
    if (!set.archivePathFromHome) return `/${set.mangaSubString}/`
    if (!home) {
      const page = await open(site, site.url + "/")
      const links = page.all(set.archiveSelector).map((card) => page.link(page.one(set.archiveUrlSelector, card)))
      const link = links.find(Boolean)
      if (!link) throw new SiteError("changed", "home")
      home = `/${pathOf(link).split("/")[1]}/`
    }
    return home
  }

  function cards(page, selector = set.archiveSelector) {
    const mangas = page.all(selector).map((card) => {
      const link = page.one(set.archiveUrlSelector, card)
      const url = page.link(link)
      return url ? { url: local(site.url, url), title: text(link), cover: image(page, page.one("img", card)) } : null
    })
    return unique(mangas.filter(Boolean), (m) => m.url)
  }

  async function ajaxList(number, sort, query = "", byOtherName = false) {
    const form = [
      ["action", "madara_load_more"], ["page", number - 1], ["template", set.ajaxTemplate], ["vars[paged]", "1"],
      ["vars[template]", "archive"], ["vars[posts_per_page]", set.pageSize], ["vars[post_type]", "wp-manga"],
      ["vars[post_status]", "publish"], ["vars[manga_archives_item_layout]", "big_thumbnail"],
    ]
    if (set.filterNonMangaItems) {
      form.push(["vars[meta_query][0][key]", "_wp_manga_chapter_type"], ["vars[meta_query][0][value]", "manga"])
    }
    if (sort) form.push(["vars[orderby]", "meta_value_num"], ["vars[meta_key]", sort], ["vars[order]", "DESC"])
    if (byOtherName) {
      form.push(
        ["vars[meta_query][alternative][key]", "_wp_manga_alternative"],
        ["vars[meta_query][alternative][value]", query],
        ["vars[meta_query][alternative][compare]", "LIKE"],
      )
    } else if (query) form.push(["vars[s]", query])
    const page = await open(site, ajax, { form, headers: XHR })
    return { mangas: cards(page), hasMore: page.all(set.archiveSelector).length === set.pageSize }
  }

  async function pageList(number, order) {
    const path = `${await folder()}${number > 1 ? `page/${number}/` : ""}`
    const page = await open(site, `${site.url}${path}?${encode([[set.orderQueryParameter, order]])}`)
    return { mangas: cards(page), hasMore: !!page.one(set.nextPageSelector) }
  }

  function time(value) {
    if (set.chapterDatesWithoutYear) {
      const m = /^(\d{2})\/(\d{2})$/.exec(value)
      if (m) {
        const year = new Date().getUTCFullYear()
        const date = Date.UTC(year, m[1] - 1, m[2])
        return date > Date.now() ? Date.UTC(year - 1, m[1] - 1, m[2]) : date
      }
    }
    return ago(value) || byPattern(value, ...set.chapterDateFormat) || byUsual(value, site.lang)
  }

  function chaptersOn(page, mangaPath) {
    const list = []
    for (const row of page.all(set.chapterListSelector)) {
      const link = page.one(set.chapterUrlSelector, row)
      if (!link || /^\s*(?:#|javascript:)/.test(attr(link, "href"))) continue
      const slug = lastPart(pathOf(page.link(link)))
      if (!slug) continue
      const stamp =
        attr(page.one("img:not(.thumb)", row), "alt") ||
        attr(page.one("span a", row), "title") ||
        page.text(set.chapterDateSelector, row)
      list.push({
        url: `${mangaPath.replace(/\/+$/, "")}/${slug}/`,
        name: (set.chapterNameSelector && page.text(set.chapterNameSelector, row)) || text(link),
        date: time(stamp),
      })
    }
    if (set.chapterDatesWithoutYear) {
      let newer = Infinity
      for (const chapter of list) {
        if (!chapter.date) continue
        while (chapter.date > newer) {
          const d = new Date(chapter.date)
          chapter.date = Date.UTC(d.getUTCFullYear() - 1, d.getUTCMonth(), d.getUTCDate())
        }
        newer = chapter.date - (chapter.date % DAY)
      }
    }
    return list
  }

  function postId(page) {
    const id =
      attr(page.one("[id^=manga-chapters-holder]"), "data-id") ||
      attr(page.one("input.rating-post-id"), "value") ||
      attr(page.one("a[data-post]"), "data-post") ||
      /[?&]p=(\d+)/.exec(attr(page.one("link[rel=shortlink]"), "href"))?.[1]
    if (!id) throw new SiteError("changed", "id")
    return id
  }

  async function chaptersOf(page) {
    const path = pathOf(page.url)
    const headers = { ...XHR, Referer: page.url }
    const address = `${site.url}${path.replace(/\/+$/, "")}/ajax/chapters/`
    const post = async (url, form) => chaptersOn(await open(site, url, { form, headers }), path)
    switch (set.chapterMode) {
      case "AdminAjax":
        return post(ajax, [["action", "manga_get_chapters"], ["manga", postId(page)]])
      case "AdminAjaxGetChapters": {
        const form = [["action", "wp-manga-get-chapters"], ["manga_id", postId(page)], ["offset", "0"]]
        const answer = await ask(site, ajax, { form, headers, json: true })
        return chaptersOn(new Page(answer.data?.html ?? "", site.url + "/"), path)
      }
      case "MangaAjax":
        return post(address, [])
      case "MangaAjaxQuery":
        return post(site.url + "/index.php", [
          ["manga-core", lastPart(path)], ["manga_ajax", "1"], ["maction", "get_chapters"],
        ])
      case "MangaAjaxPaginated": {
        const all = []
        for (let number = 1; number < 200; number++) {
          const url = `${address}?${set.chapterAjaxPaginatedParam}=${number}`
          const answer = await ask(site, url, { form: [], headers, allow: [404] })
          if (answer.status === 404) break
          const more = chaptersOn(new Page(answer.body, answer.url), path)
          if (!more.length || more.at(-1).url === all.at(-1)?.url) break
          all.push(...more)
        }
        return all
      }
      default:
        return chaptersOn(page, path)
    }
  }

  return {
    popular: (number) => (set.noAjax ? pageList(number, "views") : ajaxList(number, "_wp_manga_views")),
    latest: (number) => (set.noAjax ? pageList(number, "latest") : ajaxList(number, "_latest_update")),

    async search(number, query) {
      if (!set.noAjax) {
        const found = await Promise.all([ajaxList(number, null, query), ajaxList(number, null, query, true)])
        return {
          mangas: unique(found.flatMap((f) => f.mangas), (m) => m.url),
          hasMore: found.some((f) => f.hasMore),
        }
      }
      const pairs = [[set.searchQueryParameter, query], ["post_type", "wp-manga"]]
      const page = await open(site, `${site.url}/${number > 1 ? `page/${number}/` : ""}?${encode(pairs)}`)
      const list = cards(page)
      return {
        mangas: list.length ? list : cards(page, set.searchCardSelector),
        hasMore: set.supportsSearchPaging && !!page.one(set.nextPageSelector),
      }
    },

    async manga(url) {
      const page = await open(site, site.full(url))
      const heading = page.one(set.mangaDetailsSelectorTitle)
      if (!heading) throw new SiteError("changed", "details")
      const title = ownText(heading) || text(heading)
      const people = (selector) =>
        page.all(selector).map(text).filter((n) => n && !/updating|atualizando/i.test(n)).join(", ")
      const type = page.text(set.seriesTypeSelector)
      const tags = page.all(set.mangaDetailsSelectorGenre).map(text).filter(Boolean)
      return {
        title: set.titleHasTypeSuffix ? title.replace(/\s*>>(?:\s*\S+)?$/, "") : title,
        author: people(set.mangaDetailsSelectorAuthor),
        artist: people(set.mangaDetailsSelectorArtist),
        summary: page.story(page.one(set.mangaDetailsSelectorDescription)),
        tags: type ? [...tags, type] : tags,
        status: statusFrom(text(page.all(set.mangaDetailsSelectorStatus).at(-1)), WORDS),
        cover: image(page, page.one(set.mangaDetailsSelectorThumbnail)),
        chapters: await chaptersOf(page),
      }
    },

    async pages(url) {
      let page = await open(site, site.full(url))
      if (page.one("#single-pager")) page = await open(site, site.full(url) + "?style=list")
      // The page list is locked on purpose here: say so instead of opening it.
      if (page.one("#chapter-protector-data")) throw new SiteError("locked")
      const list = page.all(set.pageListParseSelector).map((box) => image(page, page.one("img", box))).filter(Boolean)
      if (!list.length && page.one(".content-blocked.login-required")) throw new SiteError("login")
      return list.map((src) => ({ url: src, referer: page.url }))
    },
  }
}
