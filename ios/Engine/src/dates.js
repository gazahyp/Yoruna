// Dates as the sites write them: by a pattern in the language of the site, or as "3 jam lalu".

const names = new Map()
function months(lang) {
  if (names.has(lang)) return names.get(lang)
  const list = []
  for (const month of ["long", "short"]) {
    for (const extra of [{}, { day: "numeric" }]) {
      let format
      try {
        format = new Intl.DateTimeFormat(`${lang}-u-ca-gregory-nu-latn`, { month, timeZone: "UTC", ...extra })
      } catch {
        format = new Intl.DateTimeFormat("en", { month, timeZone: "UTC", ...extra })
      }
      for (let i = 0; i < 12; i++) {
        const part = format.formatToParts(Date.UTC(2024, i, 9)).find((p) => p.type === "month")
        if (part && !/^\d+$/.test(part.value)) list.push([part.value.toLowerCase().replace(/\.$/, ""), i])
      }
    }
  }
  list.sort((a, b) => b[0].length - a[0].length)
  names.set(lang, list)
  return list
}

/** The time in milliseconds, or 0 when the text does not fit the pattern. */
export function byPattern(value, pattern, lang = "en") {
  let rest = (value ?? "").trim().toLowerCase()
  if (!rest) return 0
  const found = { y: 1970, M: 0, d: 1, H: 0, m: 0, s: 0 }
  let isAfternoon = null
  for (const token of pattern.match(/'[^']*'|([A-Za-z])\1*|[^A-Za-z']+/g) ?? []) {
    const kind = token[0]
    if (!/[A-Za-z]/.test(kind)) {
      for (const c of token.replace(/'/g, "").toLowerCase()) {
        if (c === " ") rest = rest.replace(/^\s+/, "")
        else if (rest.startsWith(c)) rest = rest.slice(1)
        else return 0
      }
      continue
    }
    if (kind === "M" || kind === "L") {
      if (token.length < 3) {
        const m = /^\d{1,2}/.exec(rest)
        if (!m) return 0
        found.M = Number(m[0]) - 1
        rest = rest.slice(m[0].length)
      } else {
        const name = months(lang).find(([n]) => rest.startsWith(n))
        if (!name) return 0
        found.M = name[1]
        rest = rest.slice(name[0].length)
        if (!pattern.includes(token + ".")) rest = rest.replace(/^\./, "")
      }
    } else if (kind === "E") rest = rest.replace(/^[^\s,\d]+/, "")
    else if (kind === "a") {
      isAfternoon = rest.startsWith("p")
      rest = rest.slice(2)
    } else {
      const m = (kind === "y" || kind === "u" ? (token.length === 2 ? /^\d{2}/ : /^\d{4}/) : /^\d{1,2}/).exec(rest)
      if (!m) return 0
      const n = Number(m[0])
      rest = rest.slice(m[0].length)
      if (kind === "y" || kind === "u") found.y = token.length === 2 ? 2000 + n : n
      else if (kind === "h") found.H = n % 12
      else if (kind in found) found[kind] = n
    }
  }
  if (found.M < 0 || found.M > 11 || found.d < 1 || found.d > 31) return 0
  return Date.UTC(found.y, found.M, found.d, found.H + (isAfternoon ? 12 : 0), found.m, found.s)
}

/** For a site that changed the shape of its dates: the usual shapes, in its own language and in English. */
export function byUsual(value, lang) {
  const numbers = lang === "en" ? "MM/dd/yyyy" : "dd/MM/yyyy"
  for (const pattern of ["MMMM d, yyyy", "d MMMM yyyy", numbers, "yyyy-MM-dd"]) {
    const time = byPattern(value, pattern, lang) || byPattern(value, pattern, "en")
    if (time) return time
  }
  return 0
}

export function byIso(value) {
  const time = Date.parse(value ?? "")
  return Number.isNaN(time) ? 0 : time
}

const word = (...list) => new RegExp(`(?<![\\p{L}\\p{M}])(?:${list.join("|")})`, "u")
const DAY = 86400000
// The order matters: "min" is also the start of "minggu".
const UNITS = [
  [word("year", "año", "ano", "năm", "yıl", "tahun", "سنة", "سنوات", "ปี"), 365 * DAY],
  [word("month", "mes", "tháng", "ay", "bulan", "شهر", "أشهر", "شهور", "เดือน"), 30 * DAY],
  [word("week", "semana", "tuần", "hafta", "minggu", "أسبوع", "أسابيع", "สัปดาห์"), 7 * DAY],
  [word("day", "día", "dia", "jour", "hari", "gün", "ngày", "giorni", "أيام", "天", "วัน"), DAY],
  [word("hour", "hora", "heure", "jam", "saat", "giờ", "ore", "ساعة", "ساعات", "小时", "ชั่วโมง"), DAY / 24],
  [word("minute", "minuto", "min", "menit", "dakika", "phút", "دقيقة", "دقائق", "นาที"), 60000],
  [word("second", "segundo", "sec", "detik", "saniye", "giây", "ثانية", "ثوان", "วินาที"), 1000],
]
const PAIRS = {
  "ثانيتين": "2 ثوان", "دقيقتين": "2 دقائق", "ساعتين": "2 ساعات", "يومين": "2 أيام",
  "أسبوعين": "2 أسابيع", "شهرين": "2 أشهر", "سنتين": "2 سنوات",
}

/** "3 jam lalu", "yesterday" and the like, or 0. */
export function ago(value, now = Date.now()) {
  let v = (value ?? "").trim().toLowerCase()
  for (const [pair, plain] of Object.entries(PAIRS)) v = v.replace(pair, plain)
  const today = now - (now % DAY)
  if (/^(?:today|hoje|hoy)/.test(v)) return today
  if (/^(?:yesterday|ontem|ayer|يوم واحد)/.test(v)) return today - DAY
  const amount = /\d+/.exec(v)
  if (!amount) return 0
  const unit = UNITS.find(([words]) => words.test(v))
  return unit ? now - Number(amount[0]) * unit[1] : 0
}