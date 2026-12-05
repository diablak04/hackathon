import { getBackendHttpUrl } from "@/lib/api"
import { hubSession } from "@/lib/hubSession"

/**
 * Slowo wybudzajace przez openWakeWord na serwerze (/ws/wake). Tablet wysyla ciagly dzwiek 16 kHz,
 * serwer odpowiada "WAKE", gdy uslyszy slowo (np. "Hey Jarvis"). Dzwiek idzie tylko przy odblokowanym hubie
 * (bilet Face ID) i nigdzie nie jest zapisywany. Gdy serwer nie ma openWakeWord -> onState(false)
 * i asystent wraca do "Hej Dom" przez Whispera.
 */
export class WakeWordClient {
  private ws: WebSocket | null = null
  private stopped = true
  private retry: ReturnType<typeof setTimeout> | undefined
  private unavailableUntil = 0
  ready = false

  constructor(
    private onWake: (score: number) => void,
    private onState: (ready: boolean, label: string) => void,
  ) {}

  start() {
    this.stopped = false
    this.connect()
  }

  stop() {
    this.stopped = true
    clearTimeout(this.retry)
    this.ws?.close()
    this.ws = null
    this.setReady(false, "")
  }

  /** Nowy bilet (odblokowanie, inna osoba) - serwer zaczyna liczyc model dopiero przy waznym bilecie. */
  sendSession() {
    if (this.ws?.readyState === WebSocket.OPEN && hubSession.value) {
      this.ws.send(JSON.stringify({ type: "SESSION", text: hubSession.value }))
    }
  }

  send(pcm: Int16Array) {
    const ws = this.ws
    // przy wolnym laczu nie zapychamy kolejki - stary dzwiek i tak jest bez znaczenia
    if (this.ready && ws?.readyState === WebSocket.OPEN && ws.bufferedAmount < 256 * 1024) ws.send(pcm.buffer)
  }

  private connect() {
    if (this.stopped || this.ws || Date.now() < this.unavailableUntil) return
    const ws = new WebSocket(getBackendHttpUrl().replace(/^http/, "ws") + "/ws/wake")
    ws.binaryType = "arraybuffer"
    this.ws = ws
    ws.onmessage = (m) => {
      try {
        const e = JSON.parse(m.data as string)
        if (e.type === "WAKE_READY") {
          this.setReady(true, e.label ?? "")
          this.sendSession()
        } else if (e.type === "WAKE") {
          this.onWake(Number(e.score) || 1)
        } else if (e.type === "WAKE_UNAVAILABLE") {
          this.unavailableUntil = Date.now() + 60_000
        }
      } catch {
        // inne ramki
      }
    }
    ws.onclose = () => {
      if (this.ws === ws) this.ws = null
      this.setReady(false, "")
      if (this.stopped) return
      clearTimeout(this.retry)
      const wait = Math.max(3000, this.unavailableUntil - Date.now())
      this.retry = setTimeout(() => this.connect(), wait)
    }
  }

  private setReady(ready: boolean, label: string) {
    if (this.ready === ready && !label) return
    this.ready = ready
    this.onState(ready, label)
  }
}

/** Krotki, cichy sygnal "slucham" (bez syntezy mowy - nie wstrzymuje nasluchu). */
export function chime() {
  try {
    const ctx = new AudioContext()
    const t = ctx.currentTime
    for (const [i, f] of [660, 880].entries()) {
      const o = ctx.createOscillator()
      const g = ctx.createGain()
      o.frequency.value = f
      g.gain.setValueAtTime(0.0001, t + i * 0.09)
      g.gain.exponentialRampToValueAtTime(0.15, t + i * 0.09 + 0.02)
      g.gain.exponentialRampToValueAtTime(0.0001, t + i * 0.09 + 0.16)
      o.connect(g).connect(ctx.destination)
      o.start(t + i * 0.09)
      o.stop(t + i * 0.09 + 0.18)
    }
    setTimeout(() => void ctx.close(), 600)
  } catch {
    // brak dzwieku - zostaje napis
  }
}
