// Asystent AI huba w jednym composable:
//  - WebSocket do backendu (stan urzadzen na zywo, automatyzacje),
//  - "przytrzymaj i mow" (PCM 16 kHz -> Whisper -> Claude -> narzedzia),
//  - rozpoznawanie twarzy (kto mowi -> USER -> uprawnienia i powitanie),
//  - odczyt odpowiedzi na glos.
import { onBeforeUnmount, onMounted, ref, type Ref } from "vue"
import type { DeviceType, SmartDevice } from "@/stores/homeStore"
import { BACKEND_URL } from "./config"
import { faceApi, faceEmbedding, loadFaceModels, matchFace, type FaceMatch, type FaceRecord } from "./faceRecognition"
import { HubSocket, type ServerEvent } from "./hubSocket"
import { createPcmRecorder } from "./pcmRecorder"

/** Fragment homeStore, ktorego potrzebujemy. */
interface HomeStoreLike {
  devices: SmartDevice[]
  activeUser: string
  presenceMode: "ambient" | "dashboard"
  wsConnected: boolean
  aiSuggestion: string | null
}

export type AiPhase = "idle" | "listening" | "transcribing" | "thinking" | "speaking"

export type Presence = { kind: "nobody" } | { kind: "guest" } | { kind: "member"; match: FaceMatch }

export interface Automation {
  id: string
  summary: string
  command: string
  ownerName: string | null
  triggerType: "at" | "in"
  time: string | null
  repeat: "once" | "daily"
  status: "active" | "done" | "cancelled"
  nextFire: string
  lastFiredAt: string | null
}

interface BackendDevice {
  id: string
  name: string
  room: string
  type: string
  isOn: boolean
  value: number | null
}

export function useHubAi(
  store: HomeStoreLike,
  video: Ref<HTMLVideoElement | null>,
  options: {
    room?: string
    speakReplies?: boolean
    /** Po ilu ms bez twarzy przejsc w tryb ambient. */
    ambientAfterMs?: number
  } = {},
) {
  const socket = new HubSocket()
  const recorder = createPcmRecorder()

  const phase = ref<AiPhase>("idle")
  const heard = ref("") // co uslyszal Whisper / co wpisano
  const reply = ref("") // odpowiedz asystenta (sklejana z kawalkow)
  const error = ref<string | null>(null)
  const automations = ref<Automation[]>([])
  const presence = ref<Presence>({ kind: "nobody" })
  const cameraError = ref<string | null>(null)
  const faceModelsReady = ref(false)
  let faces: FaceRecord[] = []

  // ---------- zdarzenia z backendu ----------

  socket.onStatus((c) => (store.wsConnected = c))
  socket.on((e: ServerEvent) => {
    switch (e.type) {
      case "STATE":
        phase.value = e.state.toLowerCase() as AiPhase
        break
      case "TRANSCRIPT":
        heard.value = e.text
        reply.value = ""
        error.value = null
        if (options.speakReplies !== false && "speechSynthesis" in window) speechSynthesis.cancel()
        break
      case "ASSISTANT_CHUNK":
        reply.value = (reply.value + " " + e.text).trim()
        if (options.speakReplies !== false) speak(e.text)
        break
      case "ERROR":
        error.value = e.text
        break
      case "UI_CARD":
        onCard(e.cardType, e.payload)
        break
    }
  })

  function onCard(cardType: string, payload: unknown) {
    switch (cardType) {
      case "DEVICES":
        store.devices = (payload as BackendDevice[]).map(toStoreDevice)
        break
      case "DEVICE_STATE": {
        const d = toStoreDevice(payload as BackendDevice)
        const i = store.devices.findIndex((x) => x.id === d.id)
        if (i >= 0) store.devices[i] = d
        else store.devices.push(d)
        break
      }
      case "AUTOMATIONS":
        automations.value = payload as Automation[]
        break
      case "AUTOMATION_FIRED":
        store.aiSuggestion = "Wykonano automatyzację: " + (payload as Automation).summary
        break
    }
  }

  // ---------- glos ----------

  /** Przycisk mikrofonu wcisniety. */
  async function startListening() {
    if (recorder.recording) return
    error.value = null
    try {
      socket.cancel()
      if ("speechSynthesis" in window) speechSynthesis.cancel()
      socket.audioStart(options.room)
      await recorder.start((chunk) => socket.sendBinary(chunk))
      phase.value = "listening"
    } catch (e) {
      error.value = "Brak dostępu do mikrofonu: " + (e as Error).message
    }
  }

  /** Przycisk mikrofonu puszczony. */
  function stopListening() {
    if (!recorder.recording) return
    recorder.stop()
    socket.audioEnd()
    phase.value = "transcribing"
  }

  /** Polecenie tekstem (albo rozpoznane natywnie na Androidzie). */
  function sendText(text: string) {
    if (!text.trim()) return
    socket.textQuery(text.trim(), options.room)
  }

  async function cancelAutomation(id: string) {
    await fetch(`${BACKEND_URL}/api/v1/automations/${id}`, { method: "DELETE" }).catch(() => undefined)
  }

  // ---------- twarz ----------

  let stopped = false
  let paused = false
  let stream: MediaStream | null = null

  function setPresence(p: Presence) {
    const before = presence.value
    presence.value = p
    const changed =
      before.kind !== p.kind || (p.kind === "member" && before.kind === "member" && before.match.memberId !== p.match.memberId)
    if (!changed) return
    if (p.kind === "member") {
      store.activeUser = p.match.name
      socket.setUser(p.match.name, p.match.role)
    } else {
      socket.setUser(null)
    }
    if (p.kind !== "nobody") store.presenceMode = "dashboard"
  }

  async function faceLoop() {
    let candidate = ""
    let streak = 0
    let lastSeen = Date.now()
    while (!stopped) {
      if (video.value && !paused) {
        try {
          const emb = await faceEmbedding(video.value)
          const now = Date.now()
          if (emb) {
            lastSeen = now
            const m = matchFace(emb, faces)
            const key = m ? m.memberId : "guest"
            streak = key === candidate ? streak + 1 : 1
            candidate = key
            // ten sam wynik 2 razy z rzedu - zeby powitanie nie migalo
            if (streak >= 2) setPresence(m ? { kind: "member", match: m } : { kind: "guest" })
          } else if (presence.value.kind !== "nobody" && now - lastSeen > (options.ambientAfterMs ?? 30000)) {
            candidate = ""
            streak = 0
            setPresence({ kind: "nobody" })
            store.presenceMode = "ambient"
          }
        } catch {
          /* pojedyncza nieudana klatka */
        }
      }
      await new Promise((r) => setTimeout(r, 700))
    }
  }

  async function refreshFaces() {
    faces = await faceApi.faces().catch(() => faces)
  }

  async function startCamera() {
    try {
      if (!window.isSecureContext) throw new Error("kamera wymaga HTTPS albo localhost")
      stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: "user", width: { ideal: 640 }, height: { ideal: 480 } },
        audio: false,
      })
      if (video.value) {
        video.value.srcObject = stream
        video.value.muted = true
        video.value.playsInline = true
        await video.value.play().catch(() => undefined)
      }
      await Promise.all([loadFaceModels(), refreshFaces()])
      faceModelsReady.value = true
      faceLoop()
    } catch (e) {
      cameraError.value = (e as Error).message
    }
  }

  /** Rejestracja domownika: kilka ujec twarzy z kamery. Zwraca liczbe zapisanych ujec. */
  async function enroll(
    name: string,
    role: "dorosly" | "dziecko",
    onProgress?: (done: number, total: number) => void,
    samples = 5,
  ): Promise<number> {
    const member = await faceApi.addMember(name, role)
    paused = true
    let saved = 0
    try {
      for (let tries = 0; saved < samples && tries < samples * 6; tries++) {
        const emb = video.value ? await faceEmbedding(video.value) : null
        if (emb) {
          await faceApi.addFace(member.id, emb)
          onProgress?.(++saved, samples)
        }
        await new Promise((r) => setTimeout(r, 350))
      }
    } finally {
      paused = false
    }
    await refreshFaces()
    return saved
  }

  onMounted(() => {
    socket.connect()
    startCamera()
  })

  onBeforeUnmount(() => {
    stopped = true
    socket.close()
    recorder.stop()
    stream?.getTracks().forEach((t) => t.stop())
  })

  return {
    phase,
    heard,
    reply,
    error,
    automations,
    presence,
    cameraError,
    faceModelsReady,
    startListening,
    stopListening,
    sendText,
    cancelAutomation,
    enroll,
    refreshFaces,
  }
}

function toStoreDevice(d: BackendDevice): SmartDevice {
  return {
    id: d.id,
    name: d.name,
    room: d.room,
    type: d.type as DeviceType,
    isOn: d.isOn,
    ...(d.value != null && (d.type === "light" || d.type === "thermostat") ? { value: d.value } : {}),
  }
}

function speak(text: string) {
  if (!("speechSynthesis" in window) || !text.trim()) return
  const u = new SpeechSynthesisUtterance(text)
  u.lang = "pl-PL"
  const voice = speechSynthesis.getVoices().find((v) => v.lang.startsWith("pl"))
  if (voice) u.voice = voice
  speechSynthesis.speak(u)
}
