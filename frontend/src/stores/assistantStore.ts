import { defineStore } from "pinia"
import { ref } from "vue"
import { apiFetch, HubDeniedError, reportDenial } from "@/lib/hubSession"
import { useHomeStore } from "@/stores/homeStore"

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
const IDLE_HINT = "Przytrzymaj i powiedz, co zrobić"

export const useAssistantStore = defineStore("assistant", () => {
  const home = useHomeStore()
  const recording = ref(false)
  const busy = ref(false)
  const last = ref<AssistantReply | null>(null)
  const automations = ref<HubAutomation[]>([])
  const panelOpen = ref(false)

  let mic: MediaStream | null = null
  let rec: MediaRecorder | null = null
  let chunks: Blob[] = []
  let startedAt = 0

  home.voiceHint = IDLE_HINT

  function setVoice(state: "idle" | "listening" | "processing", hint: string) {
    home.voiceState = state
    home.voiceHint = hint
  }

  async function startRecording() {
    if (recording.value || busy.value) return
    try {
      mic ??= await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true } })
      const mime = ["audio/webm;codecs=opus", "audio/webm", "audio/mp4"].find((m) => MediaRecorder.isTypeSupported(m))
      rec = new MediaRecorder(mic, mime ? { mimeType: mime } : undefined)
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
      const r = (await res.json()) as AssistantReply
      last.value = r
      panelOpen.value = true
      speak(r.reply)
      // dziecko poprosilo o cos, na co rodzic moze sie zgodzic -> PIN rodzica, potem to samo polecenie jeszcze raz
      if (!r.ok && r.approvable?.length && r.text) {
        const command = r.text
        reportDenial(r.denied?.[0] ?? r.reply, r.approvable[0]!, () => void sendText(command))
      }
      if (r.done?.some((d) => d.automationId || d.kind?.includes("automation"))) void loadAutomations()
    } catch (e) {
      if (!(e instanceof HubDeniedError)) {
        last.value = { ok: false, text: null, reply: "Nie mogę połączyć się z hubem.", source: null, done: [], denied: [], error: (e as Error).message }
        panelOpen.value = true
      }
    } finally {
      busy.value = false
      setVoice("idle", IDLE_HINT)
    }
  }

  function speak(text: string) {
    if (!text || !("speechSynthesis" in window)) return
    const u = new SpeechSynthesisUtterance(text)
    u.lang = "pl-PL"
    speechSynthesis.cancel()
    speechSynthesis.speak(u)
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
    recording, busy, last, automations, panelOpen,
    startRecording, stopRecording, sendText, loadAutomations, cancelAutomation,
  }
})
