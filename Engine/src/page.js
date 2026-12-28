// HTML pages, read the way jsoup reads them, because the selectors come from the Android extensions.
import { load } from "cheerio"
import { ask, resolve } from "./web.js"

const BLOCK = new Set(
  ("address article aside blockquote body br center dd details dir div dl dt fieldset figcaption figure footer form " +
    "h1 h2 h3 h4 h5 h6 head header hr html li main menu nav ol p pre section summary table tbody td tfoot th thead tr ul video")
    .split(" "),
)
const HIDDEN = new Set(["script", "style", "template"])

function gather(node, out) {
  for (const child of node.children ?? []) {
    if (child.type === "text") out.push(child.data)
    else if (child.type === "tag" && !HIDDEN.has(child.name)) {
      const block = BLOCK.has(child.name)
      if (block) out.push(" ")
      gather(child, out)
      if (block) out.push(" ")
    }
  }
  return out
}
const flat = (parts) => parts.join("").replace(/[\s\u00a0]+/g, " ").trim()

export const text = (node) => (node ? flat(gather(node, [])) : "")
export const ownText = (node) =>
  node
    ? flat(node.children.map((c) => (c.type === "text" ? c.data : c.name === "br" ? " " : "")))
    : ""
export const data = (node) => (node?.children ?? []).map((c) => c.data ?? "").join("")
export const has = (node, name) => node?.attribs?.[name] !== undefined
export const attr = (node, name) => node?.attribs?.[name] ?? ""

const without = (s) => s.replace(/^(['"])(.*)\1$/s, "$2")
const OPTIONS = {
  pseudos: {
    contains: (node, part) => text(node).toLowerCase().includes(without(part).toLowerCase()),
    containsown: (node, part) => ownText(node).toLowerCase().includes(without(part).toLowerCase()),
    containsdata: (node, part) => data(node).toLowerCase().includes(without(part).toLowerCase()),
    matchesown: (node, part) => new RegExp(part).test(ownText(node)),
  },
}

export class Page {
  constructor(html, url) {
    this.url = url
    this.html = html
    this.$ = load(html, OPTIONS)
  }

  all(selector, root) {
    return root ? this.$(root).find(selector).toArray() : this.$(selector).toArray()
  }

  one(selector, root) {
    return this.all(selector, root)[0] ?? null
  }

  text(selector, root) {
    return text(this.one(selector, root))
  }

  link(node, name = "href") {
    return resolve(this.url, attr(node, name))
  }

  /** The paragraphs of a node, with an empty line between them. */
  story(node) {
    if (!node) return ""
    const lines = this.all("p", node).map(text).filter(Boolean)
    return lines.length ? lines.join("\n\n") : text(node)
  }
}

export async function open(site, url, options) {
  const answer = await ask(site, url, options)
  return new Page(answer.body, answer.url || url)
}