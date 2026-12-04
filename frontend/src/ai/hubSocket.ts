// Polaczenie z backendem: WebSocket /ws/hub (protokol z Backend/.../ws/WsMessage.java).
import { WS_URL } from "./config"

/** Zdarzenia od serwera. */
export type ServerEvent =
  | { type: "STATE"; state: "IDLE" | "TRANSCRIBING" | "THINKING" | "SPEAKING" }
  | { type: "TRANSCRIPT"; role: string; text: string }
  | { type: "ASSISTANT_CHUNK"; role: string; text: string }
  | { type: "UI_CARD"; cardType: string; payload: unknown }
  | { type: "ERROR"; text: string }

type Listener = (e: ServerEvent) => void

/** Gniazdo z automatycznym ponownym laczeniem. */
export class HubSocket {
  private ws: WebSocket | null = null
  private listeners: Listener[] = []
  private statusListeners: ((connected: boolean) => void)[] = []
  private closed = false
  /** Ostatnio wyslany USER - ponawiany po ponownym polaczeniu. */
  private lastUser: { user: string | null; role: string } | null = null

  connect() {
    this.closed = false
    const ws = new WebSocket(WS_URL)
    ws.binaryType = "arraybuffer"
    ws.onopen = () => {
      this.statusListeners.forEach((l) => l(true))
      if (this.lastUser) this.sendJson({ type: "USER", ...this.lastUser })
    }
    ws.onclose = () => {
      this.statusListeners.forEach((l) => l(false))
      if (!this.closed) setTimeout(() => this.connect(), 2000)
    }
    ws.onmessage = (m) => {
      if (typeof m.data !== "string") return // audio TTS (na razie backend go nie wysyla)
      try {
        const e = JSON.parse(m.data) as ServerEvent
        this.listeners.forEach((l) => l(e))
      } catch {
        /* zly JSON - ignorujemy */
      }
    }
    this.ws = ws
  }

  close() {
    this.closed = true
    this.ws?.close()
  }

  get connected() {
    return this.ws?.readyState === WebSocket.OPEN
  }

  on(l: Listener) {
    this.listeners.push(l)
  }

  onStatus(l: (connected: boolean) => void) {
    this.statusListeners.push(l)
  }

  sendJson(obj: Record<string, unknown>) {
    if (this.connected) this.ws!.send(JSON.stringify(obj))
  }

  sendBinary(data: ArrayBuffer) {
    if (this.connected) this.ws!.send(data)
  }

  /** Kto stoi przed tabletem (z rozpoznawania twarzy). user=null - gosc/nikt. */
  setUser(user: string | null, role: "dorosly" | "dziecko" = "dorosly") {
    this.lastUser = { user, role }
    this.sendJson({ type: "USER", user, role })
  }

  textQuery(text: string, room?: string) {
    this.sendJson({ type: "TEXT_QUERY", text, room })
  }

  audioStart(room?: string) {
    this.sendJson({ type: "AUDIO_START", room, format: "pcm16le-16k" })
  }

  audioEnd() {
    this.sendJson({ type: "AUDIO_END" })
  }

  cancel() {
    this.sendJson({ type: "CANCEL" })
  }
}
