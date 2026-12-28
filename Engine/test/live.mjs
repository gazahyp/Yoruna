// Tries every site for real: list, comic, chapter, first picture.  node test/live.mjs [site id or kind ...]
// It writes test/live.json. The sites are asked side by side, a few requests each.
import { readFileSync, writeFileSync } from "node:fs"
import { join } from "node:path"
import { AGENT, engine, SOURCES, web } from "./host.mjs"

const wanted = process.argv.slice(2)
const all = JSON.parse(readFileSync(process.env.SITES ?? join(SOURCES, "sites.json"), "utf8"))
const sites = all.filter((s) => !wanted.length || wanted.includes(s.id) || wanted.includes(s.kind))
const yoruna = engine(sites, web())

async function picture(page) {
  const headers = { "User-Agent": AGENT, Referer: page.referer }
  const answer = await fetch(page.url, { headers, signal: AbortSignal.timeout(20000) })
  const size = (await answer.arrayBuffer()).byteLength
  const type = answer.headers.get("content-type") ?? ""
  if (!answer.ok || size < 500 || type.startsWith("text/")) throw new Error(`picture ${answer.status} ${type} ${size}`)
}

async function check(site) {
  const got = { id: site.id, kind: site.kind, lang: site.lang }
  let step = "popular"
  try {
    const popular = await yoruna.call(site.id, "list", { order: "popular", page: 1 })
    got.popular = popular.mangas.length
    if (!got.popular) throw new Error("no comics")
    got.covers = popular.mangas.filter((m) => m.cover).length
    step = "latest"
    const latest = await yoruna.call(site.id, "list", { order: "latest", page: 1 }).catch((e) => e)
    got.latest = latest.mangas?.length ?? latest.message
    step = "search"
    const word = popular.mangas[0].title.split(/\s+/).slice(0, 2).join(" ")
    const search = await yoruna.call(site.id, "list", { page: 1, query: word }).catch((e) => e)
    got.search = search.mangas?.length ?? search.message
    let failure
    for (const comic of popular.mangas.slice(0, 3)) {
      try {
        step = "manga"
        got.url = comic.url
        const { manga, chapters } = await yoruna.call(site.id, "manga", { url: comic.url, title: comic.title })
        got.title = manga.title
        got.about = [manga.author && "author", manga.summary && "summary", manga.status, manga.cover && "cover", manga.tags.length]
        got.chapters = chapters.length
        if (!chapters.length) throw new Error("no chapters")
        got.dates = chapters.filter((c) => c.date).length
        got.numbers = chapters.filter((c) => c.number !== null).length
        got.first = `${chapters[0].name} | ${chapters[0].number} | ${new Date(chapters[0].date).toISOString().slice(0, 10)}`
        step = "pages"
        const pages = await yoruna.call(site.id, "pages", { url: chapters.at(-1).url })
        got.pages = pages.length
        step = "picture"
        await picture(pages[Math.min(1, pages.length - 1)])
        failure = null
        break
      } catch (error) {
        failure = error
      }
    }
    if (failure) throw failure
    got.ok = true
  } catch (error) {
    got.error = `${step}: ${error.message}${error.cause ? " " + error.cause.code : ""}`
  }
  return got
}

const limit = setTimeout(() => finish(), 60000)
const results = []
function finish() {
  clearTimeout(limit)
  for (const site of sites) {
    if (!results.some((r) => r.id === site.id)) results.push({ id: site.id, kind: site.kind, lang: site.lang, error: "slow" })
  }
  results.sort((a, b) => a.id.localeCompare(b.id))
  writeFileSync(process.env.OUT ?? "live.json", JSON.stringify(results, null, 1))
  for (const r of results.filter((r) => r.ok)) {
    console.log(
      `OK ${r.id} ${r.kind} pop=${r.popular}/${r.covers} new=${r.latest} find=${r.search} ch=${r.chapters} d=${r.dates} n=${r.numbers} ` +
        `pg=${r.pages} [${r.about.join(",")}] ${r.first}`,
    )
  }
  for (const r of results.filter((r) => !r.ok)) console.log(`-- ${r.id} ${r.kind} ${r.error}`)
  console.log(`${results.filter((r) => r.ok).length} of ${results.length} work`)
  process.exit(0)
}
await Promise.all(sites.map(async (site) => results.push(await check(site))))
finish()
