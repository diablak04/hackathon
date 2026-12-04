// Composable kamery: kto stoi przed tabletem? Ustawia uzytkownika i tryb ambient/dashboard.
import { onBeforeUnmount, onMounted, ref, type Ref } from "vue"
import { aiClient, type AiUser, type FaceRecord } from "./aiClient"
import { faceEmbedding, loadFaceModels, matchFace, type FaceMatch } from "./faceRecognition"

export type Presence = { kind: "nobody" } | { kind: "guest" } | { kind: "member"; match: FaceMatch }

export function useFacePresence(
  video: Ref<HTMLVideoElement | null>,
  options: {
    /** Ktos podszedl (np. androidBridge.wakeScreen(), presenceMode = "dashboard"). */
    onArrive?: (p: Presence) => void
    /** Nikogo nie ma od ambientAfterMs (np. presenceMode = "ambient"). */
    onLeave?: () => void
    ambientAfterMs?: number
    intervalMs?: number
  } = {},
) {
  const presence = ref<Presence>({ kind: "nobody" })
  /** Gotowe do przekazania do useAiAssistant. */
  const user = ref<AiUser | null>(null)
  const error = ref<string | null>(null)
  const modelsReady = ref(false)
  const faces = ref<FaceRecord[]>([])

  let stream: MediaStream | null = null
  let stopped = false
  let paused = false

  async function refreshFaces() {
    faces.value = await aiClient.faces().catch(() => faces.value)
  }

  function set(p: Presence) {
    const before = presence.value.kind
    presence.value = p
    user.value = p.kind === "member" ? { name: p.match.name, role: p.match.role } : null
    if (before === "nobody" && p.kind !== "nobody") options.onArrive?.(p)
  }

  async function loop() {
    let candidate = ""
    let streak = 0
    let lastSeen = 0
    while (!stopped) {
      if (video.value && !paused) {
        try {
          const emb = await faceEmbedding(video.value)
          const t = Date.now()
          if (emb) {
            lastSeen = t
            const m = matchFace(emb, faces.value)
            const key = m ? m.memberId : "guest"
            streak = key === candidate ? streak + 1 : 1
            candidate = key
            // ten sam wynik 2 razy z rzedu - zeby powitanie nie migalo
            if (streak >= 2) set(m ? { kind: "member", match: m } : { kind: "guest" })
          } else if (presence.value.kind !== "nobody" && t - lastSeen > (options.ambientAfterMs ?? 30000)) {
            candidate = ""
            streak = 0
            set({ kind: "nobody" })
            options.onLeave?.()
          }
        } catch {
          /* pojedyncza nieudana klatka */
        }
      }
      await new Promise((r) => setTimeout(r, options.intervalMs ?? 600))
    }
  }

  onMounted(async () => {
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
        await video.value.play().catch(() => {})
      }
      await Promise.all([loadFaceModels(), refreshFaces()])
      modelsReady.value = true
      loop()
    } catch (e) {
      error.value = "Brak kamery: " + (e as Error).message
    }
  })

  onBeforeUnmount(() => {
    stopped = true
    stream?.getTracks().forEach((t) => t.stop())
  })

  /** Rejestracja domownika: kilka ujec twarzy z kamery. */
  async function enroll(
    name: string,
    role: "dorosly" | "dziecko",
    onProgress?: (done: number, total: number) => void,
    samples = 5,
  ): Promise<number> {
    const member = await aiClient.addMember(name, role)
    paused = true
    let saved = 0
    try {
      for (let tries = 0; saved < samples && tries < samples * 6; tries++) {
        const emb = video.value ? await faceEmbedding(video.value) : null
        if (emb) {
          await aiClient.addFace(member.id, emb)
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

  return { presence, user, error, modelsReady, faces, refreshFaces, enroll }
}
