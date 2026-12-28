// Offline: made-up pages for made-up sites. Real sites are looked at with live.mjs.
import assert from "node:assert/strict"
import { readFileSync } from "node:fs"
import { join } from "node:path"
import test from "node:test"
import { engine, SOURCES } from "./host.mjs"

const HOME = "https://uji.test"
const themesia = { id: "id.uji", name: "Uji", lang: "id", url: HOME, kind: "MangaThemesia" }
const madara = { id: "en.uji", name: "Uji", lang: "en", url: HOME, kind: "Madara" }

/** An engine for one site whose pages are `{ "METHOD address": html }`. */
function site(item, pages) {
  const asked = []
  const made = engine([item], (request) => {
    asked.push(request)
    const page = pages[`${request.method} ${request.url}`]
    if (page instanceof Error) throw page
    if (page === undefined) return { status: 404, url: request.url, headers: {}, body: "" }
    return { status: 200, url: request.url, headers: {}, body: page, ...(page.status ? page : {}) }
  })
  return { asked, call: (action, input) => made.call(item.id, action, input) }
}

const fails = (kind) => (error) => (assert.equal(error.kind, kind), true)

const themesiaList = `<div class="listupd">
  <div class="bs"><div class="bsx"><a href="${HOME}/manga/hujan/" title="Hujan Malam">
    <img src="data:image/gif;base64,AA" data-src="/sampul/hujan.jpg"></a></div></div>
  <div class="bs"><div class="bsx"><a href="${HOME}/manga/angin/" title="Angin"><img src="${HOME}/sampul/angin.jpg"></a></div></div>
</div><div class="pagination"><a class="next" href="?page=2">Next</a></div>`

const themesiaManga = `<div class="bigcontent"><div class="thumb"><img src="${HOME}/sampul/hujan.jpg"></div>
  <h1 class="entry-title">Hujan Malam</h1><div class="desc"><p>Cerita tentang hujan.</p></div>
  <div class="tsinfo"><div class="imptdt">Status <i>Ongoing</i></div><div class="imptdt">Author <i>Sari</i></div></div>
  <span class="mgen"><a>Drama</a><a>Romance</a></span></div>
  <div id="chapterlist"><ul>
  <li><a href="${HOME}/hujan-chapter-12-5/"><span class="chapternum">Chapter 12.5</span><span class="chapterdate">March 4, 2025</span></a></li>
  <li><a href="${HOME}/hujan-chapter-1/"><span class="chapternum">Chapter 1</span><span class="chapterdate">January 2, 2025</span></a></li>
  </ul></div>`

test("a MangaThemesia list has names, pictures and a next page", async () => {
  const uji = site(themesia, { [`GET ${HOME}/manga/?page=1&order=popular`]: themesiaList })
  const list = await uji.call("list", { order: "popular", page: 1 })
  assert.deepEqual(list.mangas.map((m) => [m.url, m.title, m.cover]), [
    ["/manga/hujan/", "Hujan Malam", `${HOME}/sampul/hujan.jpg`],
    ["/manga/angin/", "Angin", `${HOME}/sampul/angin.jpg`],
  ])
  assert.equal(list.hasMore, true)
  assert.equal(uji.asked[0].headers.Referer, `${HOME}/`)
})

test("a search asks for the words, and the last page has no next one", async () => {
  const uji = site(themesia, { [`GET ${HOME}/manga/?title=hujan&page=2&order=`]: themesiaList.split('<div class="pagination">')[0] })
  const list = await uji.call("list", { order: "popular", page: 2, query: "hujan" })
  assert.equal(list.mangas.length, 2)
  assert.equal(list.hasMore, false)
})

test("a MangaThemesia comic has its details and chapters", async () => {
  const uji = site(themesia, { [`GET ${HOME}/manga/hujan/`]: themesiaManga })
  const { manga, chapters } = await uji.call("manga", { url: "/manga/hujan/", title: "Hujan Malam" })
  assert.equal(manga.title, "Hujan Malam")
  assert.equal(manga.author, "Sari")
  assert.equal(manga.status, "ongoing")
  assert.match(manga.summary, /Cerita tentang hujan/)
  assert.deepEqual(manga.tags, ["Drama", "Romance"])
  assert.deepEqual(chapters.map((c) => [c.url, c.number]), [["/hujan-chapter-12-5/", 12.5], ["/hujan-chapter-1/", 1]])
  assert.equal(new Date(chapters[0].date).getUTCFullYear(), 2025)
})

test("pages come from the pictures or else from the script", async () => {
  const uji = site(themesia, {
    [`GET ${HOME}/satu/`]: `<div id="readerarea"><img src="${HOME}/1.jpg"><img data-src="${HOME}/2.jpg" src="x.gif"></div>`,
    [`GET ${HOME}/dua/`]: `<div id="readerarea"></div><script>ts_reader.run({"sources":[{"images":["https:\\/\\/uji.test\\/a.jpg","/b.jpg"]}]});</script>`,
    [`GET ${HOME}/kosong/`]: `<div id="readerarea"></div>`,
  })
  const one = await uji.call("pages", { url: "/satu/" })
  assert.deepEqual(one.map((p) => p.url), [`${HOME}/1.jpg`, `${HOME}/2.jpg`])
  assert.ok(one.every((p) => p.referer.startsWith(HOME)))
  assert.deepEqual((await uji.call("pages", { url: "/dua/" })).map((p) => p.url), [`${HOME}/a.jpg`, `${HOME}/b.jpg`])
  await assert.rejects(uji.call("pages", { url: "/kosong/" }), fails("changed"))
})

test("Madara lists, chapters and pages are read", async () => {
  const card = (n) => `<div class="page-item-detail"><img data-src="${HOME}/${n}.jpg"><div class="post-title"><a href="${HOME}/manga/k${n}/">Komik ${n}</a></div></div>`
  const uji = site(madara, {
    [`POST ${HOME}/wp-admin/admin-ajax.php`]: Array.from({ length: 25 }, (_, n) => card(n)).join(""),
    [`GET ${HOME}/manga/k1/`]: `<div class="post-title"><h1>Komik 1</h1></div><div class="summary-content">OnGoing</div>
      <ul><li class="wp-manga-chapter"><a href="${HOME}/manga/k1/chapter-2/">Chapter 2</a><span class="chapter-release-date">March 4, 2025</span></li></ul>`,
    [`GET ${HOME}/manga/k1/chapter-2/`]: `<div class="page-break"><img src=" ${HOME}/p1.jpg "></div>`,
    [`GET ${HOME}/manga/k1/chapter-3/`]: `<div id="chapter-protector-data"></div>`,
  })
  const list = await uji.call("list", { order: "popular", page: 1 })
  assert.equal(list.mangas.length, 25)
  assert.equal(list.hasMore, true)
  assert.match(uji.asked[0].body, /action=madara_load_more/)
  const { manga, chapters } = await uji.call("manga", { url: "/manga/k1/", title: "Komik 1" })
  assert.equal(manga.status, "ongoing")
  assert.equal(chapters.length, 1)
  assert.equal(chapters[0].number, 2)
  assert.deepEqual((await uji.call("pages", { url: chapters[0].url })).map((p) => p.url), [`${HOME}/p1.jpg`])
  await assert.rejects(uji.call("pages", { url: "/manga/k1/chapter-3/" }), fails("locked"))
})

test("every failure has its own reason", async () => {
  const address = `GET ${HOME}/x/`
  const reason = async (page, kind) =>
    assert.rejects(site(themesia, { [address]: page }).call("pages", { url: "/x/" }), fails(kind))
  await reason({ status: 403, body: "" }, "browser")
  await reason({ status: 503, body: "<title>Just a moment...</title>" }, "browser")
  await reason({ status: 500, body: "" }, "http")
  await reason(new Error("-1009"), "offline")
  await assert.rejects(engine([themesia], () => ({})).call("id.lain", "pages", { url: "/x/" }), fails("missing"))
})

test("the number of a chapter is found in its name", () => {
  const { numberIn } = engine([], () => ({}))
  assert.equal(numberIn("Vol.2 Ch. 12.5: Hujan", "Uji"), 12.5)
  assert.equal(numberIn("Chapter 12-5", "Uji"), 12.5)
  assert.equal(numberIn("Chapter 12,5", "Uji"), 12.5)
})

test("the list of the app only holds sites that the engine knows", async () => {
  const sites = JSON.parse(readFileSync(join(SOURCES, "sites.json"), "utf8"))
  assert.equal(new Set(sites.map((s) => s.id)).size, sites.length)
  const made = engine(sites, () => { throw new Error("offline") })
  for (const item of sites) {
    assert.match(item.url, /^https:\/\/[^/]+(\/.*[^/])?$/, item.id)
    await assert.rejects(made.call(item.id, "list", { order: "popular", page: 1 }), (error) => {
      assert.equal(error.kind, "offline", `${item.id}: ${error.message}`)
      return true
    })
  }
})
