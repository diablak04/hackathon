import { ref } from "vue"

/**
 * Glos huba (odpowiedzi AI i "Hej, Wiktor!"). Zamiast domyslnego, robotycznego glosu systemu wybieramy
 * najladniejszy dostepny polski glos kobiecy: neuronowe glosy Edge (Zofia, Agnieszka), "Google polski" w Chrome,
 * glos Google na Androidzie. Wybor reczny (panel Domownicy) zapamietujemy w przegladarce.
 */
export const polishVoices = ref<SpeechSynthesisVoice[]>([])
export const chosenVoiceName = ref<string | null>(localStorage.getItem("hub.voice"))

/** Im wyzej, tym lepiej: naturalne kobiece > Google > reszta; robotyczne glosy Windows na koncu. */
function score(v: SpeechSynthesisVoice): number {
  const n = v.name.toLowerCase()
  let s = 0
  if (n.includes("natural") || n.includes("online") || n.includes("neural")) s += 50
  if (/zofia|agnieszka|ewa|maja|gosia|kasia|ola|anna/.test(n)) s += 30
  if (n.includes("google")) s += 25
  if (n.includes("female") || n.includes("kobiet")) s += 20
  if (/marek|jacek|male|m[eę][zż]czy/.test(n)) s -= 40
  if (n.includes("paulina") || n.includes("desktop")) s -= 20
  if (!v.localService) s += 5
  return s
}

function load() {
  if (!("speechSynthesis" in window)) return
  polishVoices.value = speechSynthesis
    .getVoices()
    .filter((v) => v.lang.toLowerCase().replace("_", "-").startsWith("pl"))
    .sort((a, b) => score(b) - score(a))
}

if (typeof window !== "undefined" && "speechSynthesis" in window) {
  load()
  speechSynthesis.addEventListener("voiceschanged", load) // Chrome wczytuje glosy asynchronicznie
}

export function bestVoice(): SpeechSynthesisVoice | null {
  const list = polishVoices.value
  return list.find((v) => v.name === chosenVoiceName.value) ?? list[0] ?? null
}

export function chooseVoice(name: string | null) {
  chosenVoiceName.value = name
  if (name) localStorage.setItem("hub.voice", name)
  else localStorage.removeItem("hub.voice")
}

/** Mowi tekst wybranym glosem; onDone po zakonczeniu (albo bledzie). */
export function say(text: string, onDone?: () => void): boolean {
  if (!text || !("speechSynthesis" in window)) return false
  const u = new SpeechSynthesisUtterance(text)
  const v = bestVoice()
  if (v) u.voice = v
  u.lang = v?.lang ?? "pl-PL"
  u.rate = 1.05
  u.pitch = 1.1 // odrobine wyzej = lzejszy, cieplejszy glos
  u.onend = () => onDone?.()
  u.onerror = () => onDone?.()
  speechSynthesis.cancel()
  speechSynthesis.speak(u)
  return true
}
