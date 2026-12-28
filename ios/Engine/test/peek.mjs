// Shows what a site answers: node test/peek.mjs <url> [regex] [referer]
import { AGENT } from "./host.mjs"

const [url, pattern, referer] = process.argv.slice(2)
const headers = { "User-Agent": AGENT, "Accept-Language": "id,en;q=0.8" }
if (referer) headers.Referer = referer
try {
  const answer = await fetch(url, { headers, signal: AbortSignal.timeout(20000) })
  const body = await answer.text()
  const title = /<title>([^<]*)/i.exec(body)?.[1]?.trim()
  console.log(`${answer.status} ${answer.url} ${body.length} server=${answer.headers.get("server")} cf=${answer.headers.get("cf-mitigated")} | ${title}`)
  if (pattern) {
    const found = [...body.matchAll(new RegExp(pattern, "gi"))].slice(0, 6)
    for (const m of found) console.log("   " + body.slice(Math.max(0, m.index - 80), m.index + 260).replace(/\s+/g, " "))
  }
} catch (error) {
  console.log(`${url} ${error.message} ${error.cause?.code ?? ""}`)
}
