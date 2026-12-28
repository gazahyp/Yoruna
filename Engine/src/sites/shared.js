/** The defaults of an engine with the differences of one site. "{super}" in a value stands for the default. */
export function pick(base, own = {}) {
  const set = { ...base }
  for (const [name, value] of Object.entries(own)) {
    set[name] = typeof value === "string" ? value.replace("{super}", base[name] ?? "") : value
  }
  return set
}

/** The first status with a word in the text: "ongoing", "completed", "hiatus", "cancelled" or "". */
export function statusFrom(value, words) {
  const v = (value ?? "").toLowerCase()
  return (v && Object.keys(words).find((name) => words[name].some((w) => v.includes(w)))) || ""
}

export const STATUS_WORDS = {
  ongoing: [
    "مستمرة", "en curso", "ongoing", "on going", "new season", "mass released", "ativo", "en cours", "đang tiến hành",
    "em lançamento", "онгоінг", "publishing", "devam ediyor", "em andamento", "in corso", "güncel", "berjalan",
    "продолжается", "updating", "lançando", "in arrivo", "emision", "مستمر", "curso", "en marcha", "publicandose",
    "publicando", "连载中", "devam etmekte", "連載中",
  ],
  completed: [
    "completed", "completo", "complété", "fini", "achevé", "terminé", "tamamlandı", "đã hoàn thành", "hoàn thành",
    "مكتملة", "завершено", "finished", "finalizad", "completata", "one-shot", "bitti", "tamat", "completado",
    "concluído", "完結", "concluido", "已完结", "bitmiş",
  ],
  cancelled: ["canceled", "cancelled", "cancelado", "cancellato", "discontinued", "dropped", "abandonné"],
  hiatus: ["hiatus", "on hold", "season end", "pausado", "en espera", "en pause", "en attente", "hiato"],
}

export const unique = (list, key) => {
  const seen = new Set()
  return list.filter((item) => !seen.has(key(item)) && seen.add(key(item)))
}
