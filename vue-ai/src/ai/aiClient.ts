// Klient serwera AI (Spring Boot, domyslnie port 8080).
// Adres mozna nadpisac w .env frontendu: VITE_AI_URL=http://192.168.x.x:8080

export const AI_URL: string =
  (import.meta.env.VITE_AI_URL as string | undefined) ?? `${location.protocol}//${location.hostname}:8080`

/** Urzadzenie w formacie homeStore (SmartDevice). */
export interface AiDevice {
  id: string
  name: string
  room: string
  type: string // light | thermostat | lock | tv | ...
  isOn: boolean
  value?: number // jasnosc % albo temperatura C
  aliases?: string[] // dodatkowe nazwy, np. ["żyrandol"]
  adultsOnly?: boolean // domyslnie true dla lock
}

export interface AiUser {
  name: string
  role: "dorosly" | "dziecko"
}

export interface AiContext {
  user: AiUser | null
  devices: AiDevice[]
  /** Zegar domu w ISO (bez strefy), np. przyspieszony na demo. Domyslnie czas serwera. */
  now?: string
}

export interface AiAction {
  deviceId: string
  isOn: boolean
  value: number | null // jasnosc albo temperatura, null = bez zmiany
}

export interface AiTrigger {
  type: "now" | "at" | "in"
  time?: string // "19:00" dla at
  delaySeconds?: number // dla in
  repeat: "once" | "daily"
  fireAt: string // ISO, kiedy pierwszy raz wykonac
}

/** Plan automatyzacji wygenerowany z polecenia. ok=false -> reply wyjasnia dlaczego. */
export interface AiPlan {
  ok: boolean
  text: string // co uslyszano / wpisano
  reply: string // odpowiedz do przeczytania na glos
  source?: "claude" | "regex"
  summary?: string // opis na liste automatyzacji, np. "O 19:00 zgaś lampę główną"
  trigger?: AiTrigger
  actions?: AiAction[]
}

export interface FaceRecord {
  memberId: string
  name: string
  role?: "dorosly" | "dziecko"
  faces: number[][]
}

async function postJson<T>(path: string, body: unknown): Promise<T> {
  const res = await fetch(AI_URL + path, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  })
  if (!res.ok) throw new Error(`AI ${path}: HTTP ${res.status}`)
  return (await res.json()) as T
}

export const aiClient = {
  /** Tekst polecenia -> plan. */
  parse(text: string, ctx: AiContext): Promise<AiPlan> {
    return postJson<AiPlan>("/api/ai/parse", { text, ...ctx })
  },

  /** Nagranie -> rozpoznanie mowy -> plan. */
  async voice(audio: Blob, durationMs: number, ctx: AiContext): Promise<AiPlan> {
    const form = new FormData()
    form.append("audio", audio, audio.type.includes("mp4") ? "nagranie.mp4" : "nagranie.webm")
    form.append("durationMs", String(Math.round(durationMs)))
    form.append("context", JSON.stringify(ctx))
    const res = await fetch(AI_URL + "/api/ai/voice", { method: "POST", body: form })
    if (!res.ok) throw new Error(`AI /voice: HTTP ${res.status}`)
    return (await res.json()) as AiPlan
  },

  status(): Promise<{ claude: boolean; claudeError: string | null; stt: boolean }> {
    return fetch(AI_URL + "/api/ai/status").then((r) => r.json())
  },

  // --- baza twarzy domownikow (trzymana na serwerze AI) ---
  faces(): Promise<FaceRecord[]> {
    return fetch(AI_URL + "/api/faces").then((r) => r.json())
  },
  addMember(name: string, role: "dorosly" | "dziecko"): Promise<{ id: string; name: string }> {
    return postJson("/api/members", { name, role })
  },
  addFace(memberId: string, embedding: number[]): Promise<{ ok: boolean }> {
    return postJson(`/api/members/${memberId}/faces`, { embedding })
  },
  removeMember(memberId: string): Promise<{ ok: boolean }> {
    return fetch(`${AI_URL}/api/members/${memberId}`, { method: "DELETE" }).then((r) => r.json())
  },
}
