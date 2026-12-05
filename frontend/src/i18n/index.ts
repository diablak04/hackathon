import { ref } from "vue"
import { pl } from "./pl"

export type LocaleCode = "pl"

const dictionaries = { pl }
const currentLocale = ref<LocaleCode>("pl")

function resolvePath(obj: Record<string, unknown>, path: string): string {
  const parts = path.split(".")
  let cur: unknown = obj
  for (const part of parts) {
    if (cur && typeof cur === "object" && part in cur) {
      cur = (cur as Record<string, unknown>)[part]
    } else {
      return path
    }
  }
  return typeof cur === "string" ? cur : path
}

export function t(path: string, params?: Record<string, string | number>): string {
  let str = resolvePath(dictionaries[currentLocale.value] as unknown as Record<string, unknown>, path)
  if (params) {
    for (const [k, v] of Object.entries(params)) {
      str = str.replaceAll("{" + k + "}", String(v))
    }
  }
  return str
}

export function useI18n() {
  return {
    locale: currentLocale,
    t,
  }
}
