// Runs the built engine the way the app does: alone in an empty world, with only the two native functions.
import { readFileSync } from "node:fs"
import { dirname, join } from "node:path"
import { fileURLToPath } from "node:url"
import vm from "node:vm"

export const SOURCES = join(dirname(dirname(dirname(fileURLToPath(import.meta.url)))), "Yoruna", "Sources")
export const AGENT =
  "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) " +
  "Version/18.5 Mobile/15E148 Safari/604.1"

/** `reply(request)` gives `{status, url, headers, body}` or throws. */
export function engine(sites, reply) {
  const waiting = new Map()
  let lastId = 0
  const world = vm.createContext({})
  world.nativeFetch = (id, text) => {
    Promise.resolve()
      .then(() => reply(JSON.parse(text)))
      .then(
        (answer) => world.Yoruna.answered(id, JSON.stringify(answer)),
        (error) => world.Yoruna.answered(id, JSON.stringify({ error: String(error.cause?.code ?? error.message) })),
      )
  }
  world.nativeDone = (id, text) => {
    const { done, fail } = waiting.get(id)
    waiting.delete(id)
    const { value, error } = JSON.parse(text)
    if (error) fail(Object.assign(new Error(`${error.kind}: ${error.detail}`), error))
    else done(value)
  }
  vm.runInContext(readFileSync(join(SOURCES, "engine.js"), "utf8"), world)
  world.Yoruna.start(JSON.stringify(sites))
  return {
    numberIn: (name, title) => world.Yoruna.numberIn(name, title),
    call: (site, action, input) =>
      new Promise((done, fail) => {
        const id = ++lastId
        waiting.set(id, { done, fail })
        world.Yoruna.call(id, site, action, JSON.stringify(input))
      }),
  }
}

/** Real requests, with the cookies that a phone would keep. */
export function web(seconds = 20) {
  const jars = new Map()
  return async (request) => {
    const host = new URL(request.url).host
    const jar = jars.get(host) ?? new Map()
    jars.set(host, jar)
    const headers = { "User-Agent": AGENT, "Accept-Language": "id,en;q=0.8", ...request.headers }
    if (jar.size) headers.Cookie = [...jar].map(([k, v]) => `${k}=${v}`).join("; ")
    const answer = await fetch(request.url, {
      method: request.method, headers, body: request.body, signal: AbortSignal.timeout(seconds * 1000),
    })
    for (const line of answer.headers.getSetCookie()) {
      const [, name, value] = /^([^=;]+)=([^;]*)/.exec(line) ?? []
      if (name) jar.set(name.trim(), value)
    }
    return { status: answer.status, url: answer.url, headers: {}, body: await answer.text() }
  }
}
