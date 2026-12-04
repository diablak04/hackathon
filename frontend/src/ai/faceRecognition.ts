// Rozpoznawanie twarzy na tablecie (biblioteka Human, WebGL). Zdjecia nie opuszczaja tabletu:
// do backendu trafiaja tylko wektory cech twarzy (/api/v1/members/{id}/faces).
import Human from "@vladmandic/human"
import { BACKEND_URL, FACE_MODELS_URL } from "./config"

export interface FaceRecord {
  memberId: string
  name: string
  role: "dorosly" | "dziecko"
  faces: number[][]
}

export interface FaceMatch {
  memberId: string
  name: string
  role: "dorosly" | "dziecko"
  similarity: number
}

/** Prog podobienstwa 0-1. Wyzej = mniej pomylek, czesciej "gosc". */
export const MATCH_THRESHOLD = 0.55

function hasWebGL(): boolean {
  try {
    const c = document.createElement("canvas")
    return Boolean(c.getContext("webgl2") ?? c.getContext("webgl"))
  } catch {
    return false
  }
}

const human = new Human({
  modelBasePath: FACE_MODELS_URL,
  // WebGL na tablecie; bez GPU (np. przegladarka bez akceleracji) - WASM na CPU
  backend: hasWebGL() ? "webgl" : "wasm",
  // pliki .wasm z CDN, wersja zgodna z tfjs w Human 3.3.x
  wasmPath: "https://cdn.jsdelivr.net/npm/@tensorflow/tfjs-backend-wasm@4.22.0/dist/",
  debug: false,
  cacheSensitivity: 0,
  face: {
    enabled: true,
    detector: { rotation: false, maxDetected: 1, minConfidence: 0.5 },
    mesh: { enabled: true },
    iris: { enabled: false },
    description: { enabled: true },
    emotion: { enabled: false },
    antispoof: { enabled: false },
    liveness: { enabled: false },
  },
  body: { enabled: false },
  hand: { enabled: false },
  object: { enabled: false },
  gesture: { enabled: false },
  segmentation: { enabled: false },
})

let ready: Promise<void> | null = null

export function loadFaceModels(): Promise<void> {
  ready ??= human.load().then(() => human.warmup()).then(() => undefined)
  return ready
}

/** Wektor cech twarzy z kamery albo null, gdy nie widac twarzy. */
export async function faceEmbedding(video: HTMLVideoElement): Promise<number[] | null> {
  if (video.readyState < 2) return null
  await loadFaceModels()
  const result = await human.detect(video)
  const face = result.face[0]
  if (!face?.embedding?.length) return null
  return Array.from(face.embedding)
}

export function matchFace(embedding: number[], db: FaceRecord[]): FaceMatch | null {
  const owners: FaceRecord[] = []
  const descriptors: number[][] = []
  for (const rec of db) {
    for (const f of rec.faces) {
      owners.push(rec)
      descriptors.push(f)
    }
  }
  if (descriptors.length === 0) return null
  const best = human.match.find(embedding, descriptors)
  const owner = owners[best.index]
  if (best.index < 0 || !owner || best.similarity < MATCH_THRESHOLD) return null
  return { memberId: owner.memberId, name: owner.name, role: owner.role, similarity: best.similarity }
}

// --- baza twarzy w backendzie ---

async function json<T>(res: Response): Promise<T> {
  if (!res.ok) throw new Error(`HTTP ${res.status}`)
  return (await res.json()) as T
}

export const faceApi = {
  faces: () => fetch(`${BACKEND_URL}/api/v1/faces`).then((r) => json<FaceRecord[]>(r)),
  members: () =>
    fetch(`${BACKEND_URL}/api/v1/members`).then((r) =>
      json<{ id: string; name: string; role: "dorosly" | "dziecko"; faceCount: number }[]>(r),
    ),
  addMember: (name: string, role: "dorosly" | "dziecko") =>
    fetch(`${BACKEND_URL}/api/v1/members`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name, role }),
    }).then((r) => json<{ id: string; name: string }>(r)),
  addFace: (memberId: string, embedding: number[]) =>
    fetch(`${BACKEND_URL}/api/v1/members/${memberId}/faces`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ embedding }),
    }).then((r) => json<{ ok: boolean }>(r)),
  removeMember: (memberId: string) =>
    fetch(`${BACKEND_URL}/api/v1/members/${memberId}`, { method: "DELETE" }).then((r) => json<{ ok: boolean }>(r)),
}
