// Rozpoznawanie twarzy w przegladarce/WebView (biblioteka Human, WebGL).
// Zdjecia nie opuszczaja tabletu: na serwer trafiaja tylko wektory cech twarzy (embeddingi).
import Human from "@vladmandic/human"
import { AI_URL, type FaceRecord } from "./aiClient"

const human = new Human({
  // Modele serwuje serwer AI (offline, bez CDN).
  modelBasePath: `${AI_URL}/models/`,
  backend: "webgl",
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

/** Prog podobienstwa 0-1. Wyzej = mniej pomylek, czesciej "gosc". */
export const MATCH_THRESHOLD = 0.55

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

export interface FaceMatch {
  memberId: string
  name: string
  role: "dorosly" | "dziecko"
  similarity: number
}

/** Najlepiej pasujacy domownik albo null (gosc). */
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
  if (best.index < 0 || best.similarity < MATCH_THRESHOLD) return null
  const o = owners[best.index]!
  return { memberId: o.memberId, name: o.name, role: o.role ?? "dorosly", similarity: best.similarity }
}
