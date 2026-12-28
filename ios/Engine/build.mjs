// Puts the engine in one file that JavaScriptCore can run: node build.mjs
import { dirname, join } from "node:path"
import { fileURLToPath } from "node:url"
import { build } from "esbuild"

const here = dirname(fileURLToPath(import.meta.url))

await build({
  absWorkingDir: here,
  entryPoints: ["src/index.js"],
  outfile: join(dirname(here), "Yoruna", "Sources", "engine.js"),
  bundle: true,
  minify: true,
  format: "iife",
  target: "safari17",
  platform: "browser",
  mainFields: ["module", "main"],
  legalComments: "eof",
  charset: "utf8",
})
