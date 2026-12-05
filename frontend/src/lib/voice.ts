import { ref } from "vue"
import { apiFetch } from "@/lib/hubSession"

/**
 * Glos huba (odpowiedzi AI i "Hej, Wiktor!").
 * 1. Naturalny glos z serwera: neuronowe glosy Microsoftu (Zofia) przez edge-tts - ten sam na kazdym urzadzeniu.
 * 2. Gdy serwer go nie da (brak edge-tts, offline): najladniejszy polski glos przegladarki
 *    (Edge: Zofia/Agnieszka Natural, Chrome: "Google polski", Android: glos Google), a nie robotyczna "Paulina".
 * Wybor reczny (panel Domownicy) zapamietujemy w przegladarce.
 */

/** Wartosc ustawienia dla glosow z serwera: "server:<glos edge-tts>". */
export const SERVER_VOICES = [
  { id: "server:pl-PL-ZofiaNeural", label: "Zofia – naturalny (z serwera)" },
  { id: "server:pl-PL-MarekNeural", label: "Marek – naturalny (z serwera)" },
]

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

let player: HTMLAudioElement | null = null
let serverDownUntil = 0 // backend bez edge-tts -> przez minute nie pytamy w kolko

/** Mowi tekst: naturalny glos z serwera, a gdy go nie ma - najlepszy glos przegladarki. onDone po zakonczeniu. */
export function say(text: string, onDone?: () => void): boolean {
  if (!text) return false
  const choice = chosenVoiceName.value
  if (choice === null || choice.startsWith("server:")) {
    const voice = choice?.slice("server:".length) ?? "pl-PL-ZofiaNeural"
    void sayFromServer(text, voice, onDone).then((ok) => ok || sayInBrowser(text, onDone))
    return true
  }
  return sayInBrowser(text, onDone)
}

/** false = nie da sie (brak edge-tts, offline, blokada autoodtwarzania) -> glos przegladarki. */
async function sayFromServer(text: string, voice: string, onDone?: () => void): Promise<boolean> {
  if (Date.now() < serverDownUntil) return false
  try {
    const res = await apiFetch("/api/v1/ai/tts", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ text, voice }),
    })
    if (res.status === 204) {
      serverDownUntil = Date.now() + 60_000
      return false
    }
    if (!res.ok) return false
    const url = URL.createObjectURL(await res.blob())
    stopSpeaking()
    const a = new Audio(url)
    player = a
    const end = () => {
      URL.revokeObjectURL(url)
      if (player === a) onDone?.()
    }
    a.onended = end
    a.onerror = end
    await a.play()
    return true
  } catch {
    return false
  }
}

function sayInBrowser(text: string, onDone?: () => void): boolean {
  if (!("speechSynthesis" in window)) {
    onDone?.()
    return false
  }
  const u = new SpeechSynthesisUtterance(text)
  const v = bestVoice()
  if (v) u.voice = v
  u.lang = v?.lang ?? "pl-PL"
  u.rate = 1.05
  u.pitch = 1.1 // odrobine wyzej = lzejszy, cieplejszy glos
  u.onend = () => onDone?.()
  u.onerror = () => onDone?.()
  stopSpeaking()
  speechSynthesis.speak(u)
  return true
}

function stopSpeaking() {
  player?.pause()
  player = null
  if ("speechSynthesis" in window) speechSynthesis.cancel()
}
