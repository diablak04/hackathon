import { ref } from "vue"
import { getBackendHttpUrl } from "@/lib/api"

/**
 * Bilet Face ID (X-Hub-Session). Wydaje go WYLACZNIE backend po rozpoznaniu twarzy (/household/identify)
 * albo przy pierwszym uruchomieniu (/household/setup). Zyje 90 s i odswieza sie przy kazdym rozpoznaniu.
 *
 * - apiFetch() dokleja bilet do kazdego zapytania i zglasza odmowy (401/403) do okienka DenialDialog,
 * - registerSocket() wysyla bilet do WebSocketu (zdarzenie SESSION) teraz i po kazdym odswiezeniu.
 */
export const hubSession = ref<string | null>(null)

/** Ostatnia odmowa z backendu - pokazywana w DenialDialog (z klawiatura PIN, gdy rodzic moze dac zgode). */
export interface Denial {
  message: string
  /** Uprawnienie, na ktore rodzic moze dac zgode PIN-em (np. WATCH_TV); null = bez PIN-u. */
  permission: string | null
  locked: boolean
  at: number
  /** Co powtorzyc po zgodzie rodzica (np. polecenie do AI) - bez tego tylko "sprobuj jeszcze raz". */
  retry?: () => void
}
export const lastDenial = ref<Denial | null>(null)

export interface ApiOptions extends RequestInit {
  /** Na co prosimy - pozwala zaproponowac zgode rodzica PIN-em przy odmowie. */
  permission?: string
}

export class HubDeniedError extends Error {
  constructor(public status: number, message: string) {
    super(message)
  }
}

/** fetch do backendu huba (sciezka od /api/...) z biletem Face ID. Rzuca HubDeniedError przy 401/403. */
export async function apiFetch(path: string, options: ApiOptions = {}): Promise<Response> {
  const { permission, ...init } = options
  const headers = new Headers(init.headers)
  if (hubSession.value) headers.set("X-Hub-Session", hubSession.value)
  const res = await fetch(`${getBackendHttpUrl()}${path}`, { ...init, headers })
  if (res.status === 401 || res.status === 403) {
    const body = await res.json().catch(() => null)
    const message = body?.error ?? (res.status === 401 ? "Hub jest zablokowany – najpierw spójrz w kamerę." : "Brak uprawnień.")
    lastDenial.value = { message, permission: res.status === 403 ? permission ?? null : null, locked: res.status === 401, at: Date.now() }
    throw new HubDeniedError(res.status, message)
  }
  return res
}

/** Odmowa przyszla WebSocketem (zdarzenie ERROR po TOGGLE_DEVICE itp.). */
export function reportDenial(message: string, permission: string | null = null, retry?: () => void) {
  lastDenial.value = { message, permission, locked: false, at: Date.now(), retry }
}

const sockets = new Set<WebSocket>()

function sendSession(ws: WebSocket) {
  if (ws.readyState === WebSocket.OPEN) ws.send(JSON.stringify({ type: "SESSION", text: hubSession.value ?? "" }))
}

/** Wolaj w ws.onopen kazdego WebSocketu do huba. */
export function registerSocket(ws: WebSocket) {
  sockets.add(ws)
  sendSession(ws)
  ws.addEventListener("close", () => sockets.delete(ws))
}

/** Ustawia (albo czysci - null) bilet i rozsyla go do otwartych WebSocketow. */
export function setHubSession(token: string | null) {
  const changed = token !== hubSession.value
  hubSession.value = token
  if (changed) sockets.forEach(sendSession)
}
