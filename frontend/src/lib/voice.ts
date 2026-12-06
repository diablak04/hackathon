import { ref } from "vue"
import { hubSession } from "@/lib/hubSession"
import { getBackendHttpUrl } from "@/lib/api"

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

/**
 * false = nie da sie (brak edge-tts, offline, brak biletu) -> glos przegladarki.
 * <audio src> gra strumieniowo: zaczyna mowic od pierwszego kawalka MP3, nie czeka na caly plik.
 */
function sayFromServer(text: string, voice: string, onDone?: () => void): Promise<boolean> {
  if (Date.now() < serverDownUntil || !hubSession.value) return Promise.resolve(false)
  const q = new URLSearchParams({ text, voice, s: hubSession.value })
  stopSpeaking()
  const a = new Audio(`${getBackendHttpUrl()}/api/v1/ai/tts?${q}`)
  player = a
  pendingDone = onDone ?? null
  return new Promise((resolve) => {
    let started = false
    a.onplaying = () => {
      started = true
      resolve(true)
    }
    a.onended = () => player === a && finish(onDone)
    a.onerror = () => {
      if (started) {
        if (player === a) finish(onDone)
        return
      }
      if (pendingDone === onDone) pendingDone = null // zaraz przejmie glos przegladarki
      serverDownUntil = Date.now() + 60_000 // 204 (brak edge-tts) albo blad - na minute glos przegladarki
      resolve(false)
    }
    a.play().catch(() => {
      if (!started) {
        if (pendingDone === onDone) pendingDone = null
        resolve(false)
      }
    })
  })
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
  u.onend = () => finish(onDone)
  u.onerror = () => finish(onDone)
  stopSpeaking()
  pendingDone = onDone ?? null
  speechSynthesis.speak(u)
  return true
}

/** Koniec biezacej wypowiedzi - wolany ZAWSZE (skonczyla sie, blad albo przerwala ja kolejna), inaczej nasluch zostalby wstrzymany. */
let pendingDone: (() => void) | null = null
function finish(cb?: () => void) {
  if (cb && pendingDone === cb) pendingDone = null
  cb?.()
}

function stopSpeaking() {
  const done = pendingDone
  pendingDone = null
  player?.pause()
  player = null
  if ("speechSynthesis" in window) speechSynthesis.cancel()
  done?.()
}
