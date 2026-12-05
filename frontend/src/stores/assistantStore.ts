import { defineStore } from "pinia"
import { computed, ref, watch } from "vue"
import { apiFetch, HubDeniedError, hubSession, reportDenial } from "@/lib/hubSession"
import { WakeWordClient, chime } from "@/lib/wakeWord"
import { useHomeStore } from "@/stores/homeStore"
import { useFaceIdStore } from "@/stores/faceIdStore"
import { WakeListener, type Utterance } from "@/lib/wakeListener"
import { say } from "@/lib/voice"

/**
 * Asystent AI huba: nagranie z mikrofonu -> /api/v1/ai/voice (Whisper + Qwen) albo tekst -> /api/v1/ai/command.
 * Kto mowi, backend wie z biletu Face ID - AI dziala w granicach uprawnien osob przy hubie.
 */
export interface DoneAction {
  kind: string
  deviceId: string | null
  on: boolean | null
  value: number | null
  automationId: string | null
  summary: string
}

export interface AssistantReply {
  ok: boolean
  text: string | null // co uslyszal (transkrypcja) albo wpisane polecenie
  reply: string
  source: string | null
  done: DoneAction[]
  denied: string[]
  error: string | null
  /** Na co rodzic moze dac zgode PIN-em (np. WATCH_TV) - wtedy pokazujemy klawiature PIN. */
  approvable?: string[]
}

export interface HubAutomation {
  id: string
  summary: string
  command: string
  ownerName: string | null
  repeat: string
  status: string
  nextFire: string | null
}

/** Pokoj, w ktorym wisi tablet - "zgas swiatlo" bez pokoju dotyczy tego pokoju. */
const HUB_ROOM = "Salon"
const HOLD_HINT = "Przytrzymaj i powiedz, co zrobić"
const ARMED_MS = 8000 // po samym "Hej Dom" tyle czekamy na polecenie
const WAKE_GAP_MS = 2500 // najwyzej jedna wypowiedz do STT na tyle ms (limit Groq ~20/min)

export const useAssistantStore = defineStore("assistant", () => {
  const home = useHomeStore()
  const recording = ref(false)
  const busy = ref(false)
  const last = ref<AssistantReply | null>(null)
  const automations = ref<HubAutomation[]>([])
  const panelOpen = ref(false)

  const face = useFaceIdStore()
  /** Nasluch "Hej Dom" (wl/wyl w panelu Domownicy); dziala tylko przy odblokowanym hubie. */
  const wakeEnabled = ref(localStorage.getItem("hub.wake") !== "0")
  const speaking = ref(false)
  /** Slowo wybudzajace na ekranie: "Hey Jarvis" (openWakeWord na serwerze) albo "Hej Dom" (Whisper, zapas). */
  const wakeLabel = ref("Hej Dom")
  let speakId = 0

  let mic: MediaStream | null = null
  let rec: MediaRecorder | null = null
  let chunks: Blob[] = []
  let startedAt = 0

  const listening = computed(() => wakeEnabled.value && !face.locked)
  const idleHint = () => (listening.value ? `Powiedz „${wakeLabel.value}…” albo przytrzymaj` : HOLD_HINT)
  home.voiceHint = HOLD_HINT

  async function microphone() {
    mic ??= await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true } })
    return mic
  }

  function setVoice(state: "idle" | "listening" | "processing", hint: string) {
    home.voiceState = state
    home.voiceHint = hint
  }

  async function startRecording() {
    if (recording.value || busy.value) return
    try {
      await microphone()
      const mime = ["audio/webm;codecs=opus", "audio/webm", "audio/mp4"].find((m) => MediaRecorder.isTypeSupported(m))
      rec = new MediaRecorder(mic!, mime ? { mimeType: mime } : undefined)
      chunks = []
      rec.ondataavailable = (e) => e.data.size && chunks.push(e.data)
      rec.start()
      startedAt = Date.now()
      recording.value = true
      setVoice("listening", "Słucham… puść, aby wysłać")
    } catch (e) {
      setVoice("idle", "Brak dostępu do mikrofonu: " + (e as Error).message)
    }
  }

  async function stopRecording() {
    if (!recording.value || !rec) return
    recording.value = false
    const r = rec
    const durationMs = Date.now() - startedAt
    await new Promise<void>((resolve) => {
      r.onstop = () => resolve()
      r.stop()
    })
    if (durationMs < 400) {
      setVoice("idle", "Za krótko – przytrzymaj i mów")
      setTimeout(() => home.voiceState === "idle" && setVoice("idle", idleHint()), 2500)
      return
    }
    const blob = new Blob(chunks, { type: r.mimeType || "audio/webm" })
    const f = new FormData()
    f.append("audio", blob, "polecenie." + (blob.type.includes("mp4") ? "m4a" : "webm"))
    f.append("durationMs", String(durationMs))
    f.append("room", HUB_ROOM)
    await send(() => apiFetch("/api/v1/ai/voice", { method: "POST", body: f }))
  }

  async function sendText(text: string) {
    if (!text.trim() || busy.value) return
    await send(() =>
      apiFetch("/api/v1/ai/command", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ text: text.trim(), room: HUB_ROOM }),
      }),
    )
  }

  async function send(call: () => Promise<Response>) {
    busy.value = true
    setVoice("processing", "Myślę…")
    try {
      const res = await call()
      showReply((await res.json()) as AssistantReply)
    } catch (e) {
      if (!(e instanceof HubDeniedError)) {
        last.value = { ok: false, text: null, reply: "Nie mogę połączyć się z hubem.", source: null, done: [], denied: [], error: (e as Error).message }
        panelOpen.value = true
      }
    } finally {
      busy.value = false
      setVoice("idle", idleHint())
    }
  }

  function showReply(r: AssistantReply) {
    // to samo polecenie wykonala juz inna karta / inny tablet w pokoju - nie mowimy drugi raz
    if (r.source === "duplicate") return
    if (r.source === "wake-only") {
      // samo slowo wybudzajace w nagraniu - czekamy na polecenie
      speak(r.reply)
      armNow()
      return
    }
    last.value = r
    panelOpen.value = true
    speak(r.reply)
    // dziecko poprosilo o cos, na co rodzic moze sie zgodzic -> PIN rodzica, potem to samo polecenie jeszcze raz
    if (!r.ok && r.approvable?.length && r.text) {
      const command = r.text
      reportDenial(r.denied?.[0] ?? r.reply, r.approvable[0]!, () => void sendText(command))
    }
    if (r.done?.some((d) => d.automationId || d.kind?.includes("automation"))) void loadAutomations()
    // "pokaz zadania", "tryb nocny" -> przelacz ekran
    const screen = r.done?.find((d) => d.kind === "screen")?.deviceId
    if (screen === "ambient") home.isAmbient = true
    else if (screen) {
      home.isAmbient = false
      if (screen === "home" || screen === "music" || screen === "tv" || screen === "tasks") home.activeNav = screen
    }
  }

  // ---------------------------------------------------------------- "Hej Dom"

  const listener = new WakeListener(onUtterance, onSpeechStart)
  let armedUntil = 0 // po samym "Hej Dom": nastepna wypowiedz to polecenie
  let wakeInFlight = false
  let pending: Utterance | null = null // wypowiedz, ktora przyszla, zanim backend ocenil poprzednia
  let lastSent = 0

  const armed = () => Date.now() < armedUntil

  function onSpeechStart() {
    if (armed()) setVoice("listening", "Słucham…")
  }

  function voiceForm(u: Utterance, wake: false | "true" | "detected") {
    const f = new FormData()
    f.append("audio", u.wav, "wypowiedz.wav")
    f.append("durationMs", String(Math.round(u.durationMs)))
    f.append("room", HUB_ROOM)
    if (wake) f.append("wake", wake)
    return f
  }

  async function onUtterance(u: Utterance) {
    if (busy.value || recording.value) return
    if (armed()) {
      armedUntil = 0
      await send(() => apiFetch("/api/v1/ai/voice", { method: "POST", body: voiceForm(u, false) }))
      return
    }
    if (oww.value) {
      // openWakeWord: do Whispera idzie tylko wypowiedz, w ktorej serwer uslyszal slowo wybudzajace
      const heard = wakeHeardAt
      wakeHeardAt = 0
      if (!heard) return // zwykla rozmowa w pokoju - nic nie wychodzi z tabletu
      if (Date.now() - heard < DETECT_ONLY_MS) {
        armNow() // samo "Hey Jarvis" - polecenie w nastepnej wypowiedzi
        return
      }
      await send(() => apiFetch("/api/v1/ai/voice", { method: "POST", body: voiceForm(u, "detected") }))
      return
    }
    if (wakeInFlight) {
      pending = u // moze to polecenie po "Hej Dom" (pauza w srodku)
      return
    }
    if (Date.now() - lastSent < WAKE_GAP_MS) return
    lastSent = Date.now()
    wakeInFlight = true
    pending = null
    try {
      const res = await apiFetch("/api/v1/ai/voice", { method: "POST", body: voiceForm(u, "true") })
      const r = (await res.json()) as AssistantReply
      if (r.source === "wake-ignored") return // zwykla rozmowa w pokoju
      if (r.source === "wake-only") {
        armedUntil = Date.now() + ARMED_MS
        speak(r.reply)
        setVoice("listening", "Słucham… powiedz polecenie")
        setTimeout(() => !armed() && home.voiceState === "listening" && !recording.value && setVoice("idle", idleHint()), ARMED_MS + 200)
        const next = pending
        pending = null
        if (next) void onUtterance(next)
        return
      }
      showReply(r) // "Hej Dom, zgas swiatlo" - jedno nagranie, AI juz wykonalo
    } catch {
      // odmowa/offline - przy nasluchu bez komunikatow
    } finally {
      wakeInFlight = false
    }
  }

  // ---------------------------------------------------------------- openWakeWord (serwer)

  const oww = ref(false) // serwer ma openWakeWord - wtedy on decyduje o wybudzeniu
  let wakeHeardAt = 0 // slowo uslyszane w trakcie biezacej wypowiedzi (polecenie moze isc w tej samej)
  const DETECT_ONLY_MS = 1100 // wypowiedz skonczyla sie tuz po slowie = samo "Hey Jarvis"

  const wakeClient = new WakeWordClient(onWakeWord, (ready, label) => {
    oww.value = ready
    wakeLabel.value = ready && label ? label : "Hej Dom"
    if (home.voiceState === "idle") home.voiceHint = idleHint()
  })
  listener.onPcm = (pcm) => wakeClient.send(pcm)
  watch(hubSession, () => wakeClient.sendSession())

  function onWakeWord() {
    if (busy.value || recording.value) return
    chime()
    if (listener.inSpeech) wakeHeardAt = Date.now()
    else armNow()
    setVoice("listening", "Słucham…")
  }

  function armNow() {
    armedUntil = Date.now() + ARMED_MS
    setVoice("listening", "Słucham… powiedz polecenie")
    setTimeout(() => !armed() && home.voiceState === "listening" && !recording.value && setVoice("idle", idleHint()), ARMED_MS + 200)
  }

  function updatePause() {
    listener.paused = recording.value || busy.value || speaking.value
  }
  watch([recording, busy, speaking], updatePause)

  // Nasluchuje tylko jedna karta przegladarki naraz (Web Locks) - inaczej dwie karty uslysza to samo
  // i wysla polecenie dwa razy. Zamkniecie karty zwalnia blokade, nasluch przejmuje kolejna.
  let releaseMic: (() => void) | null = null
  let micGen = 0
  function acquireMicLock(): Promise<() => void> {
    if (!navigator.locks) return Promise.resolve(() => {})
    return new Promise((resolve) => {
      void navigator.locks.request("hub-wake-listener", () => new Promise<void>((release) => resolve(release)))
    })
  }

  watch(listening, async (on) => {
    if (on) {
      const gen = ++micGen
      if (!releaseMic) {
        if (home.voiceState === "idle") home.voiceHint = "Nasłuch działa w innej karcie – przytrzymaj, aby mówić"
        const release = await acquireMicLock()
        if (gen !== micGen || !listening.value) {
          release()
          return
        }
        releaseMic = release
      }
      try {
        await listener.start(await microphone())
        updatePause()
        wakeClient.start()
      } catch {
        // brak mikrofonu - zostaje przycisk
      }
    } else {
      ++micGen
      listener.stop()
      wakeClient.stop()
      releaseMic?.()
      releaseMic = null
      armedUntil = 0
    }
    if (home.voiceState === "idle") home.voiceHint = idleHint()
  }, { immediate: true })

  function setWakeEnabled(on: boolean) {
    wakeEnabled.value = on
    localStorage.setItem("hub.wake", on ? "1" : "0")
  }

  function speak(text: string) {
    // w trakcie mowienia nie nasluchujemy - inaczej hub "uslyszalby" sam siebie
    const id = ++speakId // cancel() konczy poprzednia wypowiedz - jej onend nie moze odpauzowac nasluchu
    speaking.value = say(text, () => setTimeout(() => id === speakId && (speaking.value = false), 400))
  }

  async function loadAutomations() {
    try {
      const res = await apiFetch("/api/v1/ai/automations")
      if (res.ok) automations.value = ((await res.json()) as HubAutomation[]).filter((a) => a.status === "active")
    } catch {
      // offline
    }
  }

  async function cancelAutomation(id: string) {
    try {
      await apiFetch(`/api/v1/ai/automations/${id}`, { method: "DELETE", permission: "MANAGE_AUTOMATIONS" })
    } catch {
      // odmowa pokazuje DenialDialog
    }
    await loadAutomations()
  }

  return {
    recording, busy, last, automations, panelOpen, wakeEnabled, listening, wakeLabel,
    setWakeEnabled, startRecording, stopRecording, sendText, loadAutomations, cancelAutomation,
  }
})
